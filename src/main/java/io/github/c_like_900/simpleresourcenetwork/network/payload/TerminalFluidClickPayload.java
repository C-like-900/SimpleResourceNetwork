package io.github.c_like_900.simpleresourcenetwork.network.payload;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** Client -> server bucket/tank click on a fluid cell (or empty area to deposit) in GridScreen's Resources tab. */
public record TerminalFluidClickPayload(int containerId, FluidResource fluid, int button)
        implements CustomPacketPayload {
    public static final Type<TerminalFluidClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "terminal_fluid_click"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalFluidClickPayload> STREAM_CODEC =
            StreamCodec.of(TerminalFluidClickPayload::write, TerminalFluidClickPayload::read);

    public TerminalFluidClickPayload {
        fluid = fluid == null ? FluidResource.EMPTY : fluid;
    }

    private static void write(RegistryFriendlyByteBuf buf, TerminalFluidClickPayload payload) {
        buf.writeVarInt(payload.containerId());
        boolean hasFluid = !payload.fluid().isEmpty();
        buf.writeBoolean(hasFluid);
        if (hasFluid) {
            FluidResource.STREAM_CODEC.encode(buf, payload.fluid());
        }
        buf.writeVarInt(payload.button());
    }

    private static TerminalFluidClickPayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        boolean hasFluid = buf.readBoolean();
        FluidResource fluid = hasFluid ? FluidResource.STREAM_CODEC.decode(buf) : FluidResource.EMPTY;
        int button = buf.readVarInt();
        return new TerminalFluidClickPayload(containerId, fluid, button);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
