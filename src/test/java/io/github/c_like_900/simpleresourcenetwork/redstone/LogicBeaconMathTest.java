package io.github.c_like_900.simpleresourcenetwork.redstone;

/**
 * Pure unit regression suite for Logic Beacon condition evaluation, hysteresis latching, analog scaling &amp; bounds.
 */
public final class LogicBeaconMathTest {
    private static int checks;

    private LogicBeaconMathTest() {}

    public static void main(String[] args) {
        testResourceThresholdAndAnalog();
        testEnergyHysteresisLatchCycle();
        testAutocraftModes();
        testPlayerProximityDigitalAndAnalog();
        testRadioReceiverLogic();
        testConfigClamping();
        System.out.println("LogicBeaconMathTest: " + checks + " checks passed");
    }

    private static void testRadioReceiverLogic() {
        LogicBeaconConfig directAnalog =
                new LogicBeaconConfig(
                        "Сирена",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.RADIO_RECEIVER,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12,
                        "",
                        LogicBeaconConfig.RADIO_OP_DIRECT,
                        0);
        check(LogicBeaconEvaluator.evaluateRadioReceiver(directAnalog, 11, 0).signal() == 11, "radio analog passes 11");
        check(LogicBeaconEvaluator.evaluateRadioReceiver(directAnalog, 0, 15).signal() == 0, "direct ignores ch2");

        LogicBeaconConfig andCfg =
                new LogicBeaconConfig(
                        "A",
                        RedstoneBeaconMode.TOGGLE,
                        13,
                        LogicBeaconKind.RADIO_RECEIVER,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12,
                        "B",
                        LogicBeaconConfig.RADIO_OP_AND,
                        2);
        check(LogicBeaconEvaluator.evaluateRadioReceiver(andCfg, 15, 0).signal() == 0, "AND requires both channels");
        check(LogicBeaconEvaluator.evaluateRadioReceiver(andCfg, 4, 9).signal() == 13, "AND emits strength 13");

        LogicBeaconConfig orAnalog =
                new LogicBeaconConfig(
                        "A",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.RADIO_RECEIVER,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12,
                        "B",
                        LogicBeaconConfig.RADIO_OP_OR,
                        0);
        check(LogicBeaconEvaluator.evaluateRadioReceiver(orAnalog, 3, 12).signal() == 12, "OR analog takes max(3,12)");
    }

    private static void testResourceThresholdAndAnalog() {
        LogicBeaconConfig lessCfg =
                new LogicBeaconConfig(
                        "c",
                        RedstoneBeaconMode.TOGGLE,
                        12,
                        LogicBeaconKind.RESOURCE,
                        LogicBeaconResourceType.ITEM,
                        "minecraft:iron_ingot",
                        100L,
                        LogicBeaconConfig.OP_LESS,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12);
        var low = LogicBeaconEvaluator.evaluateResource(lessCfg, 50L);
        check(low.powered() && low.signal() == 12, "stored 50 < 100 outputs configured strength 12");
        var exact = LogicBeaconEvaluator.evaluateResource(lessCfg, 100L);
        check(!exact.powered() && exact.signal() == 0, "stored 100 is not < 100");

        LogicBeaconConfig atLeastCfg =
                new LogicBeaconConfig(
                        "c",
                        RedstoneBeaconMode.TOGGLE,
                        9,
                        LogicBeaconKind.RESOURCE,
                        LogicBeaconResourceType.FLUID,
                        "minecraft:water",
                        1000L,
                        LogicBeaconConfig.OP_AT_LEAST,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12);
        check(
                LogicBeaconEvaluator.evaluateResource(atLeastCfg, 1000L).signal() == 9,
                "1000 >= 1000 triggers strength 9");
        check(LogicBeaconEvaluator.evaluateResource(atLeastCfg, 999L).signal() == 0, "999 < 1000 stays OFF");

        LogicBeaconConfig analogCfg =
                new LogicBeaconConfig(
                        "c",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.RESOURCE,
                        LogicBeaconResourceType.XP,
                        "",
                        1000L,
                        LogicBeaconConfig.OP_LESS,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12);
        check(LogicBeaconEvaluator.evaluateResource(analogCfg, 0L).signal() == 0, "analog 0/1000 == 0");
        check(LogicBeaconEvaluator.evaluateResource(analogCfg, 500L).signal() == 8, "analog 500/1000 == 8");
        check(LogicBeaconEvaluator.evaluateResource(analogCfg, 5000L).signal() == 15, "analog clamped to 15");
    }

