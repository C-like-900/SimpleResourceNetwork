package io.github.c_like_900.simpleresourcenetwork.gas.client;

import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class GasClient {
    private GasClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(GasFeature.VAULT_MENU.get(), GasVaultScreen::new);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(GasFeature.DRAWER_BLOCK_ENTITY.get(), GasDrawerRenderer::new);
    }
}
