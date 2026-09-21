package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Sent from client to server when switching tabs in the Wireless Universal Terminal.
 * mode: 0 = Storage Grid, 1 = Crafting Grid, 2 = Pattern Terminal, 3 = Autocraft Terminal
 */
public record SwitchTerminalModePayload(int mode) implements CustomPacketPayload {
    public static final Type<SwitchTerminalModePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "switch_terminal_mode"));

    public static final StreamCodec<ByteBuf, SwitchTerminalModePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    SwitchTerminalModePayload::mode,
                    SwitchTerminalModePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
