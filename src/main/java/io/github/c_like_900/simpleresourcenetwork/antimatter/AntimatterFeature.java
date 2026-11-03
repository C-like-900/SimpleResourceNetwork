package io.github.c_like_900.simpleresourcenetwork.antimatter;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Set;

public final class AntimatterFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<IngredientType<?>> INGREDIENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<AntimatterCondenserBlock> BLOCK =
            BLOCKS.registerBlock(
                    "antimatter_condenser",
                    AntimatterCondenserBlock::new,
                    properties -> properties.strength(4.0f).sound(SoundType.METAL));
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "antimatter_condenser",
                    properties ->
                            new AntimatterCondenserBlockItem(BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredItem<Item> ANTIMATTER = ITEMS.registerSimpleItem("antimatter");
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AntimatterCondenserBlockEntity>>
            BLOCK_ENTITY =
                    ENTITIES.register(
                            "antimatter_condenser",
                            () -> new BlockEntityType<>(AntimatterCondenserBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<AntimatterCondenserMenu>> MENU =
            MENUS.register("antimatter_condenser", () -> IMenuTypeExtension.create(AntimatterCondenserMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AntimatterCondenserData>> DATA =
            COMPONENTS.register(
                    "antimatter_condenser_data",
                    () ->
                            DataComponentType.<AntimatterCondenserData>builder()
                                    .persistent(AntimatterCondenserData.CODEC)
                                    .networkSynchronized(AntimatterCondenserData.STREAM_CODEC)
                                    .build());
    public static final DeferredHolder<IngredientType<?>, IngredientType<EmptyCondenserIngredient>>
            EMPTY_CONDENSER_INGREDIENT =
                    INGREDIENTS.register("empty_condenser", () -> new IngredientType<>(EmptyCondenserIngredient.CODEC));

    private AntimatterFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        INGREDIENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), AntimatterCondenserBlockEntity::getItemHandler);
    }
}
