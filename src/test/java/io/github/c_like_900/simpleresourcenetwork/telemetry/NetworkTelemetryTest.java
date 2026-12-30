package io.github.c_like_900.simpleresourcenetwork.telemetry;

import java.util.HashMap;
import java.util.Map;

/** Pure unit regression suite for NetworkTelemetryTracker multi-window ring buffers, rates, ETA, and sparklines. */
public final class NetworkTelemetryTest {
    private static int checks;

    private NetworkTelemetryTest() {}

    public static void main(String[] args) {
        testDynamicResourceDiscoveryAndRates();
        testMultiWindowRollupsAndDepletionEta();
        testSparklineNormalizationAndBounds();
        System.out.println("NetworkTelemetryTest: " + checks + " checks passed");
    }

    private static void testDynamicResourceDiscoveryAndRates() {
        var tracker = new NetworkTelemetryTracker();
        // 11 ticks (10 seconds elapsed): iron grows +10/sec (+600/min), coal drops -5/sec (-300/min), stone stays flat
        for (int s = 0; s <= 10; s++) {
            Map<String, Long> items = new HashMap<>();
            items.put("item:minecraft:iron_ingot", 100L + s * 10L);
            items.put("item:minecraft:coal", 500L - s * 5L);
            items.put("item:minecraft:stone", 200L);
            tracker.recordRawSample(10_000L + s * 100L, 50_000L, 25, 100L, 0L, 0L, items, Map.of(), Map.of());
        }

        var iron = tracker.findSeries("item:minecraft:iron_ingot");
        var coal = tracker.findSeries("item:minecraft:coal");
        var stone = tracker.findSeries("item:minecraft:stone");
        check(iron != null, "changing iron ingot automatically discovered");
        check(coal != null, "draining coal automatically discovered");
        check(stone == null, "static unchanged stone does not pollute dynamic telemetry");

        double ironRate = iron.ratePerMinute(NetworkTelemetryTracker.WINDOW_1M);
        double coalRate = coal.ratePerMinute(NetworkTelemetryTracker.WINDOW_1M);
        check(Math.abs(ironRate - 600.0) < 1.0, "iron rate is +600/min (got " + ironRate + ")");
        check(Math.abs(coalRate - (-300.0)) < 1.0, "coal rate is -300/min (got " + coalRate + ")");

        var snap = tracker.buildSnapshot(1, NetworkTelemetryTracker.WINDOW_1M, "item:minecraft:coal", true);
        check(snap.selectedCurrent() == 450L, "selected current coal is 450");
        check(snap.selectedDeltaWindow() == -50L, "selected delta coal is -50");
        check(
                snap.selectedEtaSeconds() >= 88L && snap.selectedEtaSeconds() <= 92L,
                "450 coal draining at 5/sec has ETA ~90s (got " + snap.selectedEtaSeconds() + ")");
    }

    private static void testMultiWindowRollupsAndDepletionEta() {
        var tracker = new NetworkTelemetryTracker();
        // Feed 130 seconds of data so both 10m (10s buckets) and 1h (60s buckets) populate >= 2 points
        for (int s = 0; s < 130; s++) {
            tracker.recordRawSample(1_000L + s * 50L, 100_000L, 12, 0L, 0L, 0L, Map.of(), Map.of(), Map.of());
        }
        var energy = tracker.findSeries(NetworkTelemetryTracker.KEY_ENERGY_TOTAL);
        check(energy != null, "system energy series always exists");
        check(
                energy.extractWindow(NetworkTelemetryTracker.WINDOW_1M).length == NetworkTelemetryTracker.CAPACITY,
                "1m window caps strictly at 60 points");
        check(
                energy.extractWindow(NetworkTelemetryTracker.WINDOW_10M).length == 13,
                "10m window aggregates 13 ten-second buckets (got "
                        + energy.extractWindow(NetworkTelemetryTracker.WINDOW_10M).length
                        + ")");
        check(
                energy.extractWindow(NetworkTelemetryTracker.WINDOW_1H).length == 2,
                "1h window aggregates 2 sixty-second buckets");
    }

    private static void testSparklineNormalizationAndBounds() {
        var tracker = new NetworkTelemetryTracker();
        for (int s = 0; s < 30; s++) {
            tracker.recordRawSample(s * 100L, 50_000L, 10, 0L, 0L, 0L, Map.of(), Map.of(), Map.of());
        }
        var spark = tracker.sampleSparkline(NetworkTelemetryTracker.KEY_ENERGY_TOTAL, 24);
        check(spark.normalized().size() == 24, "sparkline capped to 24 samples");
        check(spark.normalized().getFirst() == 0, "minimum sparkline point normalizes to 0");
        check(spark.normalized().getLast() == 100, "maximum sparkline point normalizes to 100");
        check(spark.ratePerMinute() > 5_000.0, "sparkline carries positive per-minute rate");
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("NetworkTelemetryTest: " + msg);
        }
    }
}
