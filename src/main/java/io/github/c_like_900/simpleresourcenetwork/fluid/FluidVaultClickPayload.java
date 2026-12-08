package io.github.c_like_900.simpleresourcenetwork.fluid;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server request to fill or drain a specific FluidVault cell using the item held on the cursor. */
public record FluidVaultClickPayload(int containerId, int cell, int button, boolean shift)
        implements CustomPacketPayload {
    public static final Type<FluidVaultClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "fluid_vault_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidVaultClickPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public FluidVaultClickPayload decode(RegistryFriendlyByteBuf buffer) {
                    return new FluidVaultClickPayload(
                            buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean());
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, FluidVaultClickPayload payload) {
                    buffer.writeVarInt(payload.containerId);
                    buffer.writeVarInt(payload.cell);
                    buffer.writeVarInt(payload.button);
                    buffer.writeBoolean(payload.shift);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
