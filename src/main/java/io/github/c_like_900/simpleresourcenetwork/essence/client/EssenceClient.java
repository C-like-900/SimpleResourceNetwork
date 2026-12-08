package io.github.c_like_900.simpleresourcenetwork.essence.client;

import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class EssenceClient {
    private EssenceClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(EssenceFeature.SOURCE_MENU.get(), SourceVesselScreen::new);
        event.register(EssenceFeature.SOUL_MENU.get(), SoulPhylacteryScreen::new);
    }
}
