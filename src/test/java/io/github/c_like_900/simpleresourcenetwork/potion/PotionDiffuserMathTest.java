package io.github.c_like_900.simpleresourcenetwork.potion;

/** Pure unit tests for Stage VIII — Alchemical Potion Diffuser ×6 efficiency, target filtering, and FE pricing. */
public final class PotionDiffuserMathTest {
    private static int checks;

    public static void main(String[] args) {
        check(
                PotionDiffuserMath.bottleDurationToChargeTicks(3600) == 21_600,
                "3-minute potion expands ×6 to 18 minutes (21,600 ticks)");
        check(
                PotionDiffuserMath.bottleDurationToChargeTicks(1) == 3_600,
                "instant/short potion gets minimum 600*6 = 3,600 ticks");
        check(
                PotionDiffuserMath.bottleDurationToChargeTicks(999_999) == PotionDiffuserMath.MAX_CHANNEL_CHARGE_TICKS,
                "charge capped cleanly at 60 min");

        check(PotionDiffuserMath.pulseEnergyCost(24, 0) == 0, "0 active channels = 0 FE");
        check(PotionDiffuserMath.pulseEnergyCost(24, 2) == 84, "radius 24 + 2 channels = 20+24+40 = 84 FE/pulse");

        check(
                PotionDiffuserMath.targetMatches(PotionDiffuserMath.TARGET_PLAYERS, true, false),
                "PLAYERS matches player");
        check(
                !PotionDiffuserMath.targetMatches(PotionDiffuserMath.TARGET_PLAYERS, false, true),
                "PLAYERS ignores hostile mob");
        check(PotionDiffuserMath.targetMatches(PotionDiffuserMath.TARGET_HOSTILE, false, true), "HOSTILE matches mob");
        check(PotionDiffuserMath.targetMatches(PotionDiffuserMath.TARGET_ALL, false, false), "ALL matches passive");

        check(PotionDiffuserMath.formatDuration(21_600).equals("18:00"), "21600 ticks formats as 18:00");
        check(PotionDiffuserMath.formatDuration(2_500).equals("02:05"), "2500 ticks formats as 02:05");

        var clamped = new PotionDiffuserMath.DiffuserConfig(200, 99, -5);
        check(
                clamped.radius() == 48 && clamped.targetMode() == 2 && clamped.redstoneMode() == 0,
                "config clamps bounds");

        System.out.println("PotionDiffuserMathTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("PotionDiffuserMathTest FAILED: " + msg);
        }
    }
}
