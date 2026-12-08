package io.github.c_like_900.simpleresourcenetwork.fluid.client;

import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class FluidClient {
    private FluidClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(FluidFeature.VAULT_MENU.get(), FluidVaultScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FluidFeature.DRAWER_BLOCK_ENTITY.get(), FluidDrawerRenderer::new);
    }
}
