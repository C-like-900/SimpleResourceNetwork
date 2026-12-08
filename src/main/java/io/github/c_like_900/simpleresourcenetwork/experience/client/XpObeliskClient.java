package io.github.c_like_900.simpleresourcenetwork.experience.client;

import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class XpObeliskClient {
    private XpObeliskClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(XpObeliskFeature.MENU.get(), XpObeliskScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(XpObeliskFeature.BLOCK_ENTITY.get(), XpObeliskRenderer::new);
    }
}
