package io.github.c_like_900.simpleresourcenetwork.teleport;

/**
 * Pure, unit-testable math &amp; balance rules for Stage VII — 1:1 Quantum Pads (2-second stand-to-teleport) and the
 * FE-charged handheld Return Teleporter.
 */
public final class TeleportMath {
    public static final int CHARGE_TICKS = 40; // Exact 2.0 seconds at 20 TPS

    public static final int PAD_MIN_FE = 500;
    public static final int PAD_MAX_SAME_DIM_FE = 25_000;
    public static final int PAD_CROSS_DIM_FE = 35_000;

    public static final int RETURN_MAX_ENERGY = 200_000;
    public static final int RETURN_FACTORY_ENERGY = 50_000;
    public static final int RETURN_PASSIVE_RECHARGE_PER_SEC = 10_000;
    public static final int RETURN_MIN_FE = 1_000;
    public static final int RETURN_MAX_SAME_DIM_FE = 50_000;
    public static final int RETURN_CROSS_DIM_FE = 65_000;

    private TeleportMath() {}

    public static int padEnergyCost(double distanceBlocks, boolean crossDimension) {
        if (crossDimension) {
            return PAD_CROSS_DIM_FE;
        }
        long scaled = PAD_MIN_FE + Math.round(Math.max(0.0, distanceBlocks) * 4.0);
        return (int) Math.clamp(scaled, PAD_MIN_FE, PAD_MAX_SAME_DIM_FE);
    }

    public static int returnEnergyCost(double distanceBlocks, boolean crossDimension) {
        if (crossDimension) {
            return RETURN_CROSS_DIM_FE;
        }
        long scaled = RETURN_MIN_FE + Math.round(Math.max(0.0, distanceBlocks) * 8.0);
        return (int) Math.clamp(scaled, RETURN_MIN_FE, RETURN_MAX_SAME_DIM_FE);
    }

    public static double progressFraction(int ticks) {
        return Math.clamp(ticks / (double) CHARGE_TICKS, 0.0, 1.0);
    }

    public static String formatChargeBar(String prefix, int ticks) {
        int clamped = Math.clamp(ticks, 0, CHARGE_TICKS);
        int segs = 10;
        int filled = Math.clamp((int) Math.round(progressFraction(clamped) * segs), 0, segs);
        double remSec = Math.max(0.0, (CHARGE_TICKS - clamped) / 20.0);
        return String.format(
                java.util.Locale.ROOT,
                "%s [%s%s] %.1fс",
                prefix,
                "█".repeat(filled),
                "░".repeat(segs - filled),
                remSec);
    }
}
