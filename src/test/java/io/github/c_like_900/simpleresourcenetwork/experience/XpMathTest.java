package io.github.c_like_900.simpleresourcenetwork.experience;

/** Pure exactness checks for Minecraft XP point <-> level math across low, enchanting and endgame ranges. */
public final class XpMathTest {
    private static int checks;

    public static void main(String[] args) {
        // Verify cumulative formula matches iterative sum of vanilla per-level XP costs from level 0 to 500.
        long cumulative = 0L;
        for (int level = 0; level <= 500; level++) {
            check(XpMath.xpForLevel(level) == cumulative, "cumulative XP matches sum at level " + level);
            check(XpMath.levelForXp(cumulative) == level, "inverse level matches threshold at level " + level);
            if (level > 0) {
                check(
                        XpMath.levelForXp(cumulative - 1L) == level - 1,
                        "one below threshold yields level " + (level - 1));
            }
            cumulative += XpMath.xpForNextLevel(level);
        }
        // Iconic vanilla milestones.
        check(XpMath.xpForLevel(1) == 7L, "level 1 is 7 XP");
        check(XpMath.xpForLevel(16) == 352L, "level 16 is 352 XP");
        check(XpMath.xpForLevel(30) == 1_395L, "level 30 is 1395 XP");
        check(XpMath.xpForLevel(31) == 1_507L, "level 31 is 1507 XP");
        check(XpMath.xpForLevel(100) == 30_970L, "level 100 is 30970 XP");

        // Progress in level.
        check(XpMath.progressInLevel(0L) == 0f, "zero XP has zero progress");
        check(XpMath.progressInLevel(1_395L) == 0f, "exact level 30 has zero bar progress");
        float halfLevel0 = XpMath.progressInLevel(3L);
        check(Math.abs(halfLevel0 - (3f / 7f)) < 0.001f, "partial progress at level 0");

        // High endgame capacity round-trip (25,000,000 XP).
        int endgameLevel = XpMath.levelForXp(25_000_000L);
        check(
                XpMath.xpForLevel(endgameLevel) <= 25_000_000L && XpMath.xpForLevel(endgameLevel + 1) > 25_000_000L,
                "25M XP inverse level is exact: " + endgameLevel);

        System.out.println("XpMath: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("XpMathTest: " + message);
        }
    }
}
