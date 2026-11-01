package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.blockentity.*;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Registry for all Simple Resource Network BlockEntity types. */
public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControllerBlockEntity>> CONTROLLER =
            BLOCK_ENTITIES.register(
                    "controller",
                    () -> new BlockEntityType<>(ControllerBlockEntity::new, Set.of(ModBlocks.CONTROLLER.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>> CABLE =
            BLOCK_ENTITIES.register(
                    "cable", () -> new BlockEntityType<>(CableBlockEntity::new, Set.of(ModBlocks.CABLE.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageBusBlockEntity>> STORAGE_BUS =
            BLOCK_ENTITIES.register(
                    "storage_bus",
                    () -> new BlockEntityType<>(StorageBusBlockEntity::new, Set.of(ModBlocks.STORAGE_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ImportBusBlockEntity>> IMPORT_BUS =
            BLOCK_ENTITIES.register(
                    "import_bus",
                    () -> new BlockEntityType<>(ImportBusBlockEntity::new, Set.of(ModBlocks.IMPORT_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExportBusBlockEntity>> EXPORT_BUS =
            BLOCK_ENTITIES.register(
                    "export_bus",
                    () -> new BlockEntityType<>(ExportBusBlockEntity::new, Set.of(ModBlocks.EXPORT_BUS.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GridBlockEntity>> GRID =
            BLOCK_ENTITIES.register(
                    "grid", () -> new BlockEntityType<>(GridBlockEntity::new, Set.of(ModBlocks.GRID.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PatternTerminalBlockEntity>>
            PATTERN_TERMINAL =
                    BLOCK_ENTITIES.register(
                            "pattern_terminal",
                            () ->
                                    new BlockEntityType<>(
                                            PatternTerminalBlockEntity::new, Set.of(ModBlocks.PATTERN_TERMINAL.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrafterBlockEntity>> CRAFTER =
            BLOCK_ENTITIES.register(
                    "crafter", () -> new BlockEntityType<>(CrafterBlockEntity::new, Set.of(ModBlocks.CRAFTER.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AutocraftTerminalBlockEntity>>
            AUTOCRAFT_TERMINAL =
                    BLOCK_ENTITIES.register(
                            "autocraft_terminal",
                            () ->
                                    new BlockEntityType<>(
                                            AutocraftTerminalBlockEntity::new,
                                            Set.of(ModBlocks.AUTOCRAFT_TERMINAL.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterfaceBlockEntity>> INTERFACE =
            BLOCK_ENTITIES.register(
                    "interface",
                    () -> new BlockEntityType<>(InterfaceBlockEntity::new, Set.of(ModBlocks.INTERFACE.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessTransceiverBlockEntity>>
            WIRELESS_TRANSCEIVER =
                    BLOCK_ENTITIES.register(
                            "wireless_transceiver",
                            () ->
                                    new BlockEntityType<>(
                                            WirelessTransceiverBlockEntity::new,
                                            Set.of(ModBlocks.WIRELESS_TRANSCEIVER.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DimensionalTransceiverBlockEntity>>
            DIMENSIONAL_TRANSCEIVER =
                    BLOCK_ENTITIES.register(
                            "dimensional_transceiver",
                            () ->
                                    new BlockEntityType<>(
                                            DimensionalTransceiverBlockEntity::new,
                                            Set.of(ModBlocks.DIMENSIONAL_TRANSCEIVER.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PatternStorageBlockEntity>> PATTERN_STORAGE =
            BLOCK_ENTITIES.register(
                    "pattern_storage",
                    () ->
                            new BlockEntityType<>(
                                    PatternStorageBlockEntity::new, Set.of(ModBlocks.PATTERN_STORAGE.get())));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageDrawerBlockEntity>> STORAGE_DRAWER =
            BLOCK_ENTITIES.register(
                    "storage_drawer",
                    () -> new BlockEntityType<>(StorageDrawerBlockEntity::new, Set.of(ModBlocks.STORAGE_DRAWER.get())));
}
