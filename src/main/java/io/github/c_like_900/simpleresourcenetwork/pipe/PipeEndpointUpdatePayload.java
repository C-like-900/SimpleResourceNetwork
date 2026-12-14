package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Client -> Server action packet mutating one setting or ghost filter slot on an open PipeEndpointMenu. */
public record PipeEndpointUpdatePayload(
        int containerId, int channelOrdinal, int action, int argument, ItemStack ghostStack, String resourceId)
        implements CustomPacketPayload {
    public static final int ACTION_CYCLE_MODE = 0;
    public static final int ACTION_CYCLE_ROUTING = 1;
    public static final int ACTION_CYCLE_REDSTONE = 2;
    public static final int ACTION_DELTA_PRIORITY = 3;
    public static final int ACTION_TOGGLE_BLACKLIST = 4;
    public static final int ACTION_TOGGLE_MATCH_COMPONENTS = 5;
    public static final int ACTION_CLICK_FILTER_SLOT = 6;
    public static final int ACTION_CYCLE_NETWORK_FILTER = 7;
    public static final int ACTION_CLEAR_FILTER = 8;

    public static final Type<PipeEndpointUpdatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "pipe_endpoint_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeEndpointUpdatePayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public PipeEndpointUpdatePayload decode(RegistryFriendlyByteBuf buf) {
                    int containerId = buf.readVarInt();
                    int channelOrdinal = buf.readByte();
                    int action = buf.readByte();
                    int argument = buf.readVarInt();
                    ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                    String resourceId = buf.readUtf(128);
                    return new PipeEndpointUpdatePayload(
                            containerId, channelOrdinal, action, argument, stack, resourceId);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, PipeEndpointUpdatePayload value) {
                    buf.writeVarInt(value.containerId());
                    buf.writeByte(value.channelOrdinal());
                    buf.writeByte(value.action());
                    buf.writeVarInt(value.argument());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(
                            buf, value.ghostStack() == null ? ItemStack.EMPTY : value.ghostStack());
                    buf.writeUtf(value.resourceId() == null ? "" : value.resourceId(), 128);
                }
            };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
