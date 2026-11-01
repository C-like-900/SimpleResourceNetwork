package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record MonitorSettingsPayload(int containerId, BlockPos anchor, int revision, MonitorSettings settings) implements CustomPacketPayload {
    public static final Type<MonitorSettingsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "monitor_settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MonitorSettingsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeVarInt(p.containerId()); buf.writeBlockPos(p.anchor()); buf.writeVarInt(p.revision()); p.settings().write(buf); },
            buf -> new MonitorSettingsPayload(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(), MonitorSettings.read(buf)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
