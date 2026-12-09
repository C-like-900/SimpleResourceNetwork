package io.github.c_like_900.simpleresourcenetwork.fluid;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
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

/** Common registration for FluidDrawer (Резервуар) and FluidVault (Гидрохранилище). */
public final class FluidFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<FluidDrawerBlock> DRAWER_BLOCK =
            BLOCKS.registerBlock(
                    "fluid_drawer",
                    FluidDrawerBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> DRAWER_ITEM =
            ITEMS.registerItem(
                    "fluid_drawer",
                    properties -> new FluidDrawerBlockItem(DRAWER_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidDrawerBlockEntity>>
            DRAWER_BLOCK_ENTITY =
                    ENTITIES.register(
                            "fluid_drawer",
                            () -> new BlockEntityType<>(FluidDrawerBlockEntity::new, Set.of(DRAWER_BLOCK.get())));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FluidDrawerData>> DRAWER_DATA =
            COMPONENTS.register(
                    "fluid_drawer_data",
                    () ->
                            DataComponentType.<FluidDrawerData>builder()
                                    .persistent(FluidDrawerData.CODEC)
                                    .networkSynchronized(FluidDrawerData.STREAM_CODEC)
                                    .build());

    public static final DeferredBlock<FluidVaultBlock> VAULT_BLOCK =
            BLOCKS.registerBlock(
                    "fluid_vault",
                    FluidVaultBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> VAULT_ITEM =
            ITEMS.registerItem(
                    "fluid_vault",
                    properties -> new FluidVaultBlockItem(VAULT_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidVaultBlockEntity>> VAULT_BLOCK_ENTITY =
            ENTITIES.register(
                    "fluid_vault", () -> new BlockEntityType<>(FluidVaultBlockEntity::new, Set.of(VAULT_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<FluidVaultMenu>> VAULT_MENU =
            MENUS.register("fluid_vault", () -> IMenuTypeExtension.create(FluidVaultMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FluidVaultData>> VAULT_DATA =
            COMPONENTS.register(
                    "fluid_vault_data",
                    () ->
                            DataComponentType.<FluidVaultData>builder()
                                    .persistent(FluidVaultData.CODEC)
                                    .networkSynchronized(FluidVaultData.STREAM_CODEC)
                                    .build());

    private FluidFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, DRAWER_BLOCK_ENTITY.get(), FluidDrawerBlockEntity::getFluidHandler);
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, VAULT_BLOCK_ENTITY.get(), FluidVaultBlockEntity::getFluidHandler);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                FluidVaultSnapshotPayload.TYPE,
                FluidVaultSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof FluidVaultMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
        registrar.playToServer(
                FluidVaultClickPayload.TYPE,
                FluidVaultClickPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof FluidVaultMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.handleCellClick(player, payload.cell(), payload.button(), payload.shift());
                                    }
                                }));
    }
}
