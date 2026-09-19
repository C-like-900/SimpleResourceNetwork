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

    public static final DeferredHolder<MenuType<?>, MenuType<CraftingGridMenu>> CRAFTING_GRID_MENU =
            MENUS.register("crafting_grid", () -> IMenuTypeExtension.create(CraftingGridMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ControllerMenu>> CONTROLLER_MENU =
            MENUS.register("controller", () -> IMenuTypeExtension.create(ControllerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<StorageBusMenu>> STORAGE_BUS_MENU =
            MENUS.register("storage_bus", () -> IMenuTypeExtension.create(StorageBusMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ImportBusMenu>> IMPORT_BUS_MENU =
            MENUS.register("import_bus", () -> IMenuTypeExtension.create(ImportBusMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<ExportBusMenu>> EXPORT_BUS_MENU =
            MENUS.register("export_bus", () -> IMenuTypeExtension.create(ExportBusMenu::new));
}
