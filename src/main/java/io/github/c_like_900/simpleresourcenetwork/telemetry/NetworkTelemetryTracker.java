package io.github.c_like_900.simpleresourcenetwork.telemetry;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, bounded multi-window ring-buffer telemetry engine attached to a {@link ResourceNetwork}. Samples once
 * per second (every 20 server ticks) across 3 windows (1m / 10m / 1h), automatically discovers changing items, fluids,
 * and gases, and computes live rates (+X/min / -X/min) and sparklines for both the Controller Telemetry dashboard and
 * wall-mounted Monitors.
 */
public final class NetworkTelemetryTracker {
    public static final int WINDOW_1M = 0;
    public static final int WINDOW_10M = 1;
    public static final int WINDOW_1H = 2;
    public static final int WINDOW_COUNT = 3;

    public static final int CAPACITY = 60;
    private static final int MAX_DYNAMIC_SERIES = 128;
    private static final int MAX_SNAPSHOT_SERIES = 64;

    public static final String KEY_ENERGY_TOTAL = "sys:energy_total";
    public static final String KEY_ENERGY_DRAIN = "sys:energy_drain";
    public static final String KEY_XP = "sys:xp";
    public static final String KEY_SOURCE = "sys:source";
    public static final String KEY_SOULS = "sys:souls";

    public static final String PREFIX_ITEM = "item:";
    public static final String PREFIX_FLUID = "fluid:";
    public static final String PREFIX_GAS = "gas:";

    public static final byte KIND_SYSTEM = 0;
    public static final byte KIND_ITEM = 1;
    public static final byte KIND_FLUID = 2;
    public static final byte KIND_GAS = 3;

    /** Multi-resolution ring buffer: 60 pts @ 1s (1m), 60 pts @ 10s (10m), 60 pts @ 60s (1h). */
    public static final class TimeSeries {
        final String key;
        final byte kind;
        final String iconId;
        String label;

        private final long[] ring1m = new long[CAPACITY];
        private final long[] ring10m = new long[CAPACITY];
        private final long[] ring1h = new long[CAPACITY];
        private int count1m;
        private int head1m;
        private int count10m;
        private int head10m;
        private int count1h;
        private int head1h;

        private long acc10m;
        private int acc10mN;
        private long acc1h;
        private int acc1hN;

        private long currentValue;
        private long lastChangedSampleTick;
        private boolean everChanged;

        TimeSeries(String key, byte kind, String iconId, String label) {
            this.key = key;
            this.kind = kind;
            this.iconId = iconId;
            this.label = label;
        }

        void push(long value, long sampleTick) {
            if (count1m > 0 && value != currentValue) {
                everChanged = true;
                lastChangedSampleTick = sampleTick;
            } else if (count1m == 0) {
                lastChangedSampleTick = sampleTick;
            }
            currentValue = value;
            ring1m[head1m] = value;
            head1m = (head1m + 1) % CAPACITY;
            if (count1m < CAPACITY) {
                count1m++;
            }

            acc10m += value;
            acc10mN++;
            if (acc10mN >= 10) {
                ring10m[head10m] = acc10m / acc10mN;
                head10m = (head10m + 1) % CAPACITY;
                if (count10m < CAPACITY) {
                    count10m++;
                }
                acc10m = 0L;
                acc10mN = 0;
            }

            acc1h += value;
            acc1hN++;
            if (acc1hN >= 60) {
                ring1h[head1h] = acc1h / acc1hN;
                head1h = (head1h + 1) % CAPACITY;
                if (count1h < CAPACITY) {
                    count1h++;
                }
                acc1h = 0L;
                acc1hN = 0;
            }
        }

        public long[] extractWindow(int windowId) {
            if (windowId == WINDOW_10M && count10m >= 2) {
                return extractRing(ring10m, head10m, count10m);
            }
            if (windowId == WINDOW_1H && count1h >= 2) {
                return extractRing(ring1h, head1h, count1h);
            }
            return extractRing(ring1m, head1m, count1m);
        }

