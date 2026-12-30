package io.github.c_like_900.simpleresourcenetwork.telemetry;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Common payload registration for the Controller's live Network Telemetry dashboard. */
public final class TelemetryFeature {
    private TelemetryFeature() {}

    public record RequestTelemetryPayload(int containerId, int windowId, String selectedKey)
            implements CustomPacketPayload {
        public static final Type<RequestTelemetryPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "request_network_telemetry"));

        public static final StreamCodec<RegistryFriendlyByteBuf, RequestTelemetryPayload> STREAM_CODEC =
                new StreamCodec<>() {
                    @Override
                    public RequestTelemetryPayload decode(RegistryFriendlyByteBuf buf) {
                        return new RequestTelemetryPayload(
                                buf.readVarInt(), buf.readVarInt(), buf.readUtf(NetworkTelemetrySnapshot.MAX_STR));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, RequestTelemetryPayload payload) {
                        buf.writeVarInt(payload.containerId());
                        buf.writeVarInt(payload.windowId());
                        buf.writeUtf(
                                payload.selectedKey() == null ? "" : payload.selectedKey(),
                                NetworkTelemetrySnapshot.MAX_STR);
                    }
                };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                RequestTelemetryPayload.TYPE,
                RequestTelemetryPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer serverPlayer
                                            && serverPlayer.containerMenu instanceof ControllerMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(serverPlayer)) {
                                        ControllerBlockEntity controller = menu.getBlockEntity();
                                        if (controller != null && !controller.isRemoved()) {
                                            ResourceNetwork net = controller.getNetwork();
                                            if (net != null) {
                                                NetworkTelemetrySnapshot snap =
                                                        net.getTelemetry()
                                                                .buildSnapshot(
                                                                        menu.containerId,
                                                                        payload.windowId(),
                                                                        payload.selectedKey(),
                                                                        net.isActive());
                                                PacketDistributor.sendToPlayer(serverPlayer, snap);
                                            }
                                        }
                                    }
                                }));
        registrar.playToClient(
                NetworkTelemetrySnapshot.TYPE,
                NetworkTelemetrySnapshot.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> TelemetryClientBridge.deliver(payload)));
    }
}
