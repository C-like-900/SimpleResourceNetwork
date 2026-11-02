package io.github.c_like_900.simpleresourcenetwork.generator;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration stays independent of the optional client screen and renderer. */
public final class GeneratorFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<MatterSynthesizerBlock> BLOCK =
            BLOCKS.registerBlock(
                    "matter_synthesizer",
                    MatterSynthesizerBlock::new,
                    properties -> properties.strength(4.0f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "matter_synthesizer",
                    properties -> new MatterSynthesizerBlockItem(BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatterSynthesizerBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "matter_synthesizer",
                    () -> new BlockEntityType<>(MatterSynthesizerBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<MatterSynthesizerMenu>> MENU =
            MENUS.register("matter_synthesizer", () -> IMenuTypeExtension.create(MatterSynthesizerMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MatterSynthesizerData>> DATA =
            COMPONENTS.register(
                    "matter_synthesizer_data",
                    () ->
                            DataComponentType.<MatterSynthesizerData>builder()
                                    .persistent(MatterSynthesizerData.CODEC)
                                    .networkSynchronized(MatterSynthesizerData.STREAM_CODEC)
                                    .build());

    private GeneratorFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), MatterSynthesizerBlockEntity::getItemHandler);
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), (generator, side) -> generator.getEnergyStorage());
    }
}
