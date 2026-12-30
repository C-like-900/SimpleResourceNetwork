package io.github.c_like_900.simpleresourcenetwork.topology.client;

import io.github.c_like_900.simpleresourcenetwork.topology.TopologyClientBridge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only registration for the Controller's GPU 3D Network Topology Map and 3D X-Ray Waypoint Beacon. */
public final class TopologyClient {
    private static boolean eventsRegistered;

    private TopologyClient() {}

    public static void registerModListeners(IEventBus modEventBus) {
        modEventBus.addListener(TopologyClient::onRegisterPipRenderers);
    }

    private static void onRegisterPipRenderers(RegisterPictureInPictureRenderersEvent event) {
        event.register(Topology3DRenderState.class, Topology3DRenderer::new);
    }

    public static void register() {
        TopologyClientBridge.install(NetworkTopologyScreen::receiveSnapshot);
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(NetworkWaypointRenderer::onSubmitCustomGeometry);
            NeoForge.EVENT_BUS.addListener(NetworkWaypointRenderer::onRenderGuiPost);
        }
    }
}
