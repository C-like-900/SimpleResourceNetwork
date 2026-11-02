package io.github.c_like_900.simpleresourcenetwork.storage;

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

/** Common registration has no dependency on client screens. */
public final class BulkStorageFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<BulkStorageBlock> BLOCK =
            BLOCKS.registerBlock(
                    "bulk_storage",
                    BulkStorageBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL));
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "bulk_storage",
                    properties -> new BulkStorageBlockItem(BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BulkStorageBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "bulk_storage", () -> new BlockEntityType<>(BulkStorageBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<BulkStorageMenu>> MENU =
            MENUS.register("bulk_storage", () -> IMenuTypeExtension.create(BulkStorageMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BulkStorageData>> DATA =
            COMPONENTS.register(
                    "bulk_storage_data",
                    () ->
                            DataComponentType.<BulkStorageData>builder()
                                    .persistent(BulkStorageData.CODEC)
                                    .networkSynchronized(BulkStorageData.STREAM_CODEC)
                                    .build());

    private BulkStorageFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), BulkStorageBlockEntity::getItemHandler);
    }
}
