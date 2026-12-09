package io.github.c_like_900.simpleresourcenetwork.gas;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server click on a GasVault cell with a held Mekanism chemical container. */
public record GasVaultClickPayload(int containerId, int cell, int button, boolean shift)
        implements CustomPacketPayload {
    public static final Type<GasVaultClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "gas_vault_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasVaultClickPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        buf.writeVarInt(payload.cell());
                        buf.writeVarInt(payload.button());
                        buf.writeBoolean(payload.shift());
                    },
                    buf ->
                            new GasVaultClickPayload(
                                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
