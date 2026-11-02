package io.github.c_like_900.simpleresourcenetwork.generator.client;

import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class GeneratorClient {
    private GeneratorClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GeneratorFeature.MENU.get(), MatterSynthesizerScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(GeneratorFeature.BLOCK_ENTITY.get(), MatterSynthesizerRenderer::new);
    }
}
