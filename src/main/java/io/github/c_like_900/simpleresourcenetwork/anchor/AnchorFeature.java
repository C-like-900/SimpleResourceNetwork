package io.github.c_like_900.simpleresourcenetwork.anchor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;
import java.util.function.Consumer;

/** Common registration for the Network Anchor block, entity, menu, chunk ticket controller, and payloads. */
public final class AnchorFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<NetworkAnchorBlock> BLOCK =
            BLOCKS.registerBlock(
                    "network_anchor",
                    NetworkAnchorBlock::new,
                    properties ->
                            properties
                                    .strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .pushReaction(PushReaction.BLOCK)
                                    .noOcclusion()
                                    .lightLevel(state -> state.getValue(NetworkAnchorBlock.LIT) ? 7 : 0));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NetworkAnchorBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "network_anchor", () -> new BlockEntityType<>(NetworkAnchorBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<NetworkAnchorMenu>> MENU =
            MENUS.register("network_anchor", () -> IMenuTypeExtension.create(NetworkAnchorMenu::new));

    public static final TicketController TICKET_CONTROLLER =
            new TicketController(
                    Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "network_anchor"),
                    AnchorChunkLoader::validateTickets);

    /** Hook populated on the client so common payload dispatch never references client-only classes. */
    public static volatile Consumer<AnchorOverlaySyncPayload> overlayClientHandler = payload -> {};

    private AnchorFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerTicketControllers(RegisterTicketControllersEvent event) {
        event.register(TICKET_CONTROLLER);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                AnchorStatePayload.TYPE,
                AnchorStatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof NetworkAnchorMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receive(payload);
                                    }
                                }));
        registrar.playToServer(
                AnchorToggleOverlayPayload.TYPE,
                AnchorToggleOverlayPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer serverPlayer
                                            && serverPlayer.containerMenu instanceof NetworkAnchorMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(serverPlayer)) {
                                        menu.handleToggleOverlay(payload, serverPlayer);
                                    }
                                }));
        registrar.playToClient(
                AnchorOverlaySyncPayload.TYPE,
                AnchorOverlaySyncPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> overlayClientHandler.accept(payload)));
    }
}
