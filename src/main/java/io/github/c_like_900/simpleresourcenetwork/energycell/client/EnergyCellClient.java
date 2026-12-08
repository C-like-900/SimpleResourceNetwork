package io.github.c_like_900.simpleresourcenetwork.energycell.client;

import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class EnergyCellClient {
    private EnergyCellClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(EnergyCellFeature.MENU.get(), EnergyCellScreen::new);
    }
}
