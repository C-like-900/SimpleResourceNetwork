package io.github.c_like_900.simpleresourcenetwork.autocraft;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server request to pin or unpin an active autocraft job onto the player's persistent HUD overlay. */
public record PinCraftHudPayload(int containerId, int jobId, boolean pin) implements CustomPacketPayload {
    public static final Type<PinCraftHudPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pin_craft_hud"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PinCraftHudPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.containerId());
                        buf.writeVarInt(p.jobId());
                        buf.writeBoolean(p.pin());
                    },
                    buf -> new PinCraftHudPayload(buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
