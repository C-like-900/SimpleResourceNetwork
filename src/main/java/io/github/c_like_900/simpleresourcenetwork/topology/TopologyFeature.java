package io.github.c_like_900.simpleresourcenetwork.topology;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Payload registration for the Controller's on-demand Blueprint / 3D Network Topology Map. */
public final class TopologyFeature {
    private TopologyFeature() {}

    public record RequestTopologyPayload(int containerId) implements CustomPacketPayload {
        public static final Type<RequestTopologyPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "topology_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestTopologyPayload> STREAM_CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, RequestTopologyPayload::containerId, RequestTopologyPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record TopologySnapshotPayload(NetworkTopologySnapshot snapshot) implements CustomPacketPayload {
        public static final Type<TopologySnapshotPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "topology_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TopologySnapshotPayload> STREAM_CODEC =
                StreamCodec.composite(
                        NetworkTopologySnapshot.STREAM_CODEC,
                        TopologySnapshotPayload::snapshot,
                        TopologySnapshotPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                RequestTopologyPayload.TYPE,
                RequestTopologyPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp
                                            && sp.containerMenu instanceof ControllerMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(sp)
                                            && menu.getBlockEntity() != null) {
                                        NetworkTopologySnapshot snap =
                                                NetworkTopologyBuilder.build(menu.getBlockEntity(), menu.containerId);
                                        PacketDistributor.sendToPlayer(sp, new TopologySnapshotPayload(snap));
                                    }
                                }));

        registrar.playToClient(
                TopologySnapshotPayload.TYPE,
                TopologySnapshotPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> TopologyClientBridge.onSnapshot(payload.snapshot())));
    }
}
