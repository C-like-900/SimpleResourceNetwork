package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;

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
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;

import java.util.Set;

/** The green processing network has its own conductors and does not transport resource-network traffic. */
public final class EntangledFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    public static final DeferredBlock<EntangledPatternStorageBlock> STORAGE_BLOCK =
            BLOCKS.registerBlock(
                    "entangled_pattern_storage",
                    EntangledPatternStorageBlock::new,
                    p -> p.strength(3.5f).sound(SoundType.METAL));
    public static final DeferredBlock<EntangledProviderBlock> PROVIDER_BLOCK =
            BLOCKS.registerBlock(
                    "entangled_provider",
                    EntangledProviderBlock::new,
                    p -> p.strength(2.0f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<EntangledCableBlock> CABLE_BLOCK =
            BLOCKS.registerBlock(
                    "entangled_cable",
                    EntangledCableBlock::new,
                    p -> p.strength(1.5f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> STORAGE_ITEM = ITEMS.registerSimpleBlockItem(STORAGE_BLOCK);
    public static final DeferredItem<BlockItem> PROVIDER_ITEM = ITEMS.registerSimpleBlockItem(PROVIDER_BLOCK);
    public static final DeferredItem<BlockItem> CABLE_ITEM = ITEMS.registerSimpleBlockItem(CABLE_BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EntangledPatternStorageBlockEntity>>
            STORAGE_ENTITY =
                    ENTITIES.register(
                            "entangled_pattern_storage",
                            () ->
                                    new BlockEntityType<>(
                                            EntangledPatternStorageBlockEntity::new, Set.of(STORAGE_BLOCK.get())));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EntangledProviderBlockEntity>>
            PROVIDER_ENTITY =
                    ENTITIES.register(
                            "entangled_provider",
                            () ->
                                    new BlockEntityType<>(
                                            EntangledProviderBlockEntity::new, Set.of(PROVIDER_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<EntangledPatternStorageMenu>> STORAGE_MENU =
            MENUS.register(
                    "entangled_pattern_storage", () -> IMenuTypeExtension.create(EntangledPatternStorageMenu::new));

    private EntangledFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK, STORAGE_ENTITY.get(), (storage, side) -> VanillaContainerWrapper.of(storage));
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, STORAGE_ENTITY.get(), CrafterBlockEntity::getFluidReturnHandler);
        MekanismChemicalBridge.registerBlockCapability(
                event, STORAGE_ENTITY.get(), CrafterBlockEntity::getChemicalReturnHandler);
    }
}
