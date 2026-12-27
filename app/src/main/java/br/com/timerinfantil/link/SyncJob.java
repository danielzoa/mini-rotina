package br.com.timerinfantil.link;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import br.com.timerinfantil.BuildConfig;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Troca dados com o Pet Hour Parents. O Android escolhe a hora exata do job periódico (mínimo de 15 min). */
public final class SyncJob extends JobService {
    private static final int PERIODIC = 41, NOW = 42;

    /** Resultado entregue na thread da tela; error é nulo quando deu certo. */
    public interface Result { void done(String error); }

    private static JobInfo.Builder job(Context context, int id) {
        return new JobInfo.Builder(id, new ComponentName(context, SyncJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
    }
    private static JobScheduler jobs(Context context) { return context.getSystemService(JobScheduler.class); }

    public static void now(Context context) {
        if (new LinkStore(context).linked()) jobs(context).schedule(job(context, NOW).setOverrideDeadline(0).build());
    }

    public static void periodic(Context context) {
        if (!new LinkStore(context).linked()) return;
        for (JobInfo info : jobs(context).getAllPendingJobs()) if (info.getId() == PERIODIC) return;
        jobs(context).schedule(job(context, PERIODIC).setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            boolean retry = false;
            try { sync(this); }
            catch (IOException | JSONException error) {
                Log.w("PetHour", "Sincronização adiada", error);
                retry = params.getJobId() == NOW;
            }
            jobFinished(params, retry);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return params.getJobId() == NOW; }

    public static void connect(Context context, String code, Result result) {
        Context app = context.getApplicationContext();
        background(result, () -> {
            JSONObject answer = post("/join", null, new JSONObject().put("code", code).put("role", "child"));
            new LinkStore(app).connect(answer.getString("token"));
            sync(app);
            periodic(app);
        });
    }

    public static void disconnect(Context context) {
        AlarmReceiver.cancelAll(context);
        new LinkStore(context).clear();
        jobs(context).cancel(PERIODIC);
        jobs(context).cancel(NOW);
    }

    private interface Work { void run() throws IOException, JSONException; }
    private static void background(Result result, Work work) {
        Handler screen = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String error = null;
            try { work.run(); }
            catch (ServerError refused) { error = refused.getMessage(); }
            catch (IOException | JSONException offline) { error = ""; }
            String message = error;
            screen.post(() -> result.done(message));
        }).start();
    }

    // Um envio por vez: a tela e o job podem pedir juntos.
    static synchronized void sync(Context context) throws IOException, JSONException {
        LinkStore store = new LinkStore(context);
        String token = store.token();
        if (token == null) return;
        JSONArray sent = store.pending();
        JSONObject answer;
        try { answer = post("/sync", token, new JSONObject().put("events", sent)); }
        catch (ServerError refused) {
            if (refused.status != 401) throw refused;
            // Os pais trocaram o celular ou apagaram a família: para de avisar aqui.
            if (token.equals(store.token())) disconnect(context);
            return;
        }
        JSONArray alarms = answer.getJSONArray("alarms");
        // Sem mudança não remarca: evita cancelar um alarme que está prestes a tocar.
        boolean changed = !alarms.toString().equals(store.alarms().toString());
        if (changed) AlarmReceiver.cancelAll(context);
        store.saveSync(token, answer.getString("child"), alarms, sent);
        if (changed) AlarmReceiver.scheduleAll(context);
    }

    static final class ServerError extends IOException {
        final int status;
        ServerError(int status, String message) { super(message); this.status = status; }
    }

    private static JSONObject post(String path, String token, JSONObject data) throws IOException, JSONException {
        HttpURLConnection http = (HttpURLConnection) new URL(BuildConfig.PARENTS_URL + "/api" + path).openConnection();
        try {
            http.setConnectTimeout(15000);
            http.setReadTimeout(15000);
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.setRequestProperty("Content-Type", "application/json");
            if (token != null) http.setRequestProperty("Authorization", "Bearer " + token);
            http.getOutputStream().write(data.toString().getBytes(StandardCharsets.UTF_8));
            int status = http.getResponseCode();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = status < 400 ? http.getInputStream() : http.getErrorStream()) {
                byte[] buffer = new byte[4096];
                for (int n; in != null && (n = in.read(buffer)) > 0; ) bytes.write(buffer, 0, n);
            }
            JSONObject answer = new JSONObject(bytes.toString("UTF-8"));
            if (status >= 400) throw new ServerError(status, answer.optString("error"));
            return answer;
        } finally { http.disconnect(); }
    }
}