        public double secondsPerPoint(int windowId) {
            if (windowId == WINDOW_10M && count10m >= 2) {
                return 10.0;
            }
            if (windowId == WINDOW_1H && count1h >= 2) {
                return 60.0;
            }
            return 1.0;
        }

        private static long[] extractRing(long[] ring, int head, int count) {
            long[] out = new long[count];
            int start = (head - count + CAPACITY) % CAPACITY;
            for (int i = 0; i < count; i++) {
                out[i] = ring[(start + i) % CAPACITY];
            }
            return out;
        }

        public double ratePerMinute(int windowId) {
            long[] pts = extractWindow(windowId);
            if (pts.length < 2) {
                return 0.0;
            }
            double elapsedSec = (pts.length - 1) * secondsPerPoint(windowId);
            if (elapsedSec <= 0.0) {
                return 0.0;
            }
            long delta = pts[pts.length - 1] - pts[0];
            return (delta / elapsedSec) * 60.0;
        }

        public long deltaInWindow(int windowId) {
            long[] pts = extractWindow(windowId);
            if (pts.length < 2) {
                return 0L;
            }
            return pts[pts.length - 1] - pts[0];
        }

        public long current() {
            return currentValue;
        }

        public boolean everChanged() {
            return everChanged;
        }
    }

    public record SparklineData(List<Integer> normalized, double ratePerMinute) {
        public static final SparklineData EMPTY = new SparklineData(List.of(), 0.0);
    }

    private final Map<String, TimeSeries> systemSeries = new LinkedHashMap<>();
    private final Map<String, TimeSeries> dynamicSeries = new LinkedHashMap<>();
    private final Map<String, Long> lastKnownResources = new HashMap<>();
    private final Map<String, String> knownLabels = new HashMap<>();
    private final Map<String, Byte> knownKinds = new HashMap<>();
    private final Map<String, String> knownIcons = new HashMap<>();

    private long sampleTicks;
    private long lastEnergyStored;
    private long lastEnergyCapacity;
    private int lastDrainFePerTick;

    public NetworkTelemetryTracker() {
        registerSystem(KEY_ENERGY_TOTAL, "simple_resource_network:energy_cell", "Энергия сети (FE)");
        registerSystem(KEY_ENERGY_DRAIN, "simple_resource_network:controller", "Расход сети (FE/т)");
        registerSystem(KEY_XP, "simple_resource_network:xp_obelisk", "Опыт (XP)");
        registerSystem(KEY_SOURCE, "simple_resource_network:source_vessel", "Исток (Source)");
        registerSystem(KEY_SOULS, "simple_resource_network:soul_phylactery", "Души (Souls)");
    }

    private void registerSystem(String key, String iconId, String label) {
        systemSeries.put(key, new TimeSeries(key, KIND_SYSTEM, iconId, label));
    }

