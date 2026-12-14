package io.github.c_like_900.simpleresourcenetwork.pipe;

/**
 * Pure progression throughput and energy-upkeep formulas for logistic pipes. Autonomous pipes (or networks with 0 pipe
 * upgrades) cost 0 FE/t; synced pipe branches scale FE/t upkeep with unlocked upgrade levels and active endpoints.
 */
public final class PipeEnergyCalculator {
    public static final int SPEED_UPGRADE_WEIGHT = 2;
    public static final int THROUGHPUT_UPGRADE_WEIGHT = 2;
    public static final int PULL_UPGRADE_WEIGHT = 4;
    public static final int SMART_UPGRADE_WEIGHT = 4;

    private static final int[] INTERVAL_BY_LEVEL = {20, 14, 8, 4, 2, 1};
    private static final int[] ITEM_BATCH_BY_LEVEL = {4, 8, 16, 32, 48, 64};
    private static final int[] FLUID_GAS_BY_LEVEL = {250, 500, 1_000, 4_000, 8_000, 16_000};
    private static final int[] ENERGY_BY_LEVEL = {512, 2_048, 8_192, 32_768, 131_072, 524_288};
    private static final long[] XP_SOURCE_BY_LEVEL = {25L, 100L, 400L, 1_600L, 6_400L, 25_000L};
    private static final long[] SOUL_BY_LEVEL = {1L, 4L, 16L, 64L, 256L, 1_024L};

    private PipeEnergyCalculator() {}

    public static int intervalTicks(int speedLevel) {
        return INTERVAL_BY_LEVEL[Math.clamp(speedLevel, 0, INTERVAL_BY_LEVEL.length - 1)];
    }

    public static int itemBatch(int throughputLevel) {
        return ITEM_BATCH_BY_LEVEL[Math.clamp(throughputLevel, 0, ITEM_BATCH_BY_LEVEL.length - 1)];
    }

    public static int fluidOrGasAmount(int throughputLevel) {
        return FLUID_GAS_BY_LEVEL[Math.clamp(throughputLevel, 0, FLUID_GAS_BY_LEVEL.length - 1)];
    }

    public static int energyAmount(int throughputLevel) {
        return ENERGY_BY_LEVEL[Math.clamp(throughputLevel, 0, ENERGY_BY_LEVEL.length - 1)];
    }

    public static long xpOrSourceAmount(int throughputLevel) {
        return XP_SOURCE_BY_LEVEL[Math.clamp(throughputLevel, 0, XP_SOURCE_BY_LEVEL.length - 1)];
    }

    public static long soulAmount(int throughputLevel) {
        return SOUL_BY_LEVEL[Math.clamp(throughputLevel, 0, SOUL_BY_LEVEL.length - 1)];
    }

    public static long transferAmount(PipeChannel channel, int throughputLevel) {
        return switch (channel) {
            case ITEM -> itemBatch(throughputLevel);
            case FLUID, GAS -> fluidOrGasAmount(throughputLevel);
            case ENERGY -> energyAmount(throughputLevel);
            case EXPERIENCE, SOURCE -> xpOrSourceAmount(throughputLevel);
            case SOUL -> soulAmount(throughputLevel);
        };
    }

    /** Upgrade weight sum across the four pipe progression attributes. Zero means no upgrades are active. */
    public static int upgradeWeight(int speedLevel, int throughputLevel, int pullLevel, int smartLevel) {
        int s = Math.clamp(speedLevel, 0, 5);
        int t = Math.clamp(throughputLevel, 0, 5);
        int p = Math.clamp(pullLevel, 0, 1);
        int m = Math.clamp(smartLevel, 0, 1);
        return s * SPEED_UPGRADE_WEIGHT
                + t * THROUGHPUT_UPGRADE_WEIGHT
                + p * PULL_UPGRADE_WEIGHT
                + m * SMART_UPGRADE_WEIGHT;
    }

    /**
     * FE/t drain added to the controller for a single synced pipe branch. Strictly 0 when no pipe upgrades are
     * unlocked; scales up smoothly with both unlocked upgrade levels and active EXTRACT/PULL endpoints in the branch.
     */
    public static int branchDrain(
            int speedLevel, int throughputLevel, int pullLevel, int smartLevel, int activeEndpoints) {
        int weight = upgradeWeight(speedLevel, throughputLevel, pullLevel, smartLevel);
        if (weight <= 0) {
            return 0;
        }
        int endpoints = Math.max(0, activeEndpoints);
        return (int) Math.clamp(Math.round(weight * (1.0 + endpoints * 0.5)), 1L, Integer.MAX_VALUE);
    }
}
