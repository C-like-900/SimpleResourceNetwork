package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record MonitorMenuStatePayload(int containerId, int revision, MonitorSettings settings, String message)
        implements CustomPacketPayload {
    public static final Type<MonitorMenuStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "monitor_menu_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MonitorMenuStatePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeVarInt(payload.containerId());
                        buffer.writeVarInt(payload.revision());
                        payload.settings().write(buffer);
                        buffer.writeUtf(payload.message(), 160);
                    },
                    buffer ->
                            new MonitorMenuStatePayload(
                                    buffer.readVarInt(),
                                    buffer.readVarInt(),
                                    MonitorSettings.read(buffer),
                                    buffer.readUtf(160)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