    /** Called from ControllerBlockEntity.serverTick() once every 20 ticks (1 Hz). */
    public void sampleNetwork(ResourceNetwork network, ControllerBlockEntity controller) {
        if (network == null || controller == null || controller.isRemoved()) {
            return;
        }
        long ctrlFe = controller.getEnergyStorage().getEnergyStored();
        long ctrlCap = controller.getEnergyStorage().getMaxEnergyStored();
        long totalEnergy = ctrlFe;
        long totalCapacity = ctrlCap;
        long xp = 0L;
        long source = 0L;
        long souls = 0L;
        Map<String, Long> items = new HashMap<>();
        Map<String, Long> fluids = new HashMap<>();
        Map<String, Long> chemicals = new HashMap<>();

        if (network.isActive()) {
            var ePool = network.getPoolSummary(NetworkPoolType.ENERGY);
            totalEnergy = addSat(ctrlFe, ePool.stored());
            totalCapacity = addSat(ctrlCap, ePool.capacity());
            xp = network.getPoolSummary(NetworkPoolType.EXPERIENCE).stored();
            source = network.getPoolSummary(NetworkPoolType.SOURCE).stored();
            souls = network.getPoolSummary(NetworkPoolType.SOULS).stored();

            for (ItemStack stack : network.getAllStoredItems()) {
                if (stack.isEmpty()) {
                    continue;
                }
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                String key = PREFIX_ITEM + id;
                items.merge(key, (long) stack.getCount(), NetworkTelemetryTracker::addSat);
                knownLabels.putIfAbsent(key, stack.getHoverName().getString());
                knownIcons.putIfAbsent(key, id);
                knownKinds.putIfAbsent(key, KIND_ITEM);
            }
            for (ResourceNetwork.FluidEntry fe : network.getAllStoredFluids()) {
                if (fe.resource().isEmpty() || fe.amount() <= 0L) {
                    continue;
                }
                String id = BuiltInRegistries.FLUID.getKey(fe.resource().getFluid()).toString();
                String key = PREFIX_FLUID + id;
                fluids.merge(key, fe.amount(), NetworkTelemetryTracker::addSat);
                knownLabels.putIfAbsent(key, fe.resource().getHoverName().getString());
                knownIcons.putIfAbsent(key, "fluid:" + id);
                knownKinds.putIfAbsent(key, KIND_FLUID);
            }
            for (ResourceNetwork.ChemicalEntry ce : network.getAllStoredChemicals()) {
                if (ce.resource().isEmpty() || ce.amount() <= 0L) {
                    continue;
                }
                String id = ce.resource().id().toString();
                String key = PREFIX_GAS + id;
                chemicals.merge(key, ce.amount(), NetworkTelemetryTracker::addSat);
                knownLabels.putIfAbsent(key, ce.resource().getHoverName().getString());
                knownIcons.putIfAbsent(key, "chemical:" + id);
                knownKinds.putIfAbsent(key, KIND_GAS);
            }
        }

        recordRawSample(
                totalEnergy, totalCapacity, controller.getLastDrain(), xp, source, souls, items, fluids, chemicals);
    }

    /** Pure, server-independent ingestion step for deterministic unit testing and live sampling. */
    public void recordRawSample(
            long totalEnergy,
            long totalCapacity,
            int drainFePerTick,
            long xp,
            long source,
            long souls,
            Map<String, Long> items,
            Map<String, Long> fluids,
            Map<String, Long> chemicals) {
        sampleTicks++;
        lastEnergyStored = Math.max(0L, totalEnergy);
        lastEnergyCapacity = Math.max(0L, totalCapacity);
        lastDrainFePerTick = Math.max(0, drainFePerTick);

        systemSeries.get(KEY_ENERGY_TOTAL).push(lastEnergyStored, sampleTicks);
        systemSeries.get(KEY_ENERGY_DRAIN).push(lastDrainFePerTick, sampleTicks);
        systemSeries.get(KEY_XP).push(Math.max(0L, xp), sampleTicks);
        systemSeries.get(KEY_SOURCE).push(Math.max(0L, source), sampleTicks);
        systemSeries.get(KEY_SOULS).push(Math.max(0L, souls), sampleTicks);

        Map<String, Long> combined = new HashMap<>(items.size() + fluids.size() + chemicals.size());
        combined.putAll(items);
        combined.putAll(fluids);
        combined.putAll(chemicals);

        // 1. Update every already-tracked dynamic series (including ones that dropped to 0!)
        for (TimeSeries ts : dynamicSeries.values()) {
            long val = combined.getOrDefault(ts.key, 0L);
            ts.push(val, sampleTicks);
        }

        // 2. Discover newly changing resources (delta != 0 vs previous 1s scan)
        if (sampleTicks > 1) {
            for (var entry : combined.entrySet()) {
                String key = entry.getKey();
                long cur = entry.getValue();
                long prev = lastKnownResources.getOrDefault(key, 0L);
                if (cur != prev && !dynamicSeries.containsKey(key)) {
                    TimeSeries created = createDynamicSeries(key);
                    created.push(prev, sampleTicks - 1);
                    created.push(cur, sampleTicks);
                    insertDynamicSeries(created);
                }
            }
            for (var entry : lastKnownResources.entrySet()) {
                String key = entry.getKey();
                if (!combined.containsKey(key) && entry.getValue() > 0L && !dynamicSeries.containsKey(key)) {
                    TimeSeries created = createDynamicSeries(key);
                    created.push(entry.getValue(), sampleTicks - 1);
                    created.push(0L, sampleTicks);
                    insertDynamicSeries(created);
                }
            }
        }

        lastKnownResources.clear();
        lastKnownResources.putAll(combined);
    }

