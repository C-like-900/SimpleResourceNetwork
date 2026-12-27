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
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Blueprint Scanner (Сканер чертежей): selects any 3D bounding box in the world (LMB = Point 1, RMB = Point 2,
 * Ctrl+Scroll = push/pull aimed face, Shift+RMB = name &amp; save local `.nbt` schematic).
 */
public final class BlueprintScannerItem extends Item {
    private static final double AIR_TARGET_DISTANCE = 6.0;

    public BlueprintScannerItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        Level level = context.getLevel();
        if (player.isShiftKeyDown()) {
            ScannerSelectionData data = getSelection(stack);
            if (data.isComplete()) {
                if (level.isClientSide()) {
                    SchematicClientBridge.openScannerSaveScreen(data);
                }
                return InteractionResult.SUCCESS;
            }
            if (!level.isClientSide()) {
                setSelection(stack, ScannerSelectionData.EMPTY);
                player.sendOverlayMessage(Component.literal("Выделение Сканера чертежей сброшено"));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            setCorner(player, stack, context.getClickedPos(), false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ScannerSelectionData data = getSelection(stack);
        if (player.isShiftKeyDown()) {
            if (data.isComplete()) {
                if (level.isClientSide()) {
                    SchematicClientBridge.openScannerSaveScreen(data);
                }
            } else if (!level.isClientSide()) {
                setSelection(stack, ScannerSelectionData.EMPTY);
                player.sendOverlayMessage(Component.literal("Выделение Сканера чертежей сброшено"));
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            Vec3 eye = player.getEyePosition();
            Vec3 target = eye.add(player.getLookAngle().scale(AIR_TARGET_DISTANCE));
            BlockPos airPos = BlockPos.containing(target);
            setCorner(player, stack, airPos, !data.hasPos1());
        }
        return InteractionResult.SUCCESS;
    }

    public static ScannerSelectionData getSelection(ItemStack stack) {
        return stack.getOrDefault(SchematicFeature.SCANNER_DATA.get(), ScannerSelectionData.EMPTY);
    }

    public static void setSelection(ItemStack stack, ScannerSelectionData data) {
        stack.set(SchematicFeature.SCANNER_DATA.get(), data == null ? ScannerSelectionData.EMPTY : data);
    }

    public static void setCorner(Player player, ItemStack stack, BlockPos pos, boolean isFirst) {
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
        if (next.isComplete()) {
            String suffix = next.fitsCaptureLimits() ? "" : " (превышен лимит!)";
            player.sendOverlayMessage(
                    Component.literal(
                            (isFirst ? "Точка 1: " : "Точка 2: ")
                                    + pos.toShortString()
                                    + " · Размер: "
                                    + next.sizeX()
                                    + "×"
                                    + next.sizeY()
                                    + "×"
                                    + next.sizeZ()
                                    + suffix));
        } else {
            player.sendOverlayMessage(Component.literal((isFirst ? "Точка 1: " : "Точка 2: ") + pos.toShortString()));
        }
    }

    public static void handleServerAction(ServerPlayer player, SchematicPayloads.ScannerActionPayload payload) {
        ItemStack stack = player.getMainHandItem();
        if (!stack.is(SchematicFeature.BLUEPRINT_SCANNER.get())) {
            stack = player.getOffhandItem();
            if (!stack.is(SchematicFeature.BLUEPRINT_SCANNER.get())) {
                return;
            }
        }
        switch (payload.action()) {
            case SchematicPayloads.ScannerActionPayload.ACTION_SET_POS1 ->
                    setCorner(player, stack, payload.pos(), true);
            case SchematicPayloads.ScannerActionPayload.ACTION_SET_POS2 ->
                    setCorner(player, stack, payload.pos(), false);
            case SchematicPayloads.ScannerActionPayload.ACTION_NUDGE_FACE -> {
                ScannerSelectionData cur = getSelection(stack);
                int ord = Math.clamp(payload.faceOrdinal(), 0, Direction.values().length - 1);
                int delta = Math.clamp(payload.delta(), -8, 8);
                ScannerSelectionData next = cur.nudgeFace(Direction.values()[ord], delta);
                setSelection(stack, next);
                player.sendOverlayMessage(
                        Component.literal("Область: " + next.sizeX() + "×" + next.sizeY() + "×" + next.sizeZ()));
            }
            case SchematicPayloads.ScannerActionPayload.ACTION_CLEAR -> {
                setSelection(stack, ScannerSelectionData.EMPTY);
                player.sendOverlayMessage(Component.literal("Выделение сброшено"));
            }
            case SchematicPayloads.ScannerActionPayload.ACTION_TOGGLE_FLUIDS -> {
                ScannerSelectionData cur = getSelection(stack);
                setSelection(
                        stack,
                        new ScannerSelectionData(
                                cur.hasPos1(), cur.pos1(), cur.hasPos2(), cur.pos2(), cur.dimension(), payload.flag()));
            }
            default -> {}
        }
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        ScannerSelectionData data = getSelection(stack);
        if (data.isComplete()) {
            tooltipAdder.accept(
                    Component.literal(
                                    "Область: "
                                            + data.sizeX()
                                            + "×"
                                            + data.sizeY()
                                            + "×"
                                            + data.sizeZ()
                                            + " ("
                                            + data.volume()
                                            + " бл.)")
                            .withStyle(data.fitsCaptureLimits() ? ChatFormatting.AQUA : ChatFormatting.RED));
        } else if (data.hasPos1()) {
            tooltipAdder.accept(
                    Component.literal("Точка 1: " + data.pos1().toShortString()).withStyle(ChatFormatting.AQUA));
        } else {
            tooltipAdder.accept(Component.literal("Область не выбрана").withStyle(ChatFormatting.GRAY));
        }
        tooltipAdder.accept(
                Component.literal("ЛКМ: точка 1 · ПКМ: точка 2 · Ctrl+Колесо: сдвиг грани")
                        .withStyle(ChatFormatting.DARK_GRAY));
        tooltipAdder.accept(Component.literal("Shift+ПКМ: сохранить .nbt локально").withStyle(ChatFormatting.GOLD));
    }
}
