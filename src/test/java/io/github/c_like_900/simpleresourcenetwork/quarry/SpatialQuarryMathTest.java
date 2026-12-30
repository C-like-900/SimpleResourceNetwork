package io.github.c_like_900.simpleresourcenetwork.quarry;

import io.github.c_like_900.simpleresourcenetwork.network.FieldWirelessLink;

/** Unit tests for Stage X Clean Spatial Quarry math, FE balance, field-link tax, and active machine cap. */
public final class SpatialQuarryMathTest {
    private static int checks;

    public static void main(String[] args) {
        // Balanced slow base speed -> steep FE scaling
        check(SpatialQuarryMath.ticksPerBlock(1) == 30, "tier 1 is deliberately slow (30t/block)");
        check(SpatialQuarryMath.ticksPerBlock(2) == 15, "tier 2 is 15t/block");
        check(SpatialQuarryMath.ticksPerBlock(3) == 6, "tier 3 is 6t/block");

        check(SpatialQuarryMath.baseEnergyPerBlock(1) == 350, "tier 1 base 350 FE");
        check(SpatialQuarryMath.baseEnergyPerBlock(2) == 700, "tier 2 base 700 FE");
        check(SpatialQuarryMath.baseEnergyPerBlock(3) == 1_400, "tier 3 base 1400 FE");

        // Enchant surcharge + remote field-link tax (x1 wired, x2 same-dim, x3 cross-dim)
        check(
                SpatialQuarryMath.totalEnergyPerBlock(1, SpatialQuarryMath.ENCHANT_NORMAL, 1) == 350,
                "wired normal tier 1 = 350 FE");
        check(
                SpatialQuarryMath.totalEnergyPerBlock(1, SpatialQuarryMath.ENCHANT_SILK, 2) == 1_500,
                "same-dim remote silk tier 1 = (350+400)*2 = 1500 FE");
        check(
                SpatialQuarryMath.totalEnergyPerBlock(3, SpatialQuarryMath.ENCHANT_FORTUNE, 3) == 5_550,
                "cross-dim remote fortune tier 3 = (1400+450)*3 = 5550 FE");

        // FieldWirelessLink cap & tax math
        check(FieldWirelessLink.maxFieldMachines(0) == 2, "base field machine cap is 2");
        check(FieldWirelessLink.maxFieldMachines(2) == 4, "level 2 relay connections raises cap to 4");
        check(FieldWirelessLink.maxFieldMachines(10) == 6, "max field machine cap clamps at 6");
        check(FieldWirelessLink.energyTaxMultiplier(false, true) == 1, "wired tax is x1");
        check(FieldWirelessLink.energyTaxMultiplier(true, true) == 2, "same-dim remote tax is x2");
        check(FieldWirelessLink.energyTaxMultiplier(true, false) == 3, "cross-dim remote tax is x3");

        // Trash & ore classification
        check(SpatialQuarryMath.isTrashBlockId("minecraft:stone"), "stone is trash");
        check(SpatialQuarryMath.isTrashBlockId("minecraft:deepslate"), "deepslate is trash");
        check(!SpatialQuarryMath.isTrashBlockId("minecraft:diamond_ore"), "diamond ore is not trash");
        check(SpatialQuarryMath.isValuableOreId("minecraft:deepslate_diamond_ore"), "deepslate diamond ore valuable");
        check(SpatialQuarryMath.isValuableOreId("minecraft:ancient_debris"), "ancient debris valuable");
        check(!SpatialQuarryMath.isValuableOreId("minecraft:stone"), "stone is not valuable ore");

        // Config clamping
        var cfg = new SpatialQuarryMath.QuarryConfig(999, 5, 9, 9, true, false, 99);
        check(
                cfg.radius() == SpatialQuarryMath.MAX_RADIUS
                        && cfg.mode() == SpatialQuarryMath.MODE_FULL_EXCAVATE
                        && cfg.speedTier() == 3
                        && cfg.enchantMode() == SpatialQuarryMath.ENCHANT_FORTUNE
                        && cfg.redstoneMode() == SpatialQuarryMath.RS_LOW,
                "quarry config clamps cleanly");

        System.out.println("SpatialQuarryMathTest: " + checks + " checks passed.");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("SpatialQuarryMathTest failed: " + msg);
        }
    }
}
