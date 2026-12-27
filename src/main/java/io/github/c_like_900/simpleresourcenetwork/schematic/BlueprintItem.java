package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Unified Blueprint item (Пустой чертёж / Чертёж).
 *
 * <ul>
 *   <li><b>Пустой чертёж (Blank):</b> LMB on block sets Point 1 (without breaking it); RMB on block sets Point 2;
 *       Ctrl+Scroll pushes/pulls the aimed face; RMB in air or Shift+RMB opens the unified Blueprint Studio (save the
 *       selected world region straight into this Blueprint &amp; local `.nbt`, OR load any existing `.nbt`).
 *   <li><b>Чертёж (Written):</b> RMB on block anchors/moves the 3D hologram; RMB in air or Shift+RMB opens the clean
 *       tabbed Placement &amp; 3D-Tiling screen; Ctrl+Scroll extends/shrinks 3-axis tiling; Alt+Scroll nudges anchor.
 * </ul>
 */
public final class BlueprintItem extends Item {
    private final boolean written;

    public BlueprintItem(boolean written, Properties properties) {
        super(written ? properties.stacksTo(1) : properties.stacksTo(16));
        this.written = written;
    }

    public boolean isWritten() {
        return written;
    }

    public static BlueprintData getData(ItemStack stack) {
        return stack.getOrDefault(SchematicFeature.BLUEPRINT_DATA.get(), BlueprintData.EMPTY);
    }

    public static void setData(ItemStack stack, BlueprintData data) {
        stack.set(SchematicFeature.BLUEPRINT_DATA.get(), data == null ? BlueprintData.EMPTY : data);
    }

    public static ScannerSelectionData getSelection(ItemStack stack) {
        return stack.getOrDefault(SchematicFeature.SCANNER_DATA.get(), ScannerSelectionData.EMPTY);
    }

    public static void setSelection(ItemStack stack, ScannerSelectionData data) {
        if (data == null || (!data.hasPos1() && !data.hasPos2())) {
            stack.remove(SchematicFeature.SCANNER_DATA.get());
        } else {
            stack.set(SchematicFeature.SCANNER_DATA.get(), data);
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return written && getData(stack).hasSchematic();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        Level level = context.getLevel();

        if (!written) {
            if (player.isShiftKeyDown()) {
                if (level.isClientSide()) {
                    SchematicClientBridge.openBlankBlueprintScreen(getSelection(stack));
                }
                return InteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                setSelectionCorner(player, stack, context.getClickedPos(), false);
            }
            return InteractionResult.SUCCESS;
        }

        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            if (level.isClientSide()) {
                SchematicClientBridge.openBlankBlueprintScreen(ScannerSelectionData.EMPTY);
            }
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown()) {
            if (level.isClientSide()) {
                SchematicClientBridge.openBlueprintConfigScreen(data);
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            BlockPos anchor = context.getClickedPos().relative(context.getClickedFace());
            BlueprintData updated = data.withPlacement(anchor, true);
            setData(stack, updated);
            level.playSound(null, anchor, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.55f, 1.2f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!written) {
            if (level.isClientSide()) {
                SchematicClientBridge.openBlankBlueprintScreen(getSelection(stack));
            }
            return InteractionResult.SUCCESS;
        }
        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            if (level.isClientSide()) {
                SchematicClientBridge.openBlankBlueprintScreen(ScannerSelectionData.EMPTY);
            }
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide()) {
            SchematicClientBridge.openBlueprintConfigScreen(data);
        }
        return InteractionResult.SUCCESS;
    }

    public static void setSelectionCorner(Player player, ItemStack stack, BlockPos pos, boolean isFirst) {
        String dimKey = player.level().dimension().identifier().toString();
        ScannerSelectionData cur = getSelection(stack);
        if (!cur.dimension().isEmpty() && !cur.dimension().equals(dimKey)) {
            cur = ScannerSelectionData.EMPTY;
        }
        ScannerSelectionData next =
                isFirst
                        ? new ScannerSelectionData(true, pos, cur.hasPos2(), cur.pos2(), dimKey, cur.captureFluids())
                        : new ScannerSelectionData(cur.hasPos1(), cur.pos1(), true, pos, dimKey, cur.captureFluids());
        setSelection(stack, next);
        player.level()
                .playSound(
                        null,
                        pos,
                        isFirst ? SoundEvents.NOTE_BLOCK_CHIME.value() : SoundEvents.NOTE_BLOCK_BELL.value(),
                        SoundSource.PLAYERS,
                        0.45f,
                        isFirst ? 1.15f : 1.35f);
        if (player instanceof ServerPlayer sp) {
            sp.inventoryMenu.broadcastChanges();
        }
    }

    public static void handleServerScannerAction(ServerPlayer player, SchematicPayloads.ScannerActionPayload payload) {
        ItemStack stack = findHeldBlank(player);
        if (stack.isEmpty()) {
            return;
        }
        switch (payload.action()) {
            case SchematicPayloads.ScannerActionPayload.ACTION_SET_POS1 ->
                    setSelectionCorner(player, stack, payload.pos(), true);
            case SchematicPayloads.ScannerActionPayload.ACTION_SET_POS2 ->
                    setSelectionCorner(player, stack, payload.pos(), false);
            case SchematicPayloads.ScannerActionPayload.ACTION_NUDGE_FACE -> {
                ScannerSelectionData cur = getSelection(stack);
                int ord = Math.clamp(payload.faceOrdinal(), 0, Direction.values().length - 1);
                int delta = Math.clamp(payload.delta(), -8, 8);
                ScannerSelectionData next = cur.nudgeFace(Direction.values()[ord], delta);
                setSelection(stack, next);
                player.inventoryMenu.broadcastChanges();
            }
            case SchematicPayloads.ScannerActionPayload.ACTION_CLEAR -> {
                setSelection(stack, ScannerSelectionData.EMPTY);
                player.inventoryMenu.broadcastChanges();
            }
            case SchematicPayloads.ScannerActionPayload.ACTION_TOGGLE_FLUIDS -> {
                ScannerSelectionData cur = getSelection(stack);
                setSelection(
                        stack,
                        new ScannerSelectionData(
                                cur.hasPos1(), cur.pos1(), cur.hasPos2(), cur.pos2(), cur.dimension(), payload.flag()));
                player.inventoryMenu.broadcastChanges();
            }
            default -> {}
        }
    }

    public static void handleServerUpdate(ServerPlayer player, SchematicPayloads.BlueprintUpdatePayload payload) {
        if (player == null || payload == null || payload.data() == null) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!held.is(SchematicFeature.BLUEPRINT.get())) {
            held = player.getOffhandItem();
            if (!held.is(SchematicFeature.BLUEPRINT.get())) {
                return;
            }
        }
        BlueprintData current = getData(held);
        BlueprintData req = payload.data();
        if (!current.hasSchematic() || !current.contentHash().equals(req.contentHash())) {
            return;
        }
        BlueprintData sanitized =
                new BlueprintData(
                        current.schematicName(),
                        current.contentHash(),
                        current.sizeX(),
                        current.sizeY(),
                        current.sizeZ(),
                        current.blockCount(),
                        req.placed(),
                        req.anchorPos(),
                        req.transform(),
                        req.sliceY());
        setData(held, sanitized);
        player.inventoryMenu.broadcastChanges();
    }

