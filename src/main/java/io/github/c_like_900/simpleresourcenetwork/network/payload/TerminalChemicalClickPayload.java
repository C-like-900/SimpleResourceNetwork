package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server click on a gas/chemical entry inside GridScreen using a carried Mekanism chemical container. */
public record TerminalChemicalClickPayload(int containerId, ChemicalResource chemical, int button)
        implements CustomPacketPayload {
    public static final Type<TerminalChemicalClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "terminal_chemical_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalChemicalClickPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeVarInt(payload.containerId());
                        ChemicalResource.STREAM_CODEC.encode(
                                buf, payload.chemical() == null ? ChemicalResource.EMPTY : payload.chemical());
                        buf.writeVarInt(payload.button());
                    },
                    buf ->
                            new TerminalChemicalClickPayload(
                                    buf.readVarInt(), ChemicalResource.STREAM_CODEC.decode(buf), buf.readVarInt()));

    public TerminalChemicalClickPayload {
        chemical = chemical == null ? ChemicalResource.EMPTY : chemical;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
