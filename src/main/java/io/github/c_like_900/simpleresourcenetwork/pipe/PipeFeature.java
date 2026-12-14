package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for all 8 logistic pipe blocks, the SRN Wrench tool, shared BlockEntity, menu, and payloads. */
public final class PipeFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<LogisticPipeBlock> ITEM_PIPE = registerPipeBlock(PipeType.ITEM);
    public static final DeferredBlock<LogisticPipeBlock> FLUID_PIPE = registerPipeBlock(PipeType.FLUID);
    public static final DeferredBlock<LogisticPipeBlock> ENERGY_PIPE = registerPipeBlock(PipeType.ENERGY);
    public static final DeferredBlock<LogisticPipeBlock> GAS_PIPE = registerPipeBlock(PipeType.GAS);
    public static final DeferredBlock<LogisticPipeBlock> XP_PIPE = registerPipeBlock(PipeType.EXPERIENCE);
    public static final DeferredBlock<LogisticPipeBlock> SOURCE_PIPE = registerPipeBlock(PipeType.SOURCE);
    public static final DeferredBlock<LogisticPipeBlock> SOUL_PIPE = registerPipeBlock(PipeType.SOUL);
    public static final DeferredBlock<LogisticPipeBlock> UNIVERSAL_PIPE = registerPipeBlock(PipeType.UNIVERSAL);

    public static final DeferredItem<BlockItem> ITEM_PIPE_ITEM = registerPipeItem(PipeType.ITEM, ITEM_PIPE);
    public static final DeferredItem<BlockItem> FLUID_PIPE_ITEM = registerPipeItem(PipeType.FLUID, FLUID_PIPE);
    public static final DeferredItem<BlockItem> ENERGY_PIPE_ITEM = registerPipeItem(PipeType.ENERGY, ENERGY_PIPE);
    public static final DeferredItem<BlockItem> GAS_PIPE_ITEM = registerPipeItem(PipeType.GAS, GAS_PIPE);
    public static final DeferredItem<BlockItem> XP_PIPE_ITEM = registerPipeItem(PipeType.EXPERIENCE, XP_PIPE);
    public static final DeferredItem<BlockItem> SOURCE_PIPE_ITEM = registerPipeItem(PipeType.SOURCE, SOURCE_PIPE);
    public static final DeferredItem<BlockItem> SOUL_PIPE_ITEM = registerPipeItem(PipeType.SOUL, SOUL_PIPE);
    public static final DeferredItem<BlockItem> UNIVERSAL_ITEM = registerPipeItem(PipeType.UNIVERSAL, UNIVERSAL_PIPE);

    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.registerItem("srn_wrench", WrenchItem::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LogisticPipeBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "logistic_pipe",
                    () ->
                            new BlockEntityType<>(
                                    LogisticPipeBlockEntity::new,
                                    Set.of(
                                            ITEM_PIPE.get(),
                                            FLUID_PIPE.get(),
                                            ENERGY_PIPE.get(),
                                            GAS_PIPE.get(),
                                            XP_PIPE.get(),
                                            SOURCE_PIPE.get(),
                                            SOUL_PIPE.get(),
                                            UNIVERSAL_PIPE.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<PipeEndpointMenu>> ENDPOINT_MENU =
            MENUS.register("pipe_endpoint", () -> IMenuTypeExtension.create(PipeEndpointMenu::new));

    private PipeFeature() {}

    private static DeferredBlock<LogisticPipeBlock> registerPipeBlock(PipeType type) {
        return BLOCKS.registerBlock(
                type.blockId(),
                props -> new LogisticPipeBlock(type, props),
                props -> props.strength(1.5f).sound(SoundType.METAL).noOcclusion());
    }

    private static DeferredItem<BlockItem> registerPipeItem(PipeType type, DeferredBlock<LogisticPipeBlock> block) {
        return ITEMS.registerItem(
                type.blockId(), props -> new BlockItem(block.get(), props.useBlockDescriptionPrefix()));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                PipeEndpointSnapshotPayload.TYPE,
                PipeEndpointSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof PipeEndpointMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
        registrar.playToServer(
                PipeEndpointUpdatePayload.TYPE,
                PipeEndpointUpdatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof PipeEndpointMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.handleUpdate(player, payload);
                                    }
                                }));
        registrar.playToServer(
                PipeOpenConfigPayload.TYPE,
                PipeOpenConfigPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player) {
                                        WrenchItem.tryOpenPipeEndpointMenu(player, payload.pos(), payload.face());
                                    }
                                }));
    }
}
