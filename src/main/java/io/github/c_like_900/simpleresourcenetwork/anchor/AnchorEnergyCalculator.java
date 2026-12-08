package io.github.c_like_900.simpleresourcenetwork.anchor;

/** Pure energy scaling math for the Network Anchor, shared by server logic and standalone unit tests. */
public final class AnchorEnergyCalculator {
    private AnchorEnergyCalculator() {}

    /**
     * Calculates raw FE/t drain for the given number of force-loaded chunks: {@code base + perChunk * n + quadraticStep
     * * n * (n - 1)}, clamped to {@link Integer#MAX_VALUE}. Returns {@code 0} when {@code chunkCount <= 0}.
     */
    public static int calculateDrain(int chunkCount, int base, int perChunk, int quadraticStep) {
        if (chunkCount <= 0) {
            return 0;
        }
        long safeBase = Math.max(0L, base);
        long safePerChunk = Math.max(0L, perChunk);
        long safeQuadratic = Math.max(0L, quadraticStep);
        long count = chunkCount;
        try {
            long linear = Math.multiplyExact(safePerChunk, count);
            long pairs = Math.multiplyExact(count, count - 1L);
            long quadratic = Math.multiplyExact(safeQuadratic, pairs);
            long total = Math.addExact(Math.addExact(safeBase, linear), quadratic);
            return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
        } catch (ArithmeticException overflow) {
            return Integer.MAX_VALUE;
        }
    }

    /** Calculates raw FE/t drain using the active {@link AnchorConfig} values. */
    public static int calculateDrain(int chunkCount) {
        return calculateDrain(
                chunkCount,
                AnchorConfig.baseEnergyPerTick(),
                AnchorConfig.energyPerChunk(),
                AnchorConfig.quadraticStep());
    }

    /**
     * Applies a fractional efficiency discount (clamped to {@code [0.0, 1.0]}) to a raw FE/t drain. Returns {@code 0}
     * when {@code rawDrain <= 0}, otherwise at least {@code 1}.
     */
    public static int applyDiscount(int rawDrain, double discount) {
        if (rawDrain <= 0) {
            return 0;
        }
        double clampedDiscount = Math.clamp(discount, 0.0, 1.0);
        long discounted = Math.round(rawDrain * (1.0 - clampedDiscount));
        return (int) Math.clamp(discounted, 1L, Integer.MAX_VALUE);
    }
}
