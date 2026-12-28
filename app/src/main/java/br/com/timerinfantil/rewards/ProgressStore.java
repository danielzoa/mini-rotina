package br.com.timerinfantil.rewards;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Preserva as estrelas antigas; registra atividades distintas por dia. */
public final class ProgressStore {
    private final SharedPreferences prefs;
    public ProgressStore(Context context) {
        prefs = context.getSharedPreferences("rewards", Context.MODE_PRIVATE);
    }
    public int stars() { return Math.max(0, prefs.getInt("stars", 0)); }
    private String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }
    private Set<String> tasks(String date) {
        return date.equals(prefs.getString("mission_date", "")) ?
            new HashSet<>(prefs.getStringSet("mission_tasks", new HashSet<String>())) : new HashSet<>();
    }
    public Set<String> completedToday() { return tasks(today()); }

    /** Each open timer may award progress once. Only the latest few stay open, so the ledger does not grow. */
    public String beginSession() {
        synchronized (ProgressStore.class) {
            String session = java.util.UUID.randomUUID().toString();
            java.util.List<String> open = openSessions();
            open.add(session);
            while (open.size() > 5) open.remove(0);
            if (!prefs.edit().putString("open_sessions", android.text.TextUtils.join(",", open)).commit()) {
                // The caller can return home and retry when storage is available.
                return null;
            }
            return session;
        }
    }

    private java.util.List<String> openSessions() {
        return new java.util.ArrayList<>(java.util.Arrays.asList(prefs.getString("open_sessions", "").split(",")));
    }

    /** A confirmação pelo aviso atualiza a missão sem dar os pontos do timer. */
    public boolean markDone(String activity) {
        synchronized (ProgressStore.class) {
            String date = today();
            Set<String> done = tasks(date);
            if (!done.add(activity)) return true;
            return prefs.edit().putString("mission_date", date).putStringSet("mission_tasks", done).commit();
        }
    }

    // Uma estrela por sessão concluída. Repetições não contam duas vezes na missão diária.
    public boolean complete(String session, String activity) {
        synchronized (ProgressStore.class) {
        if (session == null) return false;
        if (session.equals(prefs.getString("last_reward_session", ""))) return true;
        java.util.List<String> open = openSessions();
        if (!open.remove(session)) return false;
        String date = today();
        Set<String> done = tasks(date);
        done.add(activity);
        int count = stars();
        return prefs.edit().putInt("stars", count < Integer.MAX_VALUE ? count + 1 : count)
            .putString("mission_date", date).putStringSet("mission_tasks", done)
            .putString("open_sessions", android.text.TextUtils.join(",", open))
            .putString("last_reward_session", session).commit();
        }
    }
}
