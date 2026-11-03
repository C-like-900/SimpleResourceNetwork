package io.github.c_like_900.simpleresourcenetwork.antimatter.client;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class AntimatterClient {
    private AntimatterClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(AntimatterFeature.MENU.get(), AntimatterCondenserScreen::new);
    }
}
