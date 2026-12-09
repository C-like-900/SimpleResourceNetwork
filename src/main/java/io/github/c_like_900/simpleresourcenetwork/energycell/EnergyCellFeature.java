package io.github.c_like_900.simpleresourcenetwork.energycell;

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
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for EnergyCell (Энергоячейка). */
public final class EnergyCellFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<EnergyCellBlock> BLOCK =
            BLOCKS.registerBlock(
                    "energy_cell",
                    EnergyCellBlock::new,
                    properties ->
                            properties
                                    .strength(4.0f)
                                    .sound(SoundType.METAL)
                                    .noOcclusion()
                                    .lightLevel(state -> state.getValue(EnergyCellBlock.FILL_LEVEL) > 0 ? 5 : 0));
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "energy_cell",
                    properties -> new EnergyCellBlockItem(BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyCellBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "energy_cell", () -> new BlockEntityType<>(EnergyCellBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<EnergyCellMenu>> MENU =
            MENUS.register("energy_cell", () -> IMenuTypeExtension.create(EnergyCellMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<EnergyCellData>> DATA =
            COMPONENTS.register(
                    "energy_cell_data",
                    () ->
                            DataComponentType.<EnergyCellData>builder()
                                    .persistent(EnergyCellData.CODEC)
                                    .networkSynchronized(EnergyCellData.STREAM_CODEC)
                                    .build());

    private EnergyCellFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), EnergyCellBlockEntity::getEnergyHandler);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                EnergyCellSnapshotPayload.TYPE,
                EnergyCellSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof EnergyCellMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
    }
}
