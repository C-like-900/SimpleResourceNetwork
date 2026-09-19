package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * Client event handler for registering menu screens and renderers.
 */
public class ClientModEvents {
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.GRID_MENU.get(), GridScreen::new);
    }
}
