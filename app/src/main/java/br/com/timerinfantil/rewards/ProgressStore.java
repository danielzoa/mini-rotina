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

    /** Only the current timer may award progress. Replaced sessions expire without a growing ledger. */
    public String beginSession() {
        synchronized (ProgressStore.class) {
            String session = java.util.UUID.randomUUID().toString();
            if (!prefs.edit().putString("active_session", session).commit()) {
                // The caller can return home and retry when storage is available.
                return null;
            }
            return session;
        }
    }

    // Uma estrela por sessão concluída. Repetições não contam duas vezes na missão diária.
    public boolean complete(String session, String activity) {
        synchronized (ProgressStore.class) {
        if (session == null || !session.equals(prefs.getString("active_session", ""))) return false;
        if (session.equals(prefs.getString("last_reward_session", ""))) return true;
        String date = today();
        Set<String> done = tasks(date);
        done.add(activity);
        int count = stars();
        return prefs.edit().putInt("stars", count < Integer.MAX_VALUE ? count + 1 : count)
            .putString("mission_date", date).putStringSet("mission_tasks", done)
            .putString("last_reward_session", session).commit();
        }
    }
}
