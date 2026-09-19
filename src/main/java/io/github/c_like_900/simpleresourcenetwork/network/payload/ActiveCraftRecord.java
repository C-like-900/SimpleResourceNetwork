package io.github.c_like_900.simpleresourcenetwork.network.payload;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Represents an active or queued crafting job on the network.
 */
public record ActiveCraftRecord(
        BlockPos crafterPos,
        ItemStack output,
        int remainingCount,
        int totalCount,
        int progress,
        int speedDelay
) {
    public static final StreamCodec<RegistryFriendlyByteBuf, ActiveCraftRecord> STREAM_CODEC = StreamCodec.of(
            (buf, rec) -> {
                buf.writeBlockPos(rec.crafterPos());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, rec.output());
                buf.writeVarInt(rec.remainingCount());
                buf.writeVarInt(rec.totalCount());
                buf.writeVarInt(rec.progress());
                buf.writeVarInt(rec.speedDelay());
            },
            buf -> new ActiveCraftRecord(
                    buf.readBlockPos(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt()
            )
    );
}
