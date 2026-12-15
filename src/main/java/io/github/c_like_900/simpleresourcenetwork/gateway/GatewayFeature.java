package io.github.c_like_900.simpleresourcenetwork.gateway;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Registers the Network Gateway block, item, block entity, and item capability. */
public final class GatewayFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<NetworkGatewayBlock> BLOCK =
            BLOCKS.registerBlock(
                    "network_gateway",
                    NetworkGatewayBlock::new,
                    properties -> properties.strength(3.0f).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NetworkGatewayBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "network_gateway",
                    () -> new BlockEntityType<>(NetworkGatewayBlockEntity::new, Set.of(BLOCK.get())));

    private GatewayFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), NetworkGatewayBlockEntity::getItemHandler);
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, BLOCK_ENTITY.get(), NetworkGatewayBlockEntity::getFluidHandler);
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), NetworkGatewayBlockEntity::getEnergyHandler);
        io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge.registerBlockCapability(
                event, BLOCK_ENTITY.get(), NetworkGatewayBlockEntity::getChemicalHandler);
    }
}
