package io.github.c_like_900.simpleresourcenetwork.fluid;

/** Pure regression checks for fluid volume formatting and fill ratios. */
public final class FluidFormatTest {
    private static int checks;

    public static void main(String[] args) {
        check(FluidFormat.formatAmount(0).equals("0 mB"), "zero millibuckets");
        check(FluidFormat.formatAmount(500).equals("500 mB"), "sub-bucket millibuckets");
        check(FluidFormat.formatAmount(1_000).equals("1 B"), "exact single bucket");
        check(FluidFormat.formatAmount(1_500).equals("1.5 B"), "fractional bucket");
        check(FluidFormat.formatAmount(32_000).equals("32 B"), "whole buckets");
        check(FluidFormat.formatAmount(1_000_000).equals("1 kB"), "exact kilobucket");
        check(FluidFormat.formatAmount(16_384_000).equals("16.4 kB"), "fractional kilobuckets");
        check(FluidFormat.formatAmount(1_250_000_000L).equals("1.25 MB"), "megabuckets");
        check(FluidFormat.formatCapacity(32_000).equals("/ 32 B"), "capacity label");

        check(FluidFormat.compactCellAmount(0).equals("0m"), "compact zero");
        check(FluidFormat.compactCellAmount(750).equals("750m"), "compact sub-bucket");
        check(FluidFormat.compactCellAmount(16_000).equals("16B"), "compact buckets");
        check(FluidFormat.compactCellAmount(16_384_000).equals("16kB"), "compact kilobuckets");

        check(FluidFormat.fill(0, 32_000) == 0f, "empty fill ratio");
        check(FluidFormat.fill(16_000, 32_000) == 0.5f, "half fill ratio");
        check(FluidFormat.fill(64_000, 32_000) == 1f, "over-capacity fill clamped to one");
        check(FluidFormat.fill(1_000, 0) == 0f, "zero capacity safely yields zero fill");

        System.out.println("FluidFormat: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("FluidFormatTest: " + message);
        }
    }
}