    /** Ensures a Monitor-watched resource starts collecting history even before its first change. */
    public void ensureTracked(String seriesKey, byte kind, String iconId, String label, long currentValue) {
        if (systemSeries.containsKey(seriesKey) || dynamicSeries.containsKey(seriesKey)) {
            return;
        }
        knownKinds.putIfAbsent(seriesKey, kind);
        knownIcons.putIfAbsent(seriesKey, iconId);
        knownLabels.putIfAbsent(seriesKey, label);
        TimeSeries created = new TimeSeries(seriesKey, kind, iconId, label);
        created.push(Math.max(0L, currentValue), Math.max(1L, sampleTicks));
        insertDynamicSeries(created);
    }

    private TimeSeries createDynamicSeries(String key) {
        byte kind = knownKinds.getOrDefault(key, inferKind(key));
        String icon = knownIcons.getOrDefault(key, inferIcon(key));
        String label = knownLabels.getOrDefault(key, inferLabel(key));
        return new TimeSeries(key, kind, icon, label);
    }

    private void insertDynamicSeries(TimeSeries ts) {
        if (dynamicSeries.size() >= MAX_DYNAMIC_SERIES) {
            String evictKey = null;
            long oldestTick = Long.MAX_VALUE;
            for (TimeSeries existing : dynamicSeries.values()) {
                if (existing.lastChangedSampleTick < oldestTick) {
                    oldestTick = existing.lastChangedSampleTick;
                    evictKey = existing.key;
                }
            }
            if (evictKey != null) {
                dynamicSeries.remove(evictKey);
            }
        }
        dynamicSeries.put(ts.key, ts);
    }

