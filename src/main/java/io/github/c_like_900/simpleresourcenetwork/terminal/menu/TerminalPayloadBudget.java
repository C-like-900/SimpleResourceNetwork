package io.github.c_like_900.simpleresourcenetwork.terminal.menu;

import io.netty.buffer.Unpooled;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.function.Consumer;

/** Bound the actual registry-aware wire encoding, including every exact sample component. */
public final class TerminalPayloadBudget {
    public static final int MAX_SAMPLE_BYTES = 1_024;
    public static final int MAX_OPENING_BYTES = 24 * 1_024;

    private TerminalPayloadBudget() {}

    public static boolean sampleFits(ServerPlayer player, ItemResource sample) {
        return sample.isEmpty()
                || fits(player, MAX_SAMPLE_BYTES, buffer -> ItemStack.STREAM_CODEC.encode(buffer, sample.toStack()));
    }

    public static boolean openingFits(
            ServerPlayer player, InteractionHand hand, boolean quantumPage, TerminalSnapshotPayload snapshot) {
        return fits(
                player,
                MAX_OPENING_BYTES,
                buffer -> {
                    buffer.writeBoolean(hand == InteractionHand.OFF_HAND);
                    buffer.writeBoolean(quantumPage);
                    TerminalSnapshotPayload.write(buffer, snapshot);
                });
    }

    private static boolean fits(ServerPlayer player, int maximumBytes, Consumer<RegistryFriendlyByteBuf> writer) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(128, maximumBytes + 1), player.registryAccess());
        try {
            writer.accept(buffer);
            return buffer.readableBytes() <= maximumBytes;
        } catch (RuntimeException oversizedOrInvalid) {
            return false;
        } finally {
            buffer.release();
        }
    }
}
