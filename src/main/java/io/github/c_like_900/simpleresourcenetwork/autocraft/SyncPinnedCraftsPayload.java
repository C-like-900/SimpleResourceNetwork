package io.github.c_like_900.simpleresourcenetwork.autocraft;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Server-to-client live progress updates for the player's HUD-pinned autocraft orders (up to 3 concurrent cards). */
public record SyncPinnedCraftsPayload(List<PinnedCraftEntry> entries) implements CustomPacketPayload {
    public static final int MAX_PINNED = 3;

    public record PinnedCraftEntry(
            int jobId,
            ItemStack rootOutput,
            int total,
            int remaining,
            int worstStatus,
            int activeSteps,
            boolean completed) {}

    public static final Type<SyncPinnedCraftsPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "sync_pinned_crafts"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPinnedCraftsPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        int count = Math.min(payload.entries().size(), MAX_PINNED);
                        buf.writeVarInt(count);
                        for (int i = 0; i < count; i++) {
                            PinnedCraftEntry e = payload.entries().get(i);
                            buf.writeVarInt(e.jobId());
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, e.rootOutput());
                            buf.writeVarInt(e.total());
                            buf.writeVarInt(e.remaining());
                            buf.writeVarInt(e.worstStatus());
                            buf.writeVarInt(e.activeSteps());
                            buf.writeBoolean(e.completed());
                        }
                    },
                    buf -> {
                        int count = Math.clamp(buf.readVarInt(), 0, MAX_PINNED);
                        List<PinnedCraftEntry> list = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            list.add(
                                    new PinnedCraftEntry(
                                            buf.readVarInt(),
                                            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                                            buf.readVarInt(),
                                            buf.readVarInt(),
                                            buf.readVarInt(),
                                            buf.readVarInt(),
                                            buf.readBoolean()));
                        }
                        return new SyncPinnedCraftsPayload(list);
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
