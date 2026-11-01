package io.github.c_like_900.simpleresourcenetwork.monitor;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class MonitorClient {
    private MonitorClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(MonitorFeature.MENU.get(), MonitorScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(MonitorFeature.BLOCK_ENTITY.get(), MonitorRenderer::new);
    }
}
