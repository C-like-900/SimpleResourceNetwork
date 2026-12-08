package io.github.c_like_900.simpleresourcenetwork.essence;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for SourceVessel (Сосуд истока) and SoulPhylactery (Филактерия). */
public final class EssenceFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<SourceVesselBlock> SOURCE_BLOCK =
            BLOCKS.registerBlock(
                    "source_vessel",
                    SourceVesselBlock::new,
                    properties ->
                            properties
                                    .strength(3.5f)
                                    .sound(SoundType.AMETHYST)
                                    .noOcclusion()
                                    .lightLevel(
                                            state -> {
                                                int lvl = state.getValue(SourceVesselBlock.FILL_LEVEL);
                                                return lvl > 0 ? 5 + lvl * 2 : 0;
                                            }));
    public static final DeferredItem<BlockItem> SOURCE_ITEM =
            ITEMS.registerItem(
                    "source_vessel",
                    properties ->
                            new SourceVesselBlockItem(SOURCE_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SourceVesselBlockEntity>>
            SOURCE_BLOCK_ENTITY =
                    ENTITIES.register(
                            "source_vessel",
                            () -> new BlockEntityType<>(SourceVesselBlockEntity::new, Set.of(SOURCE_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<SourceVesselMenu>> SOURCE_MENU =
            MENUS.register("source_vessel", () -> IMenuTypeExtension.create(SourceVesselMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SourceVesselData>> SOURCE_DATA =
            COMPONENTS.register(
                    "source_vessel_data",
                    () ->
                            DataComponentType.<SourceVesselData>builder()
                                    .persistent(SourceVesselData.CODEC)
                                    .networkSynchronized(SourceVesselData.STREAM_CODEC)
                                    .build());

    public static final DeferredBlock<SoulPhylacteryBlock> SOUL_BLOCK =
            BLOCKS.registerBlock(
                    "soul_phylactery",
                    SoulPhylacteryBlock::new,
                    properties ->
                            properties
                                    .strength(3.5f)
                                    .sound(SoundType.LANTERN)
                                    .noOcclusion()
                                    .lightLevel(
                                            state -> {
                                                int lvl = state.getValue(SoulPhylacteryBlock.FILL_LEVEL);
                                                return lvl > 0 ? 5 + lvl * 2 : 0;
                                            }));
    public static final DeferredItem<BlockItem> SOUL_ITEM =
            ITEMS.registerItem(
                    "soul_phylactery",
                    properties ->
                            new SoulPhylacteryBlockItem(SOUL_BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SoulPhylacteryBlockEntity>>
            SOUL_BLOCK_ENTITY =
                    ENTITIES.register(
                            "soul_phylactery",
                            () -> new BlockEntityType<>(SoulPhylacteryBlockEntity::new, Set.of(SOUL_BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<SoulPhylacteryMenu>> SOUL_MENU =
            MENUS.register("soul_phylactery", () -> IMenuTypeExtension.create(SoulPhylacteryMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SoulPhylacteryData>> SOUL_DATA =
            COMPONENTS.register(
                    "soul_phylactery_data",
                    () ->
                            DataComponentType.<SoulPhylacteryData>builder()
                                    .persistent(SoulPhylacteryData.CODEC)
                                    .networkSynchronized(SoulPhylacteryData.STREAM_CODEC)
                                    .build());

    private EssenceFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(SoulPhylacteryBlockEntity::onLivingDeath);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                SourceVesselSnapshotPayload.TYPE,
                SourceVesselSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof SourceVesselMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
        registrar.playToClient(
                SoulPhylacterySnapshotPayload.TYPE,
                SoulPhylacterySnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof SoulPhylacteryMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
    }
}
