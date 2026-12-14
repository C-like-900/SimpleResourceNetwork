package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server -> Client authoritative snapshot for an open PipeEndpointMenu. */
public record PipeEndpointSnapshotPayload(
        int containerId,
        int pipeTypeOrdinal,
        int faceOrdinal,
        int supportedChannelMask,
        boolean syncedActive,
        int speedLevel,
        int throughputLevel,
        boolean pullUnlocked,
        boolean smartUnlocked,
        int branchDrainPerTick,
        List<PipeChannelConfig> configs,
        List<FilterOption> networkFilters)
        implements CustomPacketPayload {

    public record FilterOption(String id, String name) {}

    public static final Type<PipeEndpointSnapshotPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pipe_endpoint_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeEndpointSnapshotPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PipeEndpointSnapshotPayload decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    int pipeType = buf.readByte();
                    int face = buf.readByte();
                    int supportedMask = buf.readVarInt();
                    boolean synced = buf.readBoolean();
                    int speed = buf.readByte();
                    int throughput = buf.readByte();
                    boolean pull = buf.readBoolean();
                    boolean smart = buf.readBoolean();
                    int drain = buf.readVarInt();
                    int cfgCount = Math.clamp(buf.readVarInt(), 0, PipeChannel.COUNT);
                    List<PipeChannelConfig> cfgs = new ArrayList<>(cfgCount);
                    for (int i = 0; i < cfgCount; i++) {
                        cfgs.add(PipeChannelConfig.STREAM_CODEC.decode(buf));
                    }
                    int filterCount = Math.clamp(buf.readVarInt(), 0, 64);
                    List<FilterOption> filters = new ArrayList<>(filterCount);
                    for (int i = 0; i < filterCount; i++) {
                        filters.add(new FilterOption(buf.readUtf(64), buf.readUtf(64)));
                    }
                    return new PipeEndpointSnapshotPayload(
                            containerId,
                            pipeType,
                            face,
                            supportedMask,
                            synced,
                            speed,
                            throughput,
                            pull,
                            smart,
                            drain,
                            List.copyOf(cfgs),
                            List.copyOf(filters));
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PipeEndpointSnapshotPayload value) {
                    buf.writeVarInt(value.containerId());
                    buf.writeByte(value.pipeTypeOrdinal());
                    buf.writeByte(value.faceOrdinal());
                    buf.writeVarInt(value.supportedChannelMask());
                    buf.writeBoolean(value.syncedActive());
                    buf.writeByte(value.speedLevel());
                    buf.writeByte(value.throughputLevel());
                    buf.writeBoolean(value.pullUnlocked());
                    buf.writeBoolean(value.smartUnlocked());
                    buf.writeVarInt(value.branchDrainPerTick());
                    buf.writeVarInt(value.configs().size());
                    for (PipeChannelConfig cfg : value.configs()) {
                        PipeChannelConfig.STREAM_CODEC.encode(buf, cfg);
                    }
                    buf.writeVarInt(value.networkFilters().size());
                    for (FilterOption opt : value.networkFilters()) {
                        buf.writeUtf(opt.id(), 64);
                        buf.writeUtf(opt.name(), 64);
                    }
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
