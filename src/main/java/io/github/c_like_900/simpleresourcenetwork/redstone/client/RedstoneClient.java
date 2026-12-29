package io.github.c_like_900.simpleresourcenetwork.redstone.client;

import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-only screen registration for the Redstone Beacon. */
public final class RedstoneClient {
    private RedstoneClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(RedstoneFeature.MENU.get(), RedstoneBeaconScreen::new);
    }
}
