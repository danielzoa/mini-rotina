package br.com.timerinfantil.rewards;

/** Progresso cumulativo: sem perdas por ausência ou descanso. */
public final class ProgressRules {
    private ProgressRules() {}
    public static long xp(int stars) { return (long)Math.max(0, stars) * 10; }
    public static int level(int stars) { return Math.max(0, stars) / 5 + 1; }
    public static int levelProgress(int stars) { return Math.max(0, stars) % 5 * 10; }
    public static int stage(int stars) { return stars >= 15 ? 3 : stars >= 5 ? 2 : 1; }
    public static boolean badge(int stars, int threshold) { return stars >= threshold; }
}
