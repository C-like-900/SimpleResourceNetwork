package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Sent from client to server when player clicks in the Grid Terminal. isExtract = true -> player clicked an item to
 * extract isExtract = false -> player clicked the empty storage area to insert carried item
 */
public record GridActionPayload(int containerId, ItemStack stack, int amount, boolean isExtract)
        implements CustomPacketPayload {
    public static final Type<GridActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "grid_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GridActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    GridActionPayload::containerId,
                    ItemStack.OPTIONAL_STREAM_CODEC,
                    GridActionPayload::stack,
                    ByteBufCodecs.VAR_INT,
                    GridActionPayload::amount,
                    ByteBufCodecs.BOOL,
                    GridActionPayload::isExtract,
                    GridActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
