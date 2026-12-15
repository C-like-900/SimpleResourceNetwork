package io.github.c_like_900.simpleresourcenetwork.stock;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Live client view row for one craftable/tracked item on the Terminal Stock Keeper page. */
public record StockKeepEntryView(
        ItemStack item, int stored, int inFlight, int minAmount, int maxAmount, boolean enabled, boolean hasPattern) {

    public static final StreamCodec<RegistryFriendlyByteBuf, StockKeepEntryView> STREAM_CODEC =
            StreamCodec.of(
                    (buf, view) -> {
                        ItemStack.STREAM_CODEC.encode(buf, view.item());
                        buf.writeVarInt(view.stored());
                        buf.writeVarInt(view.inFlight());
                        buf.writeVarInt(view.minAmount());
                        buf.writeVarInt(view.maxAmount());
                        buf.writeBoolean(view.enabled());
                        buf.writeBoolean(view.hasPattern());
                    },
                    buf ->
                            new StockKeepEntryView(
                                    ItemStack.STREAM_CODEC.decode(buf),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readBoolean()));

    public StockKeepEntryView {
        item = item == null ? ItemStack.EMPTY : item.copyWithCount(1);
        stored = Math.max(0, stored);
        inFlight = Math.max(0, inFlight);
        minAmount = Math.clamp(minAmount, 0, StockKeepRule.MAX_AMOUNT);
        maxAmount = Math.clamp(maxAmount, 0, StockKeepRule.MAX_AMOUNT);
    }

    public boolean isConfigured() {
        return maxAmount > 0;
    }

    public boolean needsRestock() {
        return enabled && hasPattern && maxAmount > 0 && (long) stored + inFlight < minAmount;
    }
}
