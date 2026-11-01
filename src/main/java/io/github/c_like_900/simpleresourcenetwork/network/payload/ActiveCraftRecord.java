package io.github.c_like_900.simpleresourcenetwork.network.payload;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Represents an active or queued crafting job task on the network. Associates the root requested item with its specific
 * active/queued step.
 */
public record ActiveCraftRecord(
        int jobId,
        BlockPos crafterPos,
        ItemStack rootOutput,
        int rootRemaining,
        int rootTotal,
        ItemStack currentStepOutput,
        int stepRemaining,
        int stepTotal,
        int progress,
        int speedDelay,
        boolean isSubCraft,
        int status) {
    public static final int STATUS_ACTIVE = 0;
    public static final int STATUS_WAITING_RESOURCES = 1;
    public static final int STATUS_QUEUED = 2;
    public static final int STATUS_PROCESSING_MACHINE = 3;
    public static final int STATUS_WAITING_MACHINE = 4;
    public static final int STATUS_WAITING_RETURN = 5;

    public ActiveCraftRecord(
            int jobId,
            BlockPos crafterPos,
            ItemStack rootOutput,
            int rootRemaining,
            int rootTotal,
            ItemStack currentStepOutput,
            int stepRemaining,
            int stepTotal,
            int progress,
            int speedDelay,
            boolean isSubCraft) {
        this(
                jobId,
                crafterPos,
                rootOutput,
                rootRemaining,
                rootTotal,
                currentStepOutput,
                stepRemaining,
                stepTotal,
                progress,
                speedDelay,
                isSubCraft,
                STATUS_ACTIVE);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ActiveCraftRecord> STREAM_CODEC =
            StreamCodec.of(
                    (buf, rec) -> {
                        buf.writeVarInt(rec.jobId());
                        buf.writeBlockPos(rec.crafterPos());
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, rec.rootOutput());
                        buf.writeVarInt(rec.rootRemaining());
                        buf.writeVarInt(rec.rootTotal());
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, rec.currentStepOutput());
                        buf.writeVarInt(rec.stepRemaining());
                        buf.writeVarInt(rec.stepTotal());
                        buf.writeVarInt(rec.progress());
                        buf.writeVarInt(rec.speedDelay());
                        buf.writeBoolean(rec.isSubCraft());
                        buf.writeVarInt(rec.status());
                    },
                    buf ->
                            new ActiveCraftRecord(
                                    buf.readVarInt(),
                                    buf.readBlockPos(),
                                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readVarInt()));
}
