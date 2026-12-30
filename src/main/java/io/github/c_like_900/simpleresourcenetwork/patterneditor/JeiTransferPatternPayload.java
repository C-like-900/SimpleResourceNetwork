package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Client -> Server JEI recipe transfer payload for the Pattern Terminal: populates crafting (3x3) or processing (items
 * + fluids) ghost input and output slots cleanly in one atomic server operation.
 */
public record JeiTransferPatternPayload(
        int containerId,
        boolean processing,
        List<ItemStack> inputItems,
        List<ItemStack> outputItems,
        List<PatternResourceEntry> inputResources,
        List<PatternResourceEntry> outputResources)
        implements CustomPacketPayload {
    public static final int MAX_ITEMS = 81;
    public static final int MAX_OUTPUTS = 27;
    public static final int MAX_RESOURCES = 9;

    public static final Type<JeiTransferPatternPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "jei_transfer_pattern"));

    public static final StreamCodec<RegistryFriendlyByteBuf, JeiTransferPatternPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.containerId());
                        buf.writeBoolean(p.processing());
                        writeItems(buf, p.inputItems(), MAX_ITEMS);
                        writeItems(buf, p.outputItems(), MAX_OUTPUTS);
                        writeResources(buf, p.inputResources(), MAX_RESOURCES);
                        writeResources(buf, p.outputResources(), MAX_RESOURCES);
                    },
                    buf ->
                            new JeiTransferPatternPayload(
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    readItems(buf, MAX_ITEMS),
                                    readItems(buf, MAX_OUTPUTS),
                                    readResources(buf, MAX_RESOURCES),
                                    readResources(buf, MAX_RESOURCES)));

    private static void writeItems(RegistryFriendlyByteBuf buf, List<ItemStack> items, int cap) {
        int count = items == null ? 0 : Math.min(items.size(), cap);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            ItemStack st = items.get(i);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, st == null ? ItemStack.EMPTY : st);
        }
    }

    private static List<ItemStack> readItems(RegistryFriendlyByteBuf buf, int cap) {
        int count = Math.clamp(buf.readVarInt(), 0, cap);
        List<ItemStack> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
        return List.copyOf(out);
    }

    private static void writeResources(RegistryFriendlyByteBuf buf, List<PatternResourceEntry> list, int cap) {
        int count = list == null ? 0 : Math.min(list.size(), cap);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            PatternResourceEntry.STREAM_CODEC.encode(buf, list.get(i));
        }
    }

    private static List<PatternResourceEntry> readResources(RegistryFriendlyByteBuf buf, int cap) {
        int count = Math.clamp(buf.readVarInt(), 0, cap);
        List<PatternResourceEntry> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(PatternResourceEntry.STREAM_CODEC.decode(buf));
        }
        return List.copyOf(out);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
