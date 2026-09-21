package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent from client to server when clicking "Clear Crafting Grid" button.
 */
public record ClearCraftingGridPayload() implements CustomPacketPayload {
    public static final Type<ClearCraftingGridPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "clear_crafting_grid"));

    public static final StreamCodec<ByteBuf, ClearCraftingGridPayload> STREAM_CODEC =
            StreamCodec.unit(new ClearCraftingGridPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