    private static void testEnergyHysteresisLatchCycle() {
        LogicBeaconConfig cfg =
                new LogicBeaconConfig(
                        "gen",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.ENERGY_HYSTERESIS,
                        LogicBeaconResourceType.ENERGY,
                        "",
                        100L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12);

        // Starts at 50% unlatched -> stays OFF
        var r50 = LogicBeaconEvaluator.evaluateEnergyHysteresis(cfg, 50_000, 100_000, false);
        check(!r50.powered() && !r50.nextHysteresisState(), "50% unlatched stays OFF");

        // Drops to 15% (<= 20%) -> latches ON!
        var r15 = LogicBeaconEvaluator.evaluateEnergyHysteresis(cfg, 15_000, 100_000, r50.nextHysteresisState());
        check(r15.powered() && r15.signal() == 15 && r15.nextHysteresisState(), "15% latches hysteresis ON");

        // Blackout 0% -> stays ON!
        var r0 = LogicBeaconEvaluator.evaluateEnergyHysteresis(cfg, 0, 100_000, r15.nextHysteresisState());
        check(r0.powered() && r0.signal() == 15 && r0.nextHysteresisState(), "0% blackout keeps generators ON");

        // Charges back up to 60% (between 20% and 90%) -> MUST stay latched ON (no flicker)!
        var r60 = LogicBeaconEvaluator.evaluateEnergyHysteresis(cfg, 60_000, 100_000, r0.nextHysteresisState());
        check(r60.powered() && r60.nextHysteresisState(), "60% mid-band remains latched ON");

        // Reaches 90% (>= maxPercent) -> unlatches OFF!
        var r90 = LogicBeaconEvaluator.evaluateEnergyHysteresis(cfg, 90_000, 100_000, r60.nextHysteresisState());
        check(!r90.powered() && r90.signal() == 0 && !r90.nextHysteresisState(), "90% unlatches OFF cleanly");

        // Analog energy mode outputs proportional 0..15
        LogicBeaconConfig analogEnergy =
                new LogicBeaconConfig(
                        "gen",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.ENERGY_HYSTERESIS,
                        LogicBeaconResourceType.ENERGY,
                        "",
                        100L,
                        0,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12);
        var aHalf = LogicBeaconEvaluator.evaluateEnergyHysteresis(analogEnergy, 50_000, 100_000, false);
        check(aHalf.powered() && aHalf.signal() == 8, "analog energy at 50% emits 8");
    }

    private static void testAutocraftModes() {
        LogicBeaconConfig anyCraft =
                new LogicBeaconConfig(
                        "c",
                        RedstoneBeaconMode.TOGGLE,
                        14,
                        LogicBeaconKind.AUTOCRAFT,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        LogicBeaconConfig.CRAFT_ANY_ACTIVE,
                        12);
        check(LogicBeaconEvaluator.evaluateAutocraft(anyCraft, 0, 0).signal() == 0, "no jobs -> 0");
        check(LogicBeaconEvaluator.evaluateAutocraft(anyCraft, 2, 0).signal() == 14, "active job -> 14");

        LogicBeaconConfig stalledOnly =
                new LogicBeaconConfig(
                        "c",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.AUTOCRAFT,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        LogicBeaconConfig.CRAFT_STALLED_OR_QUEUED,
                        12);
        check(LogicBeaconEvaluator.evaluateAutocraft(stalledOnly, 2, 0).signal() == 0, "running without queue -> 0");
        check(LogicBeaconEvaluator.evaluateAutocraft(stalledOnly, 2, 1).signal() == 15, "queued/stalled step -> 15");
    }

    private static void testPlayerProximityDigitalAndAnalog() {
        LogicBeaconConfig digital =
                new LogicBeaconConfig(
                        "door",
                        RedstoneBeaconMode.TOGGLE,
                        13,
                        LogicBeaconKind.PLAYER_PROXIMITY,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        0,
                        10);
        check(LogicBeaconEvaluator.evaluatePlayerProximity(digital, 5.0).signal() == 13, "player at 5 <= 10 -> 13");
        check(LogicBeaconEvaluator.evaluatePlayerProximity(digital, 11.0).signal() == 0, "player at 11 > 10 -> 0");
        check(
                LogicBeaconEvaluator.evaluatePlayerProximity(digital, Double.POSITIVE_INFINITY).signal() == 0,
                "no player -> 0");

        LogicBeaconConfig analog =
                new LogicBeaconConfig(
                        "door",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.PLAYER_PROXIMITY,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        true,
                        false,
                        20,
                        90,
                        0,
                        10);
        check(LogicBeaconEvaluator.evaluatePlayerProximity(analog, 0.0).signal() == 15, "analog dist 0 -> 15");
        check(LogicBeaconEvaluator.evaluatePlayerProximity(analog, 5.0).signal() == 8, "analog dist 5/10 -> 8");
        check(LogicBeaconEvaluator.evaluatePlayerProximity(analog, 15.0).signal() == 0, "analog out of range -> 0");
    }

    private static void testConfigClamping() {
        LogicBeaconConfig weird =
                new LogicBeaconConfig("", null, 99, null, null, null, -5L, 99, false, false, 95, 20, 7, 999);
        check(weird.strength() == 15, "strength clamped to 15");
        check(weird.threshold() == 1L, "threshold clamped to >= 1");
        check(weird.minPercent() == 95 && weird.maxPercent() == 96, "maxPercent forced strictly > minPercent");
        check(weird.radius() == LogicBeaconConfig.MAX_RADIUS, "radius clamped to MAX_RADIUS");
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("LogicBeaconMathTest: " + msg);
        }
    }
}
