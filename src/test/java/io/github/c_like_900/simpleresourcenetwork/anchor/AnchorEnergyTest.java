package io.github.c_like_900.simpleresourcenetwork.anchor;

import java.util.HashSet;
import java.util.Set;

/** Standalone unit tests for Network Anchor energy scaling, discount math, and status code mapping. */
public final class AnchorEnergyTest {
    private static int checks;

    private AnchorEnergyTest() {}

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("AnchorEnergyTest: " + message);
        }
    }

    public static void main(String[] args) {
        // 1. Zero and negative chunk counts always cost 0 FE/t.
        check(AnchorEnergyCalculator.calculateDrain(0) == 0, "0 chunks drains 0 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(-1) == 0, "-1 chunks drains 0 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(Integer.MIN_VALUE) == 0, "MIN_VALUE chunks drains 0 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(0, 80, 16, 2) == 0, "explicit 0 chunks drains 0 FE/t");

        // 2. Default config fallback values match expected baseline before config load.
        check(AnchorConfig.baseEnergyPerTick() == 80, "default base energy is 80 FE/t");
        check(AnchorConfig.energyPerChunk() == 16, "default per-chunk energy is 16 FE/t");
        check(AnchorConfig.quadraticStep() == 2, "default quadratic step is 2 FE/t");
        check(AnchorConfig.maxChunksPerAnchor() == 128, "default max chunks per anchor is 128");

        // 3. Exact scaling curve: 80 + 16*n + 2*n*(n-1).
        check(AnchorEnergyCalculator.calculateDrain(1) == 96, "1 chunk: 80 + 16 + 0 = 96 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(2) == 116, "2 chunks: 80 + 32 + 4 = 116 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(3) == 140, "3 chunks: 80 + 48 + 12 = 140 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(4) == 168, "4 chunks: 80 + 64 + 24 = 168 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(8) == 320, "8 chunks: 80 + 128 + 112 = 320 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(16) == 816, "16 chunks: 80 + 256 + 480 = 816 FE/t");
        check(AnchorEnergyCalculator.calculateDrain(128) == 34_640, "128 chunks: 80 + 2048 + 32512 = 34640 FE/t");

        // Monotonic strict increase across 1..128 chunks.
        int previous = 0;
        for (int n = 1; n <= 128; n++) {
            int drain = AnchorEnergyCalculator.calculateDrain(n);
            check(drain > previous, "drain strictly increases at n=" + n);
            previous = drain;
        }

        // 4. Custom formula parameters including zero base and zero quadratic step.
        check(AnchorEnergyCalculator.calculateDrain(5, 0, 10, 0) == 50, "pure linear scaling: 5 * 10 = 50");
        check(AnchorEnergyCalculator.calculateDrain(1, 0, 1, 0) == 1, "minimal linear scaling: 1 * 1 = 1");
        check(AnchorEnergyCalculator.calculateDrain(3, -50, 10, 0) == 30, "negative base clamped to 0");

        // 5. Overflow clamping to Integer.MAX_VALUE without wraparound.
        check(
                AnchorEnergyCalculator.calculateDrain(100_000, 80, 16, 10_000) == Integer.MAX_VALUE,
                "large quadratic drain clamps to Integer.MAX_VALUE");
        check(
                AnchorEnergyCalculator.calculateDrain(Integer.MAX_VALUE, 100_000, 100_000, 10_000) == Integer.MAX_VALUE,
                "Integer.MAX_VALUE chunks clamps safely without long overflow");
        check(
                AnchorEnergyCalculator.calculateDrain(50_000, Integer.MAX_VALUE, 100_000, 0) == Integer.MAX_VALUE,
                "addition overflow clamps to Integer.MAX_VALUE");

        // 6. Discount calculation.
        check(AnchorEnergyCalculator.applyDiscount(0, 0.25) == 0, "0 drain stays 0 under discount");
        check(AnchorEnergyCalculator.applyDiscount(-10, 0.25) == 0, "negative drain returns 0");
        check(AnchorEnergyCalculator.applyDiscount(96, 0.0) == 96, "0% discount preserves 96 FE/t");
        check(AnchorEnergyCalculator.applyDiscount(96, 0.25) == 72, "25% discount reduces 96 to 72 FE/t");
        check(AnchorEnergyCalculator.applyDiscount(116, 0.25) == 87, "25% discount reduces 116 to 87 FE/t");
        check(AnchorEnergyCalculator.applyDiscount(100, 1.0) == 1, "100% discount floors positive drain at 1 FE/t");
        check(AnchorEnergyCalculator.applyDiscount(100, 1.5) == 1, "discount > 1.0 clamps to floor of 1 FE/t");
        check(AnchorEnergyCalculator.applyDiscount(100, -0.5) == 100, "negative discount clamps to 0%");

        // 7. AnchorStatus code mapping and metadata integrity.
        Set<Integer> seenCodes = new HashSet<>();
        for (AnchorStatus status : AnchorStatus.values()) {
            check(seenCodes.add(status.code()), "status codes are unique: " + status);
            check(AnchorStatus.byCode(status.code()) == status, "byCode round-trips " + status);
            check(status.label() != null && !status.label().isBlank(), "status has non-empty label: " + status);
            check((status.color() & 0xFF000000) != 0, "status color has alpha channel: " + status);
        }
        check(AnchorStatus.byCode(0) == AnchorStatus.ACTIVE, "code 0 maps to ACTIVE");
        check(AnchorStatus.byCode(1) == AnchorStatus.NO_NETWORK, "code 1 maps to NO_NETWORK");
        check(AnchorStatus.byCode(2) == AnchorStatus.NO_POWER, "code 2 maps to NO_POWER");
        check(AnchorStatus.byCode(3) == AnchorStatus.DUPLICATE, "code 3 maps to DUPLICATE");
        check(AnchorStatus.byCode(4) == AnchorStatus.CONFLICT, "code 4 maps to CONFLICT");
        check(AnchorStatus.byCode(-1) == AnchorStatus.NO_NETWORK, "unknown negative code falls back to NO_NETWORK");
        check(AnchorStatus.byCode(99) == AnchorStatus.NO_NETWORK, "unknown positive code falls back to NO_NETWORK");

        System.out.println("Network Anchor energy & status: " + checks + " checks passed");
    }
}
