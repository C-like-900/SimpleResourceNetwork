package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server hotkey packet requesting to open the player's Wireless Terminal from any inventory slot. */
public record OpenWirelessTerminalPayload() implements CustomPacketPayload {
    public static final OpenWirelessTerminalPayload INSTANCE = new OpenWirelessTerminalPayload();

    public static final Type<OpenWirelessTerminalPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "open_wireless_terminal"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenWirelessTerminalPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
