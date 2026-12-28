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
    private static final int PERIODIC = 41, NOW = 42, REMOVE = 43;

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
            try {
                if (params.getJobId() == REMOVE) revokePending(this);
                else sync(this);
            }
            catch (IOException | JSONException error) {
                Log.w("PetHour", "Sincronização adiada", error);
                retry = params.getJobId() != PERIODIC;
            }
            jobFinished(params, retry);
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) { return params.getJobId() != PERIODIC; }

    public static void enablePush(Context context) {
        FamilyPushService.register(context.getApplicationContext());
    }

    static void registerPush(Context context, String generation, String registration) {
        Context app = context.getApplicationContext();
        LinkStore store = new LinkStore(app);
        if (!generation.equals(store.generation())) return;
        android.content.SharedPreferences prefs = app.getSharedPreferences("link", MODE_PRIVATE);
        if (registration.equals(prefs.getString("push_sent", ""))) return;
        String token;
        synchronized (LinkStore.class) {
            if (!generation.equals(store.generation())) return;
            token = store.token();
        }
        if (token == null) return;
        background(error -> {
            if (error == null && generation.equals(store.generation())) prefs.edit().putString("push_sent", registration).apply();
        }, () -> post("/child/push", token, new JSONObject().put("registration", registration)));
    }

    /** Valida o código do responsável para o vínculo que abriu a solicitação. */
    public static void unlockSettings(Context context, String code, String generation, Result result) {
        LinkStore store = new LinkStore(context.getApplicationContext());
        background(result, () -> {
            String token = store.token();
            if (token == null || !generation.equals(store.generation())) throw new IOException();
            post("/child/settings", token, new JSONObject().put("code", code));
            if (!generation.equals(store.generation())) throw new IOException();
        });
    }

    public static void connect(Context context, String code, Result result) {
        Context app = context.getApplicationContext();
        background(result, () -> {
            JSONObject answer = post("/join", null, new JSONObject().put("code", code).put("role", "child"));
            new LinkStore(app).connect(answer.getString("token"));
            sync(app);
            periodic(app);
            enablePush(app);
        });
    }

    /** Desliga localmente até sem rede. O job só revoga a credencial anterior. */
    public static void disconnect(Context context) {
        synchronized (LinkStore.class) {
            String token = new LinkStore(context).token();
            if (token == null) return;
            context.getSharedPreferences("unlink", MODE_PRIVATE).edit().putBoolean(token, true).commit();
            clearLocal(context);
            jobs(context).schedule(job(context, REMOVE).setPersisted(true).build());
        }
    }

    private static void clearLocal(Context context) {
        AlarmReceiver.cancelAll(context);
        FamilyMessages.dismiss(context);
        new LinkStore(context).clear();
        jobs(context).cancel(PERIODIC);
        jobs(context).cancel(NOW);
    }

    private static void revokePending(Context context) throws IOException, JSONException {
        android.content.SharedPreferences pending = context.getSharedPreferences("unlink", MODE_PRIVATE);
        for (String token : pending.getAll().keySet()) {
            try { post("/child/disconnect", token, new JSONObject()); }
            catch (ServerError error) { if (error.status != 401) throw error; }
            pending.edit().remove(token).apply();
        }
    }

    public static void send(Context context, String phrase, String pairing, Result result) {
        Context app = context.getApplicationContext();
        background(result, () -> sendMessage(app, phrase, pairing));
    }

    // Compartilha a fila com sync para uma resposta antiga não substituir mensagens novas.
    private static synchronized void sendMessage(Context context, String phrase, String pairing) throws IOException, JSONException {
        LinkStore store = new LinkStore(context);
        String token = store.token();
        if (token == null || pairing.isEmpty() || !pairing.equals(store.pairing())) throw new IOException();
        JSONObject answer = post("/child/message", token, new JSONObject().put("phrase", phrase)
                .put("id", java.util.UUID.randomUUID().toString()).put("pairing", pairing));
        if (!token.equals(store.token())) throw new IOException();
        store.saveMessages(token, pairing, answer.getJSONArray("messages"));
        now(context);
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
        // No máximo uma segunda chamada para confirmar a agenda e recados recém-gravados.
        for (int pass = 0; pass < 2; pass++) {
            JSONArray sent, previous, received = new JSONArray();
            JSONObject data;
            synchronized (LinkStore.class) {
                if (!token.equals(store.token())) return;
                sent = store.pending();
                previous = store.messages();
                data = new JSONObject().put("events", sent).put("receipts", store.receipts());
            }
            for (int i = 0; i < previous.length(); i++) {
                JSONObject item = previous.getJSONObject(i);
                if ("parent".equals(item.optString("sender")) && item.isNull("received")) received.put(item.getString("id"));
            }
            data.put("notify", AlarmReceiver.canNotify(context)).put("chat", true)
                    .put("zone", java.util.TimeZone.getDefault().getID()).put("received", received);
            JSONObject answer;
            try { answer = post("/sync", token, data); }
            catch (ServerError refused) {
                if (refused.status != 401) throw refused;
                synchronized (LinkStore.class) {
                    if (token.equals(store.token())) clearLocal(context);
                }
                return;
            }
            synchronized (LinkStore.class) {
                if (!token.equals(store.token())) return;
                JSONArray alarms = answer.getJSONArray("alarms");
                boolean changed = !alarms.toString().equals(store.alarms().toString());
                if (changed) AlarmReceiver.cancelRemoved(context, alarms);
                store.saveSync(token, answer.getString("child"), alarms, sent);
                if (changed || store.receipts().length() != alarms.length()) {
                    AlarmReceiver.scheduleAll(context);
                    changed = true;
                }
                JSONArray messages = answer.optJSONArray("messages");
                if (messages != null) {
                    String oldId = previous.length() == 0 ? "" : previous.getJSONObject(0).optString("id");
                    store.saveMessages(token, answer.optString("pairing"), messages);
                    JSONObject latest = store.latestMessage();
                    if (latest == null) FamilyMessages.dismiss(context);
                    else if (!oldId.equals(latest.optString("id")) && "parent".equals(latest.optString("sender"))) {
                        FamilyMessages.notifyParentMessage(context, latest.optLong("expires"), false);
                        changed = true;
                    }
                }
                if (!changed) break;
            }
        }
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
