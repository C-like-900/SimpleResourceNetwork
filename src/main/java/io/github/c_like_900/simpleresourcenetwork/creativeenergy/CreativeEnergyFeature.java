package io.github.c_like_900.simpleresourcenetwork.creativeenergy;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** A recipe-free creative testing tool with no dependency on network membership. */
public final class CreativeEnergyFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<CreativeEnergySourceBlock> BLOCK =
            BLOCKS.registerBlock(
                    "creative_energy_source",
                    CreativeEnergySourceBlock::new,
                    properties ->
                            properties.strength(1.0f).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 12));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem("creative_energy_source", BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreativeEnergySourceBlockEntity>>
            BLOCK_ENTITY =
                    ENTITIES.register(
                            "creative_energy_source",
                            () -> new BlockEntityType<>(CreativeEnergySourceBlockEntity::new, Set.of(BLOCK.get())));

    private CreativeEnergyFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK, BLOCK_ENTITY.get(), (source, side) -> source.getEnergyHandler());
    }
}
