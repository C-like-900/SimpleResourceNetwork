package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record MonitorMenuStatePayload(int containerId, int revision, MonitorSettings settings, String message) implements CustomPacketPayload {
    public static final Type<MonitorMenuStatePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "monitor_menu_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MonitorMenuStatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeVarInt(p.containerId()); buf.writeVarInt(p.revision()); p.settings().write(buf); buf.writeUtf(p.message(), 160); },
            buf -> new MonitorMenuStatePayload(buf.readVarInt(), buf.readVarInt(), MonitorSettings.read(buf), buf.readUtf(160)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
