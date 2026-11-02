package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;

import java.util.Set;

/** Kept separate so common initialization does not load any client renderer classes. */
public final class MonitorFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    public static final DeferredBlock<MonitorBlock> BLOCK =
            BLOCKS.registerBlock("monitor", MonitorBlock::new, p -> p.strength(2.5f).sound(SoundType.METAL));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MonitorBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register("monitor", () -> new BlockEntityType<>(MonitorBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<MonitorMenu>> MENU =
            MENUS.register("monitor", () -> IMenuTypeExtension.create(MonitorMenu::new));

    private MonitorFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("7");
        registrar.playToServer(
                MonitorSettingsPayload.TYPE,
                MonitorSettingsPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof MonitorMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.apply(payload, context.player());
                                    }
                                }));
        registrar.playToClient(
                MonitorMenuStatePayload.TYPE,
                MonitorMenuStatePayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof MonitorMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receive(payload);
                                    }
                                }));
    }
}
