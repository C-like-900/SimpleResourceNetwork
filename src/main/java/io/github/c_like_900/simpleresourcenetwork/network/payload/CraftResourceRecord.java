package io.github.c_like_900.simpleresourcenetwork.network.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** Represents a resource taken / consumed from the network storage for a specific crafting job. */
public record CraftResourceRecord(int jobId, ItemStack item, int count) {
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftResourceRecord> STREAM_CODEC =
            StreamCodec.of(
                    (buf, rec) -> {
                        buf.writeVarInt(rec.jobId());
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, rec.item());
                        buf.writeVarInt(rec.count());
                    },
                    buf ->
                            new CraftResourceRecord(
                                    buf.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt()));
}
