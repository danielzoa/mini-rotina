package br.com.timerinfantil.rewards;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Saves the order and duration of the six built-in activities on this device. */
public final class RoutineStore {
    private final SharedPreferences prefs;
    private static final int[] DEFAULT_MINUTES = {2, 10, 15, 20, 10, 5};

    public RoutineStore(Context context) {
        prefs = context.getSharedPreferences("routine", Context.MODE_PRIVATE);
    }

    public List<Integer> order() {
        List<Integer> result = new ArrayList<>();
        for (String value : prefs.getString("order", "0,1,2,3,4,5").split(",")) {
            try {
                int index = Integer.parseInt(value);
                if (index >= 0 && index < DEFAULT_MINUTES.length && !result.contains(index)) result.add(index);
            } catch (NumberFormatException ignored) { /* Keep defaults for older or damaged entries. */ }
        }
        for (int i = 0; i < DEFAULT_MINUTES.length; i++) if (!result.contains(i)) result.add(i);
        return result;
    }

    public int minutes(int activity) {
        return Math.max(1, Math.min(120, prefs.getInt("minutes_" + activity, DEFAULT_MINUTES[activity])));
    }

    public boolean save(List<Integer> order, int[] minutes) {
        if (order == null || minutes == null || minutes.length != DEFAULT_MINUTES.length ||
                order.size() != DEFAULT_MINUTES.length || new java.util.HashSet<>(order).size() != order.size()) return false;
        SharedPreferences.Editor editor = prefs.edit();
        StringBuilder sequence = new StringBuilder();
        for (int index : order) {
            if (index < 0 || index >= DEFAULT_MINUTES.length || minutes[index] < 1 || minutes[index] > 120) return false;
            if (sequence.length() > 0) sequence.append(',');
            sequence.append(index);
            editor.putInt("minutes_" + index, minutes[index]);
        }
        return editor.putString("order", sequence.toString()).commit();
    }
}
