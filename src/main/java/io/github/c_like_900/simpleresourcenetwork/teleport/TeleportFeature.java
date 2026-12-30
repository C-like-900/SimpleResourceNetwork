package io.github.c_like_900.simpleresourcenetwork.teleport;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for Stage VII — 1:1 Quantum Pads ({@code quantum_pad}) &amp; FE Return Teleporter. */
public final class TeleportFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<QuantumPadBlock> PAD_BLOCK =
            BLOCKS.registerBlock(
                    "quantum_pad",
                    QuantumPadBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .noOcclusion()
                                    .lightLevel(s -> s.getValue(QuantumPadBlock.ACTIVE) ? 9 : 2));

    public static final DeferredItem<BlockItem> PAD_ITEM =
            ITEMS.registerItem(
                    "quantum_pad", props -> new BlockItem(PAD_BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredItem<ReturnTeleporterItem> RETURN_ITEM =
            ITEMS.registerItem("return_teleporter", ReturnTeleporterItem::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<QuantumPadBlockEntity>> PAD_ENTITY =
            ENTITIES.register(
                    "quantum_pad", () -> new BlockEntityType<>(QuantumPadBlockEntity::new, Set.of(PAD_BLOCK.get())));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ReturnTeleporterData>> RETURN_DATA =
            COMPONENTS.register(
                    "return_teleporter_data",
                    () ->
                            DataComponentType.<ReturnTeleporterData>builder()
                                    .persistent(ReturnTeleporterData.CODEC)
                                    .networkSynchronized(ReturnTeleporterData.STREAM_CODEC)
                                    .build());

    private TeleportFeature() {}

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        ENTITIES.register(modEventBus);
        COMPONENTS.register(modEventBus);
    }
}
