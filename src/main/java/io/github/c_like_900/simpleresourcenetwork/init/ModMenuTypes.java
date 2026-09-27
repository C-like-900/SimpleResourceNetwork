package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.menu.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry for container menus.
 */
public class ModMenuTypes {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<GridMenu>> GRID_MENU =
            MENUS.register("grid", () -> IMenuTypeExtension.create(GridMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ControllerMenu>> CONTROLLER_MENU =
            MENUS.register("controller", () -> IMenuTypeExtension.create(ControllerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<StorageBusMenu>> STORAGE_BUS_MENU =
            MENUS.register("storage_bus", () -> IMenuTypeExtension.create(StorageBusMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ImportBusMenu>> IMPORT_BUS_MENU =
            MENUS.register("import_bus", () -> IMenuTypeExtension.create(ImportBusMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ExportBusMenu>> EXPORT_BUS_MENU =
            MENUS.register("export_bus", () -> IMenuTypeExtension.create(ExportBusMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PatternTerminalMenu>> PATTERN_TERMINAL_MENU =
            MENUS.register("pattern_terminal", () -> IMenuTypeExtension.create(PatternTerminalMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<CrafterMenu>> CRAFTER_MENU =
            MENUS.register("crafter", () -> IMenuTypeExtension.create(CrafterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AutocraftTerminalMenu>> AUTOCRAFT_TERMINAL_MENU =
            MENUS.register("autocraft_terminal", () -> IMenuTypeExtension.create(AutocraftTerminalMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<InterfaceMenu>> INTERFACE_MENU =
            MENUS.register("interface", () -> IMenuTypeExtension.create(InterfaceMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WirelessTransceiverMenu>> WIRELESS_TRANSCEIVER_MENU =
            MENUS.register("wireless_transceiver", () -> IMenuTypeExtension.create(WirelessTransceiverMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<PatternStorageMenu>> PATTERN_STORAGE_MENU =
            MENUS.register("pattern_storage", () -> IMenuTypeExtension.create(PatternStorageMenu::new));
}
