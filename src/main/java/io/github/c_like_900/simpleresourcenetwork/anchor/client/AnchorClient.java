package io.github.c_like_900.simpleresourcenetwork.anchor.client;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client-only registration for the Network Anchor screen, overlay sync handler, and 3D chunk boundary renderer. */
public final class AnchorClient {
    private static boolean listenersRegistered;

    private AnchorClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(AnchorFeature.MENU.get(), NetworkAnchorScreen::new);
        AnchorFeature.overlayClientHandler = AnchorClientCache::handleSync;
        if (!listenersRegistered) {
            listenersRegistered = true;
            NeoForge.EVENT_BUS.addListener(AnchorOverlayRenderer::onSubmitCustomGeometry);
            NeoForge.EVENT_BUS.addListener(AnchorClientCache::onLoggingOut);
        }
    }
}