    public @Nullable TimeSeries findSeries(@Nullable String key) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        TimeSeries sys = systemSeries.get(key);
        return sys != null ? sys : dynamicSeries.get(key);
    }

    /** Returns normalized 0..100 sparkline samples (up to maxPoints) + live rate/min for Monitor graph rows. */
    public SparklineData sampleSparkline(String seriesKey, int maxPoints) {
        TimeSeries ts = findSeries(seriesKey);
        if (ts == null) {
            return SparklineData.EMPTY;
        }
        long[] pts = ts.extractWindow(WINDOW_1M);
        if (pts.length == 0) {
            return SparklineData.EMPTY;
        }
        int clamped = Math.clamp(maxPoints, 4, CAPACITY);
        int start = Math.max(0, pts.length - clamped);
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (int i = start; i < pts.length; i++) {
            min = Math.min(min, pts[i]);
            max = Math.max(max, pts[i]);
        }
        List<Integer> norm = new ArrayList<>(pts.length - start);
        long span = max - min;
        for (int i = start; i < pts.length; i++) {
            int v = span <= 0L ? (pts[i] > 0L ? 55 : 5) : (int) Math.round(((pts[i] - min) / (double) span) * 100.0);
            norm.add(Math.clamp(v, 0, 100));
        }
        return new SparklineData(norm, ts.ratePerMinute(WINDOW_1M));
    }

    /** Builds a compact network payload snapshot for the Controller Telemetry Dashboard. */
    public NetworkTelemetrySnapshot buildSnapshot(
            int containerId, int rawWindowId, @Nullable String requestedKey, boolean networkActive) {
        int windowId = Math.clamp(rawWindowId, WINDOW_1M, WINDOW_1H);

        List<NetworkTelemetrySnapshot.SeriesSummary> summaries = new ArrayList<>();
        // 1. Always include core system series first
        for (TimeSeries ts : systemSeries.values()) {
            summaries.add(toSummary(ts, windowId));
        }

        // 2. Include dynamic resources sorted by |ratePerMin| desc (most active changing resources at top!)
        List<TimeSeries> dynamics = new ArrayList<>(dynamicSeries.values());
        dynamics.sort(
                Comparator.comparingDouble((TimeSeries ts) -> Math.abs(ts.ratePerMinute(windowId)))
                        .reversed()
                        .thenComparingLong(ts -> -ts.lastChangedSampleTick)
                        .thenComparing(ts -> ts.label, String.CASE_INSENSITIVE_ORDER));

        for (TimeSeries ts : dynamics) {
            if (summaries.size() >= MAX_SNAPSHOT_SERIES) {
                break;
            }
            summaries.add(toSummary(ts, windowId));
        }

        // 3. Resolve selected series (fallback to KEY_ENERGY_TOTAL)
        TimeSeries selected = findSeries(requestedKey);
        if (selected == null) {
            selected = systemSeries.get(KEY_ENERGY_TOTAL);
        }
        long[] pts = selected.extractWindow(windowId);
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (long p : pts) {
            min = Math.min(min, p);
            max = Math.max(max, p);
        }
        if (pts.length == 0) {
            min = 0L;
            max = 0L;
        }
        double rate = selected.ratePerMinute(windowId);
        long delta = selected.deltaInWindow(windowId);
        long etaSeconds = -1L;
        if (rate < -0.05 && selected.current() > 0L) {
            double sec = (selected.current() / (-rate)) * 60.0;
            etaSeconds = (long) Math.min(86_400.0 * 7.0, Math.round(sec));
        }

        return new NetworkTelemetrySnapshot(
                containerId,
                windowId,
                networkActive,
                lastEnergyStored,
                lastEnergyCapacity,
                lastDrainFePerTick,
                dynamicSeries.size(),
                summaries,
                selected.key,
                selected.kind,
                selected.iconId,
                selected.label,
                pts,
                min,
                max,
                selected.current(),
                rate,
                delta,
                etaSeconds);
    }

    private static NetworkTelemetrySnapshot.SeriesSummary toSummary(TimeSeries ts, int windowId) {
        return new NetworkTelemetrySnapshot.SeriesSummary(
                ts.key,
                ts.kind,
                ts.iconId,
                ts.label,
                ts.current(),
                ts.ratePerMinute(windowId),
                ts.deltaInWindow(windowId));
    }

    private static byte inferKind(String key) {
        if (key.startsWith(PREFIX_FLUID)) {
            return KIND_FLUID;
        }
        if (key.startsWith(PREFIX_GAS)) {
            return KIND_GAS;
        }
        if (key.startsWith(PREFIX_ITEM)) {
            return KIND_ITEM;
        }
        return KIND_SYSTEM;
    }

    private static String inferIcon(String key) {
        if (key.startsWith(PREFIX_ITEM)) {
            return key.substring(PREFIX_ITEM.length());
        }
        if (key.startsWith(PREFIX_FLUID)) {
            return key;
        }
        if (key.startsWith(PREFIX_GAS)) {
            return "chemical:" + key.substring(PREFIX_GAS.length());
        }
        return "simple_resource_network:controller";
    }

    private static String inferLabel(String key) {
        int colon = key.indexOf(':');
        return colon >= 0 ? key.substring(colon + 1) : key;
    }

    private static long addSat(long a, long b) {
        if (a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }
}
