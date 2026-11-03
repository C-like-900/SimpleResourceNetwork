package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public record PatternEditorStatePayload(
        int containerId,
        int revision,
        List<PatternStep> steps,
        ItemStack ghostCursor,
        PatternStep cursorStep,
        boolean cursorOutput)
        implements CustomPacketPayload {
    public static final Type<PatternEditorStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pattern_editor_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PatternEditorStatePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeVarInt(payload.revision());
                        buffer.writeVarInt(payload.steps().size());
                        for (PatternStep step : payload.steps()) {
                            PatternStep.STREAM_CODEC.encode(buffer, step);
                        }
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, payload.ghostCursor());
                        PatternStep.STREAM_CODEC.encode(buffer, payload.cursorStep());
                        buffer.writeBoolean(payload.cursorOutput());
                    },
                    buffer -> {
                        int menu = buffer.readVarInt();
                        int revision = buffer.readVarInt();
                        int count = PatternData.boundedSize(buffer, PatternData.MAX_INPUTS);
                        List<PatternStep> steps = new ArrayList<>(count);
                        for (int i = 0; i < count; i++) {
                            steps.add(PatternStep.STREAM_CODEC.decode(buffer));
                        }
                        return new PatternEditorStatePayload(
                                menu,
                                revision,
                                steps,
                                PatternData.readSample(buffer),
                                PatternStep.STREAM_CODEC.decode(buffer),
                                buffer.readBoolean());
                    });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
