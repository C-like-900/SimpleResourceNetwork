package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for the Redstone Beacon block, block entity, menu, and network payloads. */
public final class RedstoneFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<RedstoneBeaconBlock> BLOCK =
            BLOCKS.registerBlock(
                    "redstone_beacon",
                    RedstoneBeaconBlock::new,
                    properties ->
                            properties
                                    .strength(2.5f)
                                    .sound(SoundType.METAL)
                                    .pushReaction(PushReaction.BLOCK)
                                    .noOcclusion()
                                    .lightLevel(state -> state.getValue(RedstoneBeaconBlock.POWERED) ? 7 : 0));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedstoneBeaconBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "redstone_beacon",
                    () -> new BlockEntityType<>(RedstoneBeaconBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<RedstoneBeaconMenu>> MENU =
            MENUS.register("redstone_beacon", () -> IMenuTypeExtension.create(RedstoneBeaconMenu::new));

    private RedstoneFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                RedstoneBeaconActionPayload.TYPE,
                RedstoneBeaconActionPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer serverPlayer
                                            && serverPlayer.containerMenu instanceof RedstoneBeaconMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(serverPlayer)) {
                                        menu.handleAction(payload, serverPlayer);
                                    }
                                }));
        registrar.playToClient(
                RedstoneBeaconStatePayload.TYPE,
                RedstoneBeaconStatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof RedstoneBeaconMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receive(payload);
                                    }
                                }));
    }
}
