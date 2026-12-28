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

    // Identificador por vínculo, sem expor a credencial nos intents dos timers.
    public String generation() {
        synchronized (LinkStore.class) {
            if (!linked()) return "";
            if (!prefs.contains("generation")) prefs.edit().putString("generation", UUID.randomUUID().toString()).apply();
            return prefs.getString("generation", "");
        }
    }
    public String pairing() { return prefs.getString("pairing", ""); }
    public JSONArray messages() { return array("messages"); }
    JSONArray receipts() { return array("receipts"); }
    void saveReceipts(JSONArray receipts) { prefs.edit().putString("receipts", receipts.toString()).apply(); }

    void saveMessages(String usedToken, String pairing, JSONArray messages) throws java.io.IOException {
        synchronized (LinkStore.class) {
            if (usedToken.equals(token()) && !prefs.edit().putString("pairing", pairing)
                    .putString("messages", messages.toString()).commit()) throw new java.io.IOException("Message storage failed");
        }
    }
    public JSONObject latestMessage() {
        JSONArray list = messages();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.optJSONObject(i);
            if (item != null && item.optLong("expires") > System.currentTimeMillis()) return item;
        }
        return null;
    }
    public void listen(SharedPreferences.OnSharedPreferenceChangeListener listener, boolean on) {
        if (on) prefs.registerOnSharedPreferenceChangeListener(listener);
        else prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }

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
    void saveSync(String usedToken, String child, JSONArray alarms, JSONArray sent) throws java.io.IOException {
        synchronized (LinkStore.class) {
            if (!usedToken.equals(token())) return; // desconectado ou trocado durante o envio
            JSONArray now = array("events"), left = new JSONArray();
            for (int i = 0; i < now.length(); i++) {
                String id = now.optJSONObject(i).optString("id");
                boolean confirmed = false;
                for (int j = 0; j < sent.length(); j++) confirmed |= id.equals(sent.optJSONObject(j).optString("id"));
                if (!confirmed) left.put(now.optJSONObject(i));
            }
            if (!prefs.edit().putString("child", child).putString("alarms", alarms.toString())
                    .putString("events", left.toString()).commit()) {
                saveReceipts(new JSONArray());
                throw new java.io.IOException("Schedule storage failed");
            }
        }
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public boolean current(String id, long version, String day) {
        JSONObject item = alarm(id);
        return item != null && item.optLong("updated") == version && today().equals(day);
    }

    /** Uma ocorrência pertence a uma data e à versão recebida naquele aparelho. */
    void addEvent(String kind, String task, String label, String alarmId) {
        synchronized (LinkStore.class) {
            if (!linked()) return;
            try {
                JSONArray events = array("events");
                Date now = new Date();
                JSONObject item = alarmId == null ? null : alarm(alarmId);
                if (alarmId != null && item == null) return;
                String day = today();
                String id = item == null ? UUID.randomUUID().toString() :
                        UUID.nameUUIDFromBytes((alarmId + ":" + item.optLong("updated") + ":" + day + ":" + kind)
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
                events.put(new JSONObject().put("id", id).put("kind", kind)
                        .put("task", task).put("label", label == null ? "" : label)
                        .put("alarm", alarmId == null ? JSONObject.NULL : alarmId)
                        .put("day", day).put("occurrence", day).put("revision", item == null ? 0 : item.optLong("updated"))
                        .put("at", now.getTime()));
                // Sem internet por muito tempo: mantém só os 100 mais recentes, o limite do servidor.
                while (events.length() > 100) events.remove(0);
                prefs.edit().putString("events", events.toString()).commit();
            } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
    }

    /** Chamado pelo timer quando a estrela é gravada. */
    public static void taskDone(Context context, String historicalName, String alarmId) {
        record(context, historicalName, alarmId, "done");
    }

    public static void taskStarted(Context context, String historicalName, String alarmId) {
        record(context, historicalName, alarmId, "started");
    }

    private static void record(Context context, String historicalName, String alarmId, String kind) {
        LinkStore store = new LinkStore(context);
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(historicalName) && store.linked()) {
                store.addEvent(kind, KEYS[i], "", alarmId);
                SyncJob.now(context);
            }
        }
    }
}
