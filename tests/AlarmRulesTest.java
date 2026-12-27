import br.com.timerinfantil.link.AlarmRules;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

public class AlarmRulesTest {
    private static final TimeZone ZONE = TimeZone.getTimeZone("America/New_York"); // tem horário de verão
    private static int checks;
    private static Calendar at(int y, int m, int d, int h, int min) {
        Calendar c = new GregorianCalendar(ZONE); c.clear(); c.set(y, m - 1, d, h, min); return c;
    }
    private static void check(long got, Calendar expected) {
        if (got != (expected == null ? -1 : expected.getTimeInMillis())) throw new AssertionError("caso " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        Calendar sunday = at(2026, 12, 27, 14, 0);
        check(AlarmRules.next("20:00", 127, null, sunday), at(2026, 12, 27, 20, 0));
        check(AlarmRules.next("14:00", 127, null, sunday), at(2026, 12, 28, 14, 0)); // agora não conta
        check(AlarmRules.next("08:00", 1, null, sunday), at(2027, 1, 3, 8, 0)); // só domingo, já passou
        check(AlarmRules.next("08:00", 64, null, sunday), at(2027, 1, 2, 8, 0)); // sábado
        check(AlarmRules.next("07:00", 62, null, sunday), at(2026, 12, 28, 7, 0)); // dias úteis
        check(AlarmRules.next("20:00", 0, "2026-12-27", sunday), at(2026, 12, 27, 20, 0));
        check(AlarmRules.next("08:00", 0, "2026-12-27", sunday), null);
        check(AlarmRules.next("08:00", 0, null, sunday), null);
        check(AlarmRules.next("08:00", 0, "2027-02-01", at(2027, 1, 31, 9, 0)), at(2027, 2, 1, 8, 0));
        check(AlarmRules.next("07:00", 127, null, at(2027, 3, 13, 8, 0)), at(2027, 3, 14, 7, 0)); // muda o fuso
        System.out.println(checks + " verificações de horário OK");
    }
}