    public static ItemStack findHeldBlank(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
            return off;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        if (!written) {
            ScannerSelectionData sel = getSelection(stack);
            if (sel.isComplete()) {
                tooltipAdder.accept(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "Выделена область: %d×%d×%d (%,d бл.)",
                                                sel.sizeX(),
                                                sel.sizeY(),
                                                sel.sizeZ(),
                                                sel.volume()))
                                .withStyle(sel.fitsCaptureLimits() ? ChatFormatting.AQUA : ChatFormatting.RED));
                tooltipAdder.accept(
                        Component.literal("ПКМ в воздух — сохранить чертёж (.nbt)").withStyle(ChatFormatting.GOLD));
            } else {
                tooltipAdder.accept(
                        Component.literal("ЛКМ / ПКМ по блокам — выделить постройку").withStyle(ChatFormatting.GRAY));
                tooltipAdder.accept(
                        Component.literal("ПКМ в воздух — загрузить готовый .nbt").withStyle(ChatFormatting.GOLD));
            }
            return;
        }
        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            tooltipAdder.accept(Component.literal("Пустой — ПКМ для выбора .nbt").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltipAdder.accept(Component.literal("Схема: " + data.schematicName()).withStyle(ChatFormatting.AQUA));
        tooltipAdder.accept(
                Component.literal(
                                String.format(
                                        Locale.ROOT,
                                        "Размер: %d×%d×%d (%d бл.)",
                                        data.sizeX(),
                                        data.sizeY(),
                                        data.sizeZ(),
                                        data.blockCount()))
                        .withStyle(ChatFormatting.GRAY));
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        if (bounds.isTiled()) {
            tooltipAdder.accept(
                    Component.literal(
                                    String.format(
                                            Locale.ROOT,
                                            "3D-Шаблон: %d×%d×%d · Итого: %d×%d×%d",
                                            bounds.tilesX(),
                                            bounds.tilesY(),
                                            bounds.tilesZ(),
                                            bounds.totalX(),
                                            bounds.totalY(),
                                            bounds.totalZ()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (data.placed()) {
            tooltipAdder.accept(
                    Component.literal("Голограмма: " + data.anchorPos().toShortString())
                            .withStyle(ChatFormatting.GREEN));
        } else {
            tooltipAdder.accept(
                    Component.literal("ПКМ по блоку — поставить голограмму").withStyle(ChatFormatting.YELLOW));
        }
        tooltipAdder.accept(
                Component.literal("ПКМ в воздух: настройка · Ctrl+Колесо: вытянуть грань")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
