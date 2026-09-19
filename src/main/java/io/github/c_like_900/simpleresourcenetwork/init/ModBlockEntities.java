package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.blockentity.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/**
 * Registry for all Simple Resource Network BlockEntity types.
 */
public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControllerBlockEntity>> CONTROLLER =
            BLOCK_ENTITIES.register("controller", () ->
                    new BlockEntityType<>(ControllerBlockEntity::new, Set.of(ModBlocks.CONTROLLER.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>> CABLE =
            BLOCK_ENTITIES.register("cable", () ->
                    new BlockEntityType<>(CableBlockEntity::new, Set.of(ModBlocks.CABLE.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageBusBlockEntity>> STORAGE_BUS =
            BLOCK_ENTITIES.register("storage_bus", () ->
                    new BlockEntityType<>(StorageBusBlockEntity::new, Set.of(ModBlocks.STORAGE_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImportBusBlockEntity>> IMPORT_BUS =
            BLOCK_ENTITIES.register("import_bus", () ->
                    new BlockEntityType<>(ImportBusBlockEntity::new, Set.of(ModBlocks.IMPORT_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExportBusBlockEntity>> EXPORT_BUS =
            BLOCK_ENTITIES.register("export_bus", () ->
                    new BlockEntityType<>(ExportBusBlockEntity::new, Set.of(ModBlocks.EXPORT_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GridBlockEntity>> GRID =
            BLOCK_ENTITIES.register("grid", () ->
                    new BlockEntityType<>(GridBlockEntity::new, Set.of(ModBlocks.GRID.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CraftingGridBlockEntity>> CRAFTING_GRID =
            BLOCK_ENTITIES.register("crafting_grid", () ->
                    new BlockEntityType<>(CraftingGridBlockEntity::new, Set.of(ModBlocks.CRAFTING_GRID.get())));
}
