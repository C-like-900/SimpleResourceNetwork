package io.github.c_like_900.simpleresourcenetwork.capsule.client;

import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleClientBridge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only registration for Stage V's Quantum Capsule GPU 3D preview renderer, drag-selection hooks, and HUD. */
public final class CapsuleClient {
    private static boolean eventsRegistered;

    private CapsuleClient() {}

    public static void registerModListeners(IEventBus modEventBus) {
        modEventBus.addListener(CapsuleClient::onRegisterPipRenderers);
    }

    private static void onRegisterPipRenderers(RegisterPictureInPictureRenderersEvent event) {
        event.register(Capsule3DRenderState.class, Capsule3DRenderer::new);
    }

    public static void register() {
        CapsuleClientBridge.install(CapsuleHologramRenderer.INSTANCE);
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(CapsuleHologramRenderer::onClientTick);
            NeoForge.EVENT_BUS.addListener(CapsuleHologramRenderer::onSubmitCustomGeometry);
            NeoForge.EVENT_BUS.addListener(CapsuleHologramRenderer::onRenderGuiPost);
        }
    }
}
