package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Sent from server to client to synchronize all available craftable patterns. */
public record SyncCraftablePayload(int containerId, List<PatternData> patterns) implements CustomPacketPayload {
    public static final Type<SyncCraftablePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_craftable"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncCraftablePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    SyncCraftablePayload::containerId,
                    PatternData.STREAM_CODEC.apply(ByteBufCodecs.list()),
                    SyncCraftablePayload::patterns,
                    SyncCraftablePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
