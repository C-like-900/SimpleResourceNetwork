package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * Client event handler for registering menu screens.
 */
public class ClientModEvents {
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.GRID_MENU.get(), GridScreen::new);
        event.register(ModMenuTypes.CRAFTING_GRID_MENU.get(), CraftingGridScreen::new);
        event.register(ModMenuTypes.CONTROLLER_MENU.get(), ControllerScreen::new);
        event.register(ModMenuTypes.STORAGE_BUS_MENU.get(), StorageBusScreen::new);
        event.register(ModMenuTypes.IMPORT_BUS_MENU.get(), ImportBusScreen::new);
        event.register(ModMenuTypes.EXPORT_BUS_MENU.get(), ExportBusScreen::new);
    }
}
