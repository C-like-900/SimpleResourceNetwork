package io.github.c_like_900.simpleresourcenetwork.anchor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Server-to-client synchronization of chunks highlighted in the player's current dimension by a Network Anchor. */
public record AnchorOverlaySyncPayload(
        Identifier anchorDimension, BlockPos anchorPos, boolean enabled, List<Long> chunkPositions)
        implements CustomPacketPayload {
    public static final Type<AnchorOverlaySyncPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "anchor_overlay_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AnchorOverlaySyncPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeIdentifier(payload.anchorDimension());
                        buffer.writeBlockPos(payload.anchorPos());
                        buffer.writeBoolean(payload.enabled());
                        List<Long> chunks = payload.chunkPositions();
                        int count = Math.min(chunks.size(), AnchorConfig.MAX_CHUNKS_LIMIT);
                        buffer.writeVarInt(count);
                        for (int i = 0; i < count; i++) {
                            buffer.writeLong(chunks.get(i));
                        }
                    },
                    buffer -> {
                        Identifier dimension = buffer.readIdentifier();
                        BlockPos pos = buffer.readBlockPos();
                        boolean enabled = buffer.readBoolean();
                        int count = Math.clamp(buffer.readVarInt(), 0, AnchorConfig.MAX_CHUNKS_LIMIT);
                        List<Long> chunks = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            chunks.add(buffer.readLong());
                        }
                        return new AnchorOverlaySyncPayload(dimension, pos, enabled, List.copyOf(chunks));
                    });

    public AnchorOverlaySyncPayload {
        chunkPositions = List.copyOf(chunkPositions);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
