package io.github.c_like_900.simpleresourcenetwork.potion.client;

import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client screen registration for Stage VIII's Alchemical Potion Diffuser. */
public final class PotionClient {
    private PotionClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PotionFeature.MENU.get(), PotionDiffuserScreen::new);
    }
}
