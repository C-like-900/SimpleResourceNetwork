package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Payload sent to client to synchronize the list of currently active and queued craft jobs. */
public record SyncActiveJobsPayload(int containerId, List<ActiveCraftRecord> jobs, List<CraftResourceRecord> resources)
        implements CustomPacketPayload {
    public static final Type<SyncActiveJobsPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_active_jobs"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncActiveJobsPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    SyncActiveJobsPayload::containerId,
                    ActiveCraftRecord.STREAM_CODEC.apply(ByteBufCodecs.list()),
                    SyncActiveJobsPayload::jobs,
                    CraftResourceRecord.STREAM_CODEC.apply(ByteBufCodecs.list()),
                    SyncActiveJobsPayload::resources,
                    SyncActiveJobsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
