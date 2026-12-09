package io.github.c_like_900.simpleresourcenetwork.gas;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for GasDrawer (Газобаллон) and GasVault (Газохранилище) for Mekanism gases. */
public final class GasFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<GasDrawerBlock> DRAWER_BLOCK =
            BLOCKS.registerBlock(
                    "gas_drawer",
                    GasDrawerBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> DRAWER_ITEM =
            ITEMS.registerItem(
                    "gas_drawer",
                    properties -> new GasDrawerBlockItem(DRAWER_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasDrawerBlockEntity>> DRAWER_BLOCK_ENTITY =
            ENTITIES.register(
                    "gas_drawer", () -> new BlockEntityType<>(GasDrawerBlockEntity::new, Set.of(DRAWER_BLOCK.get())));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GasDrawerData>> DRAWER_DATA =
            COMPONENTS.register(
                    "gas_drawer_data",
                    () ->
                            DataComponentType.<GasDrawerData>builder()
                                    .persistent(GasDrawerData.CODEC)
                                    .networkSynchronized(GasDrawerData.STREAM_CODEC)
                                    .build());

    public static final DeferredBlock<GasVaultBlock> VAULT_BLOCK =
            BLOCKS.registerBlock(
                    "gas_vault",
                    GasVaultBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> VAULT_ITEM =
            ITEMS.registerItem(
                    "gas_vault",
                    properties -> new GasVaultBlockItem(VAULT_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasVaultBlockEntity>> VAULT_BLOCK_ENTITY =
            ENTITIES.register(
                    "gas_vault", () -> new BlockEntityType<>(GasVaultBlockEntity::new, Set.of(VAULT_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<GasVaultMenu>> VAULT_MENU =
            MENUS.register("gas_vault", () -> IMenuTypeExtension.create(GasVaultMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GasVaultData>> VAULT_DATA =
            COMPONENTS.register(
                    "gas_vault_data",
                    () ->
                            DataComponentType.<GasVaultData>builder()
                                    .persistent(GasVaultData.CODEC)
                                    .networkSynchronized(GasVaultData.STREAM_CODEC)
                                    .build());

    private GasFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        MekanismChemicalBridge.registerBlockCapability(event, DRAWER_BLOCK_ENTITY.get());
        MekanismChemicalBridge.registerBlockCapability(event, VAULT_BLOCK_ENTITY.get());
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                GasVaultSnapshotPayload.TYPE,
                GasVaultSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof GasVaultMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
        registrar.playToServer(
                GasVaultClickPayload.TYPE,
                GasVaultClickPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof GasVaultMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.handleCellClick(player, payload.cell(), payload.button(), payload.shift());
                                    }
                                }));
    }
}
