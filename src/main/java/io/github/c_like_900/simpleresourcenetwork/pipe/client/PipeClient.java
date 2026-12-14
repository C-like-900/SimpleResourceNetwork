package io.github.c_like_900.simpleresourcenetwork.pipe.client;

import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only screen and block-entity renderer hooks for autonomous logistic pipes. */
public final class PipeClient {
    private PipeClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PipeFeature.ENDPOINT_MENU.get(), PipeEndpointScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PipeFeature.BLOCK_ENTITY.get(), LogisticPipeRenderer::new);
    }
}
