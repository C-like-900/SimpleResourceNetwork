package io.github.c_like_900.simpleresourcenetwork.deconstructor;

/**
 * Pure unit verification of Quantum Deconstructor КПД bounds, durability scaling, fractional credits, and anti-cycle
 * rules.
 */
public final class DeconstructorMathTest {
    private static int checks;

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("DeconstructorMathTest: " + msg);
        }
    }

    public static void main(String[] args) {
        // 1. КПД strictly bounded to 25%..50%
        check(DeconstructorMath.clampEfficiencyPercent(0) == 25, "below min clamps to 25%");
        check(DeconstructorMath.clampEfficiencyPercent(25) == 25, "25% preserved");
        check(DeconstructorMath.clampEfficiencyPercent(37) == 37, "37% preserved");
        check(DeconstructorMath.clampEfficiencyPercent(50) == 50, "50% preserved");
        check(DeconstructorMath.clampEfficiencyPercent(100) == 50, "above max strictly capped at 50%");

        // 2. Linear durability scaling prevents mob-farm dupes
        check(Math.abs(DeconstructorMath.durabilityFactor(0, 240) - 1.0) < 1e-9, "undamaged = 1.0");
        check(Math.abs(DeconstructorMath.durabilityFactor(120, 240) - 0.5) < 1e-9, "half damaged = 0.5");
        check(Math.abs(DeconstructorMath.durabilityFactor(240, 240) - 0.0) < 1e-9, "fully broken = 0.0");
        check(Math.abs(DeconstructorMath.durabilityFactor(0, 0) - 1.0) < 1e-9, "non-damageable = 1.0");

        // 3. Deterministic fractional credit conservation over 100 items
        // Example: 25% damaged iron chestplate (8 ingots * 25% КПД * 25% durability = 0.50 ingot per piece)
        double credit = 0.0;
        int totalEmitted = 0;
        double yield = DeconstructorMath.effectiveYieldRatio(25, 0.25);
        for (int i = 0; i < 100; i++) {
            var step = DeconstructorMath.applyFractionalYield(credit, 8, yield);
            totalEmitted += step.emittedWhole();
            credit = step.nextCredit();
            check(credit >= 0.0 && credit < 1.0, "fractional credit always stays in [0, 1)");
        }
        check(totalEmitted == 50 && credit == 0.0, "100x (8 * 0.25 * 0.25) emits exact 50 ingots with zero drift");

        // Full durability diamond sword at 50% КПД (2 diamonds -> 1 diamond, 1 stick -> 0.5 stick)
        var dStep = DeconstructorMath.applyFractionalYield(0.0, 2, DeconstructorMath.effectiveYieldRatio(50, 1.0));
        check(dStep.emittedWhole() == 1 && dStep.nextCredit() == 0.0, "50% of 2 diamonds = exact 1 diamond");
        var sStep1 = DeconstructorMath.applyFractionalYield(0.0, 1, DeconstructorMath.effectiveYieldRatio(50, 1.0));
        var sStep2 =
                DeconstructorMath.applyFractionalYield(
                        sStep1.nextCredit(), 1, DeconstructorMath.effectiveYieldRatio(50, 1.0));
        check(sStep1.emittedWhole() == 0 && sStep2.emittedWhole() == 1, "two 0.5 stick yields combine into 1 stick");

        // 4. Energy cost scaling
        check(DeconstructorMath.energyCostForSpeedLevel(0) == 1_200, "lv0 costs 1,200 FE");
        check(DeconstructorMath.energyCostForSpeedLevel(4) == 2_400, "lv4 costs 2,400 FE");

        // 5. Anti-cycle / anti-packaging recipe shape guards
        check(!DeconstructorMath.isSafeRecipeShape(1, 1, 9), "rejects 1 block -> 9 ingots unpacking");
        check(!DeconstructorMath.isSafeRecipeShape(9, 1, 1), "rejects 9 ingots -> 1 storage block");
        check(!DeconstructorMath.isSafeRecipeShape(1, 1, 1), "rejects 1 -> 1 trivial conversion");
        check(DeconstructorMath.isSafeRecipeShape(8, 1, 1), "accepts iron chestplate (8 iron -> 1)");
        check(DeconstructorMath.isSafeRecipeShape(3, 2, 1), "accepts sword (2 metal + 1 stick -> 1)");
        check(DeconstructorMath.isSafeRecipeShape(7, 2, 16), "accepts rails (6 iron + 1 stick -> 16)");

        // 6. Grindstone XP formula sanity
        check(DeconstructorMath.xpFromEnchantmentMinCost(0) == 0, "zero cost -> 0 XP");
        check(DeconstructorMath.xpFromEnchantmentMinCost(20) == 15, "minCost 20 -> 15 XP");

        System.out.println("DeconstructorMathTest: " + checks + " checks passed.");
    }
}
