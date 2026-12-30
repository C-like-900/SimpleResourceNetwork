package io.github.c_like_900.simpleresourcenetwork.automation;

/** Unit tests for Stage IX Automation Trio math, energy scaling, clamping, and safety blacklists. */
public final class AutomationMathTest {
    private static int checks;

    public static void main(String[] args) {
        // Speed tiers & FE/tick
        check(AutomationMath.extraTicksForTier(1) == 1 && AutomationMath.totalMultiplier(1) == 2, "tier 1 is x2");
        check(AutomationMath.extraTicksForTier(2) == 3 && AutomationMath.totalMultiplier(2) == 4, "tier 2 is x4");
        check(AutomationMath.extraTicksForTier(3) == 7 && AutomationMath.totalMultiplier(3) == 8, "tier 3 is x8");
        check(AutomationMath.acceleratorEnergyPerTick(1) == 25, "tier 1 costs 25 FE/t");
        check(AutomationMath.acceleratorEnergyPerTick(2) == 80, "tier 2 costs 80 FE/t");
        check(AutomationMath.acceleratorEnergyPerTick(3) == 220, "tier 3 costs 220 FE/t");
        check("×8".equals(AutomationMath.multiplierLabel(99)), "clamped tier 99 renders x8");

        // Self-acceleration & exploit blacklist
        check(
                AutomationMath.isAccelerationBlacklisted("simple_resource_network:tick_accelerator"),
                "tick_accelerator cannot self-accelerate");
        check(AutomationMath.isAccelerationBlacklisted("simple_resource_network:controller"), "controller blacklisted");
        check(
                AutomationMath.isAccelerationBlacklisted("simple_resource_network:antimatter_condenser"),
                "condenser blacklisted");
        check(
                AutomationMath.isAccelerationBlacklisted("simple_resource_network:matter_synthesizer"),
                "synthesizer blacklisted");
        check(!AutomationMath.isAccelerationBlacklisted("minecraft:wheat"), "wheat allowed for acceleration");
        check(!AutomationMath.isAccelerationBlacklisted("minecraft:furnace"), "furnace allowed for acceleration");

        // Unbreakable blacklist & breaker energy
        check(AutomationMath.isUnbreakableBlockId("minecraft:bedrock"), "bedrock unbreakable");
        check(AutomationMath.isUnbreakableBlockId("minecraft:end_portal_frame"), "end portal frame unbreakable");
        check(!AutomationMath.isUnbreakableBlockId("minecraft:diamond_ore"), "diamond ore breakable");
        check(AutomationMath.breakerEnergyPerBreak(AutomationMath.ENCHANT_NORMAL) == 40, "normal break 40 FE");
        check(AutomationMath.breakerEnergyPerBreak(AutomationMath.ENCHANT_SILK) == 160, "silk break 160 FE");
        check(AutomationMath.breakerEnergyPerBreak(AutomationMath.ENCHANT_FORTUNE) == 200, "fortune break 200 FE");

        // Config clamping
        var ac = new AutomationMath.TickAcceleratorConfig(10, 99);
        check(ac.speedTier() == 3 && ac.redstoneMode() == AutomationMath.RS_LOW, "accelerator config clamped");
        var pc = new AutomationMath.PlacerConfig(1, -5);
        check(pc.intervalTicks() == 5 && pc.redstoneMode() == AutomationMath.RS_ALWAYS, "placer config clamped");
        var bc = new AutomationMath.BreakerConfig(999, true, 50, false, 1);
        check(
                bc.intervalTicks() == 60
                        && bc.matureCropsOnly()
                        && bc.enchantMode() == AutomationMath.ENCHANT_FORTUNE
                        && !bc.whitelist()
                        && bc.redstoneMode() == AutomationMath.RS_HIGH,
                "breaker config clamped");

        // Redstone logic
        check(AutomationMath.redstoneAllows(AutomationMath.RS_ALWAYS, false), "always allows low");
        check(AutomationMath.redstoneAllows(AutomationMath.RS_HIGH, true), "high allows signal");
        check(!AutomationMath.redstoneAllows(AutomationMath.RS_HIGH, false), "high blocks no signal");
        check(AutomationMath.redstoneAllows(AutomationMath.RS_LOW, false), "low allows no signal");
        check(!AutomationMath.redstoneAllows(AutomationMath.RS_LOW, true), "low blocks signal");

        System.out.println("AutomationMathTest: " + checks + " checks passed.");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("AutomationMathTest failed: " + msg);
        }
    }
}
