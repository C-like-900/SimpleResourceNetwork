package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The sample is only an optimistic concurrency check; the server never inserts it into any inventory. */
public record PatternEditPayload(
        int containerId, int revision, int slot, ItemStack sample, int amount, PatternStep step)
        implements CustomPacketPayload {
    public static final Type<PatternEditPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pattern_edit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PatternEditPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeVarInt(payload.revision());
                        buffer.writeVarInt(payload.slot());
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, payload.sample());
                        buffer.writeVarInt(payload.amount());
                        PatternStep.STREAM_CODEC.encode(buffer, payload.step());
                    },
                    buffer ->
                            new PatternEditPayload(
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    PatternData.readSample(buffer),
                                    buffer.readVarInt(),
                                    PatternStep.STREAM_CODEC.decode(buffer)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
