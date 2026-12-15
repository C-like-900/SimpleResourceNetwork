package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** C2S command creating, updating, toggling, or deleting a StockKeepRule on the network Controller. */
public record UpdateStockKeepRulePayload(
        int containerId, ItemStack item, int minAmount, int maxAmount, boolean enabled, boolean remove)
        implements CustomPacketPayload {

    public static final Type<UpdateStockKeepRulePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "update_stock_keep_rule"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateStockKeepRulePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        ItemStack.STREAM_CODEC.encode(buf, payload.item().copyWithCount(1));
                        buf.writeVarInt(payload.minAmount());
                        buf.writeVarInt(payload.maxAmount());
                        buf.writeBoolean(payload.enabled());
                        buf.writeBoolean(payload.remove());
                    },
                    buf ->
                            new UpdateStockKeepRulePayload(
                                    buf.readVarInt(),
                                    ItemStack.STREAM_CODEC.decode(buf),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
