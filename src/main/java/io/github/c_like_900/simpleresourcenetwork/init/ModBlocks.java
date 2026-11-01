package io.github.c_like_900.simpleresourcenetwork.init;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.block.*;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registry for all Simple Resource Network blocks. */
public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);

    public static final DeferredBlock<ControllerBlock> CONTROLLER =
            BLOCKS.registerBlock(
                    "controller",
                    ControllerBlock::new,
                    props -> props.strength(3.5f).sound(SoundType.NETHERITE_BLOCK).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<CableBlock> CABLE =
            BLOCKS.registerBlock(
                    "cable", CableBlock::new, props -> props.strength(1.5f).sound(SoundType.COPPER).noOcclusion());

    public static final DeferredBlock<StorageBusBlock> STORAGE_BUS =
            BLOCKS.registerBlock(
                    "storage_bus",
                    StorageBusBlock::new,
                    props -> props.strength(2.0f).sound(SoundType.METAL).noOcclusion());

    public static final DeferredBlock<ImportBusBlock> IMPORT_BUS =
            BLOCKS.registerBlock(
                    "import_bus",
                    ImportBusBlock::new,
                    props -> props.strength(2.0f).sound(SoundType.METAL).noOcclusion());

    public static final DeferredBlock<ExportBusBlock> EXPORT_BUS =
            BLOCKS.registerBlock(
                    "export_bus",
                    ExportBusBlock::new,
                    props -> props.strength(2.0f).sound(SoundType.METAL).noOcclusion());

    public static final DeferredBlock<GridBlock> GRID =
            BLOCKS.registerBlock(
                    "grid",
                    GridBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<PatternTerminalBlock> PATTERN_TERMINAL =
            BLOCKS.registerBlock(
                    "pattern_terminal",
                    PatternTerminalBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<CrafterBlock> CRAFTER =
            BLOCKS.registerBlock(
                    "crafter",
                    CrafterBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<AutocraftTerminalBlock> AUTOCRAFT_TERMINAL =
            BLOCKS.registerBlock(
                    "autocraft_terminal",
                    AutocraftTerminalBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<InterfaceBlock> INTERFACE =
            BLOCKS.registerBlock(
                    "interface",
                    InterfaceBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<WirelessTransceiverBlock> WIRELESS_TRANSCEIVER =
            BLOCKS.registerBlock(
                    "wireless_transceiver",
                    WirelessTransceiverBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<DimensionalTransceiverBlock> DIMENSIONAL_TRANSCEIVER =
            BLOCKS.registerBlock(
                    "dimensional_transceiver",
                    DimensionalTransceiverBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<PatternStorageBlock> PATTERN_STORAGE =
            BLOCKS.registerBlock(
                    "pattern_storage",
                    PatternStorageBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<StorageDrawerBlock> STORAGE_DRAWER =
            BLOCKS.registerBlock(
                    "storage_drawer",
                    StorageDrawerBlock::new,
                    props -> props.strength(3.0f).sound(SoundType.NETHERITE_BLOCK).pushReaction(PushReaction.BLOCK));

    public static final DeferredBlock<CraftingCableBlock> CRAFTING_CABLE =
            BLOCKS.registerBlock(
                    "crafting_cable",
                    CraftingCableBlock::new,
                    props -> props.strength(1.5f).sound(SoundType.COPPER).noOcclusion());
}
