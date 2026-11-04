package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Sent from server to client to synchronize the list of all items stored in the network. */
public record SyncGridItemsPayload(int containerId, List<ItemStack> items) implements CustomPacketPayload {
    public static final Type<SyncGridItemsPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_grid_items"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncGridItemsPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    SyncGridItemsPayload::containerId,
                    ItemStack.OPTIONAL_LIST_STREAM_CODEC,
                    SyncGridItemsPayload::items,
                    SyncGridItemsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
