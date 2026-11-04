package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent from client to server to request automated crafting of a specific pattern. */
public record RequestCraftPayload(int containerId, PatternData pattern, int count) implements CustomPacketPayload {
    public static final Type<RequestCraftPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "request_craft"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestCraftPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    RequestCraftPayload::containerId,
                    PatternData.STREAM_CODEC,
                    RequestCraftPayload::pattern,
                    ByteBufCodecs.VAR_INT,
                    RequestCraftPayload::count,
                    RequestCraftPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
