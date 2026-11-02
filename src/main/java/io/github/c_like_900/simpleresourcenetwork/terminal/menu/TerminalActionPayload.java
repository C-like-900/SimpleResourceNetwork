package io.github.c_like_900.simpleresourcenetwork.terminal.menu;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client intent contains selectors only; item samples and prices always come from the server. */
public record TerminalActionPayload(
        int containerId,
        int request,
        int revision,
        int action,
        int index,
        int expectedLevel,
        int targetSlot,
        int mode,
        int amount,
        int sampleSource,
        boolean enabled)
        implements CustomPacketPayload {
    public static final int BUY = 0;
    public static final int GLOBAL = 1;
    public static final int SAVE_RULE = 2;
    public static final int TOGGLE_RULE = 3;
    public static final int DELETE_RULE = 4;
    public static final int REFRESH = 5;
    public static final int ANY_SAMPLE = -1;
    public static final int CURSOR_SAMPLE = -2;
    public static final int EXISTING_SAMPLE = -3;

    public static final Type<TerminalActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "terminal_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalActionPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeVarInt(payload.request());
                        buffer.writeVarInt(payload.revision());
                        buffer.writeVarInt(payload.action());
                        buffer.writeVarInt(payload.index());
                        buffer.writeVarInt(payload.expectedLevel());
                        buffer.writeVarInt(payload.targetSlot());
                        buffer.writeVarInt(payload.mode());
                        buffer.writeVarInt(payload.amount());
                        buffer.writeVarInt(payload.sampleSource());
                        buffer.writeBoolean(payload.enabled());
                    },
                    buffer ->
                            new TerminalActionPayload(
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
