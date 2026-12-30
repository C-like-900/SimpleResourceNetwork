package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

/** Pure unit regression suite for Spawn Suppressor and Pheromone Spawner Modulator math and cost bounds. */
public final class SpawnControlMathTest {
    private static int checks;

    private SpawnControlMathTest() {}

    public static void main(String[] args) {
        testSuppressorFilteringAndRadius();
        testModulatorRatesAndConsumableCosts();
        testRedstoneModes();
        System.out.println("SpawnControlMathTest: " + checks + " checks passed");
    }

    private static void testSuppressorFilteringAndRadius() {
        check(
                SpawnControlMath.shouldSuppressMob(SpawnControlMath.FILTER_HOSTILE, true, false),
                "hostile filter blocks monsters");
        check(
                !SpawnControlMath.shouldSuppressMob(SpawnControlMath.FILTER_HOSTILE, false, false),
                "hostile filter allows passive animals");
        check(
                SpawnControlMath.shouldSuppressMob(SpawnControlMath.FILTER_PHANTOMS, true, true)
                        && !SpawnControlMath.shouldSuppressMob(SpawnControlMath.FILTER_PHANTOMS, true, false),
                "phantom filter blocks only phantoms");
        check(SpawnControlMath.shouldSuppressMob(SpawnControlMath.FILTER_ALL, false, false), "all filter blocks all");

        check(SpawnControlMath.insideCubeRadius(0, 64, 0, 32, 96, -32, 32), "exact cube boundary counts inside radius");
        check(!SpawnControlMath.insideCubeRadius(0, 64, 0, 33, 64, 0, 32), "1 block outside radius is not suppressed");
        check(
                SpawnControlMath.suppressorDrainPerTick(128) > SpawnControlMath.suppressorDrainPerTick(16),
                "larger suppression radius scales FE/t fairly");
    }

    private static void testModulatorRatesAndConsumableCosts() {
        check(SpawnControlMath.cycleIntervalTicks(0) == 240, "base spawner interval is 240t");
        check(SpawnControlMath.cycleIntervalTicks(3) == 45, "max speed level cuts interval to 45t");
        check(SpawnControlMath.totalMobsPerCycle(0) == 2, "base pack size is 2");
        check(SpawnControlMath.totalMobsPerCycle(4) == 6, "max pack size is 6");

        var maxed = new SpawnControlMath.ModulatorConfig(3, 4, true, true, true, true, SpawnControlMath.RS_ALWAYS);
        check(SpawnControlMath.sugarCost(maxed) == 3, "speed level 3 costs 3 sugar");
        check(SpawnControlMath.rottenFleshCost(maxed) == 8, "extraMobs 4 costs 8 rotten flesh");
        check(SpawnControlMath.redstoneCost(maxed) == 2, "ignoreConditions costs 2 redstone");
        check(SpawnControlMath.noAiXpCost(maxed, 6) == 120, "NoAI for 6 mobs costs 120 XP");
        check(SpawnControlMath.spiderEyeCost(maxed) == 1, "weakened costs 1 spider eye");
        check(SpawnControlMath.cycleEnergyCost(maxed) == 340, "maxed cycle FE cost sums cleanly to 340 FE");
    }

    private static void testRedstoneModes() {
        check(SpawnControlMath.redstoneAllows(SpawnControlMath.RS_ALWAYS, false), "ALWAYS allows when low");
        check(SpawnControlMath.redstoneAllows(SpawnControlMath.RS_ALWAYS, true), "ALWAYS allows when high");
        check(SpawnControlMath.redstoneAllows(SpawnControlMath.RS_HIGH, true), "RS_HIGH allows when powered");
        check(!SpawnControlMath.redstoneAllows(SpawnControlMath.RS_HIGH, false), "RS_HIGH blocks when unpowered");
        check(SpawnControlMath.redstoneAllows(SpawnControlMath.RS_LOW, false), "RS_LOW allows when unpowered");
        check(!SpawnControlMath.redstoneAllows(SpawnControlMath.RS_LOW, true), "RS_LOW blocks when powered");
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("SpawnControlMathTest: " + msg);
        }
    }
}
