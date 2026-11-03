package io.github.c_like_900.simpleresourcenetwork.entangled.client;

import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class EntangledClient {
    private EntangledClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(EntangledFeature.STORAGE_MENU.get(), EntangledPatternStorageScreen::new);
    }
}
