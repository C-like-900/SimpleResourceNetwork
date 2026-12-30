package io.github.c_like_900.simpleresourcenetwork.automation.client;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;

import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client-side menu screen registrations for Stage IX Automation Trio. */
public final class AutomationClient {
    private AutomationClient() {}

    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(AutomationFeature.TICK_ACCELERATOR_MENU.get(), TickAcceleratorScreen::new);
        event.register(AutomationFeature.BLOCK_PLACER_MENU.get(), BlockPlacerScreen::new);
        event.register(AutomationFeature.BLOCK_BREAKER_MENU.get(), BlockBreakerScreen::new);
    }
}
