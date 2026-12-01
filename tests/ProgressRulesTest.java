import br.com.timerinfantil.rewards.ProgressRules;

public class ProgressRulesTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(ProgressRules.xp(0) == 0);
        check(ProgressRules.xp(3) == 30);
        check(ProgressRules.xp(-1) == 0);
        check(ProgressRules.xp(Integer.MAX_VALUE) == 21474836470L);
        check(ProgressRules.level(0) == 1);
        check(ProgressRules.level(4) == 1);
        check(ProgressRules.level(5) == 2);
        check(ProgressRules.levelProgress(4) == 40);
        check(ProgressRules.levelProgress(5) == 0);
        check(ProgressRules.stage(4) == 1);
        check(ProgressRules.stage(5) == 2);
        check(ProgressRules.stage(14) == 2);
        check(ProgressRules.stage(15) == 3);
        check(!ProgressRules.badge(4, 5));
        check(ProgressRules.badge(5, 5));
        System.out.println("15 verificações de progressão OK");
    }
}
