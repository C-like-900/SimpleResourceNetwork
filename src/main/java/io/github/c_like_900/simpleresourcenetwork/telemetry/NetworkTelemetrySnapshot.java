package io.github.c_like_900.simpleresourcenetwork.telemetry;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server-to-client snapshot of live network telemetry series and the selected high-resolution time-series chart. */
public record NetworkTelemetrySnapshot(
        int containerId,
        int windowId,
        boolean networkActive,
        long totalEnergyStored,
        long totalEnergyCapacity,
        int currentDrainFePerTick,
        int trackedDynamicCount,
        List<SeriesSummary> series,
        String selectedKey,
        byte selectedKind,
        String selectedIconId,
        String selectedLabel,
        long[] selectedPoints,
        long selectedMin,
        long selectedMax,
        long selectedCurrent,
        double selectedRatePerMin,
        long selectedDeltaWindow,
        long selectedEtaSeconds)
        implements CustomPacketPayload {

    public static final int MAX_SERIES = 64;
    public static final int MAX_POINTS = 64;
    public static final int MAX_STR = 128;

    public record SeriesSummary(
            String key, byte kind, String iconId, String label, long current, double ratePerMin, long deltaWindow) {}

    public static final Type<NetworkTelemetrySnapshot> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "network_telemetry_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NetworkTelemetrySnapshot> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public NetworkTelemetrySnapshot decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    int windowId = buf.readVarInt();
                    boolean active = buf.readBoolean();
                    long totalE = buf.readVarLong();
                    long capE = buf.readVarLong();
                    int drain = buf.readVarInt();
                    int dynCount = buf.readVarInt();
                    int sCount = Math.clamp(buf.readVarInt(), 0, MAX_SERIES);
                    List<SeriesSummary> list = new ArrayList<>(sCount);
                    for (int i = 0; i < sCount; i++) {
                        list.add(
                                new SeriesSummary(
                                        buf.readUtf(MAX_STR),
                                        buf.readByte(),
                                        buf.readUtf(MAX_STR),
                                        buf.readUtf(MAX_STR),
                                        buf.readVarLong(),
                                        buf.readDouble(),
                                        buf.readVarLong()));
                    }
                    String selKey = buf.readUtf(MAX_STR);
                    byte selKind = buf.readByte();
                    String selIcon = buf.readUtf(MAX_STR);
                    String selLabel = buf.readUtf(MAX_STR);
                    int pCount = Math.clamp(buf.readVarInt(), 0, MAX_POINTS);
                    long[] pts = new long[pCount];
                    for (int i = 0; i < pCount; i++) {
                        pts[i] = buf.readVarLong();
                    }
                    long min = buf.readVarLong();
                    long max = buf.readVarLong();
                    long cur = buf.readVarLong();
                    double rate = buf.readDouble();
                    long delta = buf.readVarLong();
                    long eta = buf.readVarLong();
                    return new NetworkTelemetrySnapshot(
                            containerId,
                            windowId,
                            active,
                            totalE,
                            capE,
                            drain,
                            dynCount,
                            list,
                            selKey,
                            selKind,
                            selIcon,
                            selLabel,
                            pts,
                            min,
                            max,
                            cur,
                            rate,
                            delta,
                            eta);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, NetworkTelemetrySnapshot p) {
                    buf.writeVarInt(p.containerId());
                    buf.writeVarInt(p.windowId());
                    buf.writeBoolean(p.networkActive());
                    buf.writeVarLong(p.totalEnergyStored());
                    buf.writeVarLong(p.totalEnergyCapacity());
                    buf.writeVarInt(p.currentDrainFePerTick());
                    buf.writeVarInt(p.trackedDynamicCount());
                    int sCount = Math.min(p.series().size(), MAX_SERIES);
                    buf.writeVarInt(sCount);
                    for (int i = 0; i < sCount; i++) {
                        SeriesSummary s = p.series().get(i);
                        buf.writeUtf(s.key(), MAX_STR);
                        buf.writeByte(s.kind());
                        buf.writeUtf(s.iconId(), MAX_STR);
                        buf.writeUtf(s.label(), MAX_STR);
                        buf.writeVarLong(s.current());
                        buf.writeDouble(s.ratePerMin());
                        buf.writeVarLong(s.deltaWindow());
                    }
                    buf.writeUtf(p.selectedKey(), MAX_STR);
                    buf.writeByte(p.selectedKind());
                    buf.writeUtf(p.selectedIconId(), MAX_STR);
                    buf.writeUtf(p.selectedLabel(), MAX_STR);
                    int pCount = Math.min(p.selectedPoints().length, MAX_POINTS);
                    buf.writeVarInt(pCount);
                    for (int i = 0; i < pCount; i++) {
                        buf.writeVarLong(p.selectedPoints()[i]);
                    }
                    buf.writeVarLong(p.selectedMin());
                    buf.writeVarLong(p.selectedMax());
                    buf.writeVarLong(p.selectedCurrent());
                    buf.writeDouble(p.selectedRatePerMin());
                    buf.writeVarLong(p.selectedDeltaWindow());
                    buf.writeVarLong(p.selectedEtaSeconds());
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
