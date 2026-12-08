package io.github.c_like_900.simpleresourcenetwork.experience;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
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

/** Common registration for XpObelisk (Обелиск опыта). */
public final class XpObeliskFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<XpObeliskBlock> BLOCK =
            BLOCKS.registerBlock(
                    "xp_obelisk",
                    XpObeliskBlock::new,
                    properties -> properties.strength(3.5f).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 7));
    public static final DeferredItem<BlockItem> ITEM =
            ITEMS.registerItem(
                    "xp_obelisk",
                    properties -> new XpObeliskBlockItem(BLOCK.get(), properties.useBlockDescriptionPrefix()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<XpObeliskBlockEntity>> BLOCK_ENTITY =
            ENTITIES.register(
                    "xp_obelisk", () -> new BlockEntityType<>(XpObeliskBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<XpObeliskMenu>> MENU =
            MENUS.register("xp_obelisk", () -> IMenuTypeExtension.create(XpObeliskMenu::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<XpObeliskData>> DATA =
            COMPONENTS.register(
                    "xp_obelisk_data",
                    () ->
                            DataComponentType.<XpObeliskData>builder()
                                    .persistent(XpObeliskData.CODEC)
                                    .networkSynchronized(XpObeliskData.STREAM_CODEC)
                                    .build());

    private XpObeliskFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(
                XpObeliskSnapshotPayload.TYPE,
                XpObeliskSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() != null
                                            && context.player().containerMenu instanceof XpObeliskMenu menu) {
                                        menu.applySnapshot(payload);
                                    }
                                }));
    }
}
