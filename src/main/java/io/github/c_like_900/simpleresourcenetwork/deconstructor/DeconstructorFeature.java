package io.github.c_like_900.simpleresourcenetwork.deconstructor;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** Common registration for the Quantum Deconstructor block, item, block entity, menu, capability, tag, and payloads. */
public final class DeconstructorFeature {
    public static final TagKey<Item> NON_DECONSTRUCTABLE =
            TagKey.create(
                    Registries.ITEM,
                    Identifier.fromNamespaceAndPath(SimpleResourceNetwork.MODID, "non_deconstructable"));

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<QuantumDeconstructorBlock> BLOCK =
            BLOCKS.registerBlock(
                    "quantum_deconstructor",
                    QuantumDeconstructorBlock::new,
                    properties ->
                            properties
                                    .strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .lightLevel(state -> state.getValue(QuantumDeconstructorBlock.ACTIVE) ? 8 : 0));
    public static final DeferredItem<BlockItem> ITEM = ITEMS.registerSimpleBlockItem(BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<QuantumDeconstructorBlockEntity>>
            BLOCK_ENTITY =
                    ENTITIES.register(
                            "quantum_deconstructor",
                            () -> new BlockEntityType<>(QuantumDeconstructorBlockEntity::new, Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<QuantumDeconstructorMenu>> MENU =
            MENUS.register("quantum_deconstructor", () -> IMenuTypeExtension.create(QuantumDeconstructorMenu::new));

    private DeconstructorFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Item.BLOCK, BLOCK_ENTITY.get(), QuantumDeconstructorBlockEntity::getItemHandler);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(
                DeconstructorActionPayload.TYPE,
                DeconstructorActionPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer serverPlayer
                                            && serverPlayer.containerMenu instanceof QuantumDeconstructorMenu menu
                                            && menu.containerId == payload.containerId()
                                            && menu.stillValid(serverPlayer)
                                            && menu.getBlockPos().equals(payload.pos())
                                            && serverPlayer.level().isLoaded(payload.pos())
                                            && serverPlayer.level().getBlockEntity(payload.pos())
                                                    instanceof QuantumDeconstructorBlockEntity deconstructor) {
                                        deconstructor.togglePaused();
                                    }
                                }));
    }
}
