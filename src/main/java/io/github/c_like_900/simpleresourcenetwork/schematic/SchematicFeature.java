package io.github.c_like_900.simpleresourcenetwork.schematic;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/**
 * Common registration for the Holographic Blueprint &amp; Matter Projector system:
 *
 * <ul>
 *   <li>Block: {@code matter_projector} (Проектор материи)
 *   <li>Items: {@code blueprint_scanner} (Сканер чертежей), {@code blank_blueprint} (Пустой чертёж), {@code blueprint}
 *       (Чертёж)
 *   <li>Data Components, BlockEntity, Menu, Left-Click scanner intercept, and chunked `.nbt` payloads
 * </ul>
 */
public final class SchematicFeature {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SimpleResourceNetwork.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SimpleResourceNetwork.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, SimpleResourceNetwork.MODID);

    public static final DeferredBlock<MatterProjectorBlock> PROJECTOR_BLOCK =
            BLOCKS.registerBlock(
                    "matter_projector",
                    MatterProjectorBlock::new,
                    props ->
                            props.strength(3.5f)
                                    .sound(SoundType.METAL)
                                    .noOcclusion()
                                    .lightLevel(s -> s.getValue(MatterProjectorBlock.ACTIVE) ? 10 : 3));

    public static final DeferredItem<BlockItem> PROJECTOR_ITEM =
            ITEMS.registerItem(
                    "matter_projector",
                    props -> new BlockItem(PROJECTOR_BLOCK.get(), props.useBlockDescriptionPrefix()));

    public static final DeferredItem<BlueprintScannerItem> BLUEPRINT_SCANNER =
            ITEMS.registerItem("blueprint_scanner", BlueprintScannerItem::new);

    public static final DeferredItem<BlueprintItem> BLANK_BLUEPRINT =
            ITEMS.registerItem("blank_blueprint", props -> new BlueprintItem(false, props));

    public static final DeferredItem<BlueprintItem> BLUEPRINT =
            ITEMS.registerItem("blueprint", props -> new BlueprintItem(true, props));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MatterProjectorBlockEntity>>
            PROJECTOR_ENTITY =
                    ENTITIES.register(
                            "matter_projector",
                            () ->
                                    new BlockEntityType<>(
                                            MatterProjectorBlockEntity::new, Set.of(PROJECTOR_BLOCK.get())));

    public static final DeferredHolder<MenuType<?>, MenuType<MatterProjectorMenu>> PROJECTOR_MENU =
            MENUS.register("matter_projector", () -> IMenuTypeExtension.create(MatterProjectorMenu::new));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlueprintData>> BLUEPRINT_DATA =
            COMPONENTS.register(
                    "blueprint_data",
                    () ->
                            DataComponentType.<BlueprintData>builder()
                                    .persistent(BlueprintData.CODEC)
                                    .networkSynchronized(BlueprintData.STREAM_CODEC)
                                    .build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ScannerSelectionData>> SCANNER_DATA =
            COMPONENTS.register(
                    "scanner_selection",
                    () ->
                            DataComponentType.<ScannerSelectionData>builder()
                                    .persistent(ScannerSelectionData.CODEC)
                                    .networkSynchronized(ScannerSelectionData.STREAM_CODEC)
                                    .build());

    private SchematicFeature() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(SchematicFeature::onLeftClickBlock);
    }

    /** Left-clicking a block with Blueprint Scanner sets Point 1 without ever breaking the block. */
    private static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(BLUEPRINT_SCANNER.get())) {
            return;
        }
        event.setCanceled(true);
        if (!event.getLevel().isClientSide() && event.getEntity() != null) {
            BlueprintScannerItem.setCorner(event.getEntity(), stack, event.getPos(), true);
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");

        registrar.playToServer(
                SchematicPayloads.ScannerActionPayload.TYPE,
                SchematicPayloads.ScannerActionPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp) {
                                        BlueprintScannerItem.handleServerAction(sp, payload);
                                    }
                                }));

        registrar.playToServer(
                SchematicPayloads.ScannerCaptureRequestPayload.TYPE,
                SchematicPayloads.ScannerCaptureRequestPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp) {
                                        SchematicTransferManager.handleCaptureRequest(sp, payload);
                                    }
                                }));

        registrar.playToServer(
                SchematicPayloads.SchematicUploadChunkPayload.TYPE,
                SchematicPayloads.SchematicUploadChunkPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp) {
                                        SchematicTransferManager.handleUploadChunk(sp, payload);
                                    }
                                }));

        registrar.playToClient(
                SchematicPayloads.SchematicUploadAckPayload.TYPE,
                SchematicPayloads.SchematicUploadAckPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> SchematicClientBridge.onUploadAck(payload)));

        registrar.playToServer(
                SchematicPayloads.SchematicRequestBytesPayload.TYPE,
                SchematicPayloads.SchematicRequestBytesPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp) {
                                        SchematicTransferManager.handleRequestBytes(sp, payload);
                                    }
                                }));

        registrar.playToClient(
                SchematicPayloads.SchematicDownloadChunkPayload.TYPE,
                SchematicPayloads.SchematicDownloadChunkPayload.STREAM_CODEC,
                (payload, ctx) -> ctx.enqueueWork(() -> SchematicClientBridge.onDownloadChunk(payload)));

        registrar.playToServer(
                SchematicPayloads.BlueprintUpdatePayload.TYPE,
                SchematicPayloads.BlueprintUpdatePayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp) {
                                        BlueprintItem.handleServerUpdate(sp, payload);
                                    }
                                }));

        registrar.playToClient(
                MatterProjectorPayloads.ProjectorSnapshotPayload.TYPE,
                MatterProjectorPayloads.ProjectorSnapshotPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() != null
                                            && ctx.player().containerMenu instanceof MatterProjectorMenu menu) {
                                        menu.applyClientSnapshot(payload);
                                    }
                                }));

        registrar.playToServer(
                MatterProjectorPayloads.ProjectorActionPayload.TYPE,
                MatterProjectorPayloads.ProjectorActionPayload.STREAM_CODEC,
                (payload, ctx) ->
                        ctx.enqueueWork(
                                () -> {
                                    if (ctx.player() instanceof ServerPlayer sp
                                            && sp.containerMenu instanceof MatterProjectorMenu menu) {
                                        menu.handleAction(sp, payload);
                                    }
                                }));
    }
}
