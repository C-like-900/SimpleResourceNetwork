package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** S2C snapshot syncing the fluid/gas input and output slots of the Pattern Terminal. */
public record PatternResourceStatePayload(
        int containerId,
        List<Optional<PatternResourceEntry>> resourceInputs,
        List<Optional<PatternResourceEntry>> resourceOutputs)
        implements CustomPacketPayload {
    public static final int INPUT_SLOTS = 6;
    public static final int OUTPUT_SLOTS = 3;

    public static final Type<PatternResourceStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pattern_resource_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternResourceStatePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        writeList(buf, payload.resourceInputs(), INPUT_SLOTS);
                        writeList(buf, payload.resourceOutputs(), OUTPUT_SLOTS);
                    },
                    buf ->
                            new PatternResourceStatePayload(
                                    buf.readVarInt(), readList(buf, INPUT_SLOTS), readList(buf, OUTPUT_SLOTS)));

    private static void writeList(
            RegistryFriendlyByteBuf buf, List<Optional<PatternResourceEntry>> list, int expected) {
        buf.writeVarInt(expected);
        for (int i = 0; i < expected; i++) {
            Optional<PatternResourceEntry> opt = i < list.size() ? list.get(i) : Optional.empty();
            buf.writeBoolean(opt.isPresent());
            opt.ifPresent(entry -> PatternResourceEntry.STREAM_CODEC.encode(buf, entry));
        }
    }

    private static List<Optional<PatternResourceEntry>> readList(RegistryFriendlyByteBuf buf, int maximum) {
        int count = Math.clamp(buf.readVarInt(), 0, maximum);
        List<Optional<PatternResourceEntry>> out = new ArrayList<>(maximum);
        for (int i = 0; i < count; i++) {
            if (buf.readBoolean()) {
                out.add(Optional.of(PatternResourceEntry.STREAM_CODEC.decode(buf)));
            } else {
                out.add(Optional.empty());
            }
        }
        while (out.size() < maximum) {
            out.add(Optional.empty());
        }
        return List.copyOf(out);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
