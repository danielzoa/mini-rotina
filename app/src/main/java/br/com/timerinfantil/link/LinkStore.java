package br.com.timerinfantil.link;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Guarda no aparelho a ligação com os pais: token, alarmes recebidos e avisos ainda não enviados. */
public final class LinkStore {
    // Mesma ordem dos nomes históricos de MainActivity e ProgressStore.
    private static final String[] KEYS = {"teeth", "school", "room", "homework", "reading", "sleep"};
    private static final String[] NAMES = {"Escovar os dentes", "Ir para escola", "Arrumar quarto",
        "Dever de casa", "Leitura", "Dormir"};
    private static final String[] LABELS = {"activity_brush_teeth", "activity_school", "activity_clean_room",
        "activity_homework", "activity_reading", "activity_sleep"};
    private final SharedPreferences prefs;

    public LinkStore(Context context) { prefs = context.getSharedPreferences("link", Context.MODE_PRIVATE); }

    public static int index(String task) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(task)) return i;
        return -1;
    }
    public static String name(int index) { return NAMES[index]; }
    public static String labelResource(int index) { return LABELS[index]; }

    public String token() { return prefs.getString("token", null); }
    public boolean linked() { return token() != null; }
    public String child() { return prefs.getString("child", ""); }

    void connect(String token) {
        synchronized (LinkStore.class) { prefs.edit().clear().putString("token", token).commit(); }
    }
    void clear() { synchronized (LinkStore.class) { prefs.edit().clear().commit(); } }

    public JSONArray alarms() { return array("alarms"); }
    JSONArray pending() { synchronized (LinkStore.class) { return array("events"); } }

    private JSONArray array(String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (JSONException broken) { return new JSONArray(); }
    }

    JSONObject alarm(String id) {
        JSONArray list = alarms();
        for (int i = 0; i < list.length(); i++) {
            JSONObject alarm = list.optJSONObject(i);
            if (alarm != null && alarm.optString("id").equals(id)) return alarm;
        }
        return null;
    }

    /** Salva a resposta do servidor e retira só os avisos que ele acabou de confirmar. */
    void saveSync(String usedToken, String child, JSONArray alarms, JSONArray sent) {
        synchronized (LinkStore.class) {
            if (!usedToken.equals(token())) return; // desconectado ou trocado durante o envio
            JSONArray now = array("events"), left = new JSONArray();
            for (int i = 0; i < now.length(); i++) {
                String id = now.optJSONObject(i).optString("id");
                boolean confirmed = false;
                for (int j = 0; j < sent.length(); j++) confirmed |= id.equals(sent.optJSONObject(j).optString("id"));
                if (!confirmed) left.put(now.optJSONObject(i));
            }
            prefs.edit().putString("child", child).putString("alarms", alarms.toString())
                    .putString("events", left.toString()).commit();
        }
    }

    /** kind: "shown" quando o aviso apareceu, "done" quando a criança confirmou. */
    void addEvent(String kind, String task, String label, String alarmId) {
        synchronized (LinkStore.class) {
            if (!linked()) return;
            try {
                JSONArray events = array("events");
                Date now = new Date();
                events.put(new JSONObject().put("id", UUID.randomUUID().toString()).put("kind", kind)
                        .put("task", task).put("label", label == null ? "" : label)
                        .put("alarm", alarmId == null ? JSONObject.NULL : alarmId)
                        .put("day", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now))
                        .put("at", now.getTime()));
                // Sem internet por muito tempo: mantém só os 100 mais recentes, o limite do servidor.
                while (events.length() > 100) events.remove(0);
                prefs.edit().putString("events", events.toString()).commit();
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
    }

    /** Chamado pelo timer quando a estrela é gravada. */
    public static void taskDone(Context context, String historicalName, String alarmId) {
        LinkStore store = new LinkStore(context);
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(historicalName) && store.linked()) {
                store.addEvent("done", KEYS[i], "", alarmId);
                SyncJob.now(context);
            }
        }
    }
}
