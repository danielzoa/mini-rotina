package br.com.timerinfantil.link;

import java.util.Calendar;

/** Regras puras de horário, sem Android, para testar com javac. */
public final class AlarmRules {
    private AlarmRules() { }

    /**
     * Próximo toque estritamente depois de "after", ou -1 se não houver.
     * days é um conjunto de bits (1 = domingo ... 64 = sábado); com 0, vale só a data yyyy-MM-dd.
     */
    public static long next(String time, int days, String date, Calendar after) {
        int hour = Integer.parseInt(time.substring(0, 2)), minute = Integer.parseInt(time.substring(3, 5));
        if (days == 0) {
            if (date == null || date.length() != 10) return -1;
            Calendar once = at(after, hour, minute);
            once.set(Integer.parseInt(date.substring(0, 4)), Integer.parseInt(date.substring(5, 7)) - 1,
                    Integer.parseInt(date.substring(8, 10)));
            return once.getTimeInMillis() > after.getTimeInMillis() ? once.getTimeInMillis() : -1;
        }
        // Até o dia 7: o único dia escolhido pode ser hoje, em um horário que já passou.
        for (int add = 0; add <= 7; add++) {
            Calendar day = at(after, hour, minute);
            day.add(Calendar.DAY_OF_MONTH, add);
            boolean chosen = (days >> (day.get(Calendar.DAY_OF_WEEK) - 1) & 1) == 1;
            if (chosen && day.getTimeInMillis() > after.getTimeInMillis()) return day.getTimeInMillis();
        }
        return -1;
    }

    private static Calendar at(Calendar base, int hour, int minute) {
        Calendar result = (Calendar) base.clone();
        result.set(Calendar.HOUR_OF_DAY, hour);
        result.set(Calendar.MINUTE, minute);
        result.set(Calendar.SECOND, 0);
        result.set(Calendar.MILLISECOND, 0);
        return result;
    }
}
