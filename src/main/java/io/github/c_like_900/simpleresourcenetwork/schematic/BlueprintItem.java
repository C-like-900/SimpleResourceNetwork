package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
 * Blueprint item (Пустой чертёж / Чертёж).
 *
 * <ul>
 *   <li><b>Blank Blueprint:</b> RMB opens the local `.nbt` file picker directly (no intermediate Schematic Table
 *       needed).
 *   <li><b>Written Blueprint:</b> RMB on a block anchors the 3D hologram; Shift+RMB or RMB in air opens the Placement
 *       &amp; 3D-Tiling configuration screen; Ctrl+Scroll extends/shrinks 3-axis tiling directly in the world!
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
            if (level.isClientSide()) {
                SchematicClientBridge.openFilePickerScreen(false, BlockPos.ZERO);
            }
            return InteractionResult.SUCCESS;
        }
        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            if (level.isClientSide()) {
                SchematicClientBridge.openFilePickerScreen(false, BlockPos.ZERO);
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
            player.sendOverlayMessage(
                    Component.literal(
                            "Голограмма «" + data.schematicName() + "» закреплена: " + anchor.toShortString()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!written) {
            if (level.isClientSide()) {
                SchematicClientBridge.openFilePickerScreen(false, BlockPos.ZERO);
            }
            return InteractionResult.SUCCESS;
        }
        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            if (level.isClientSide()) {
                SchematicClientBridge.openFilePickerScreen(false, BlockPos.ZERO);
            }
            return InteractionResult.SUCCESS;
        }
        if (level.isClientSide()) {
            SchematicClientBridge.openBlueprintConfigScreen(data);
        }
        return InteractionResult.SUCCESS;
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
        // Server enforces immutable schematic identity (name, hash, base size, block count); client edits placement &
        // 3D-tiling only.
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
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay tooltipDisplay,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        if (!written) {
            tooltipAdder.accept(Component.literal("Пустой носитель чертежа").withStyle(ChatFormatting.GRAY));
            tooltipAdder.accept(Component.literal("ПКМ — выбрать локальный файл .nbt").withStyle(ChatFormatting.GOLD));
            return;
        }
        BlueprintData data = getData(stack);
        if (!data.hasSchematic()) {
            tooltipAdder.accept(Component.literal("Не записан — ПКМ для выбора .nbt").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltipAdder.accept(Component.literal("Файл: " + data.schematicName() + ".nbt").withStyle(ChatFormatting.AQUA));
        tooltipAdder.accept(
                Component.literal(
                                String.format(
                                        Locale.ROOT,
                                        "Модуль: %d×%d×%d (%d бл.)",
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
                                            "Шаблон: %d×%d×%d (%d мод.) · Итого: %d×%d×%d (%,d бл.)",
                                            bounds.tilesX(),
                                            bounds.tilesY(),
                                            bounds.tilesZ(),
                                            bounds.totalTiles(),
                                            bounds.totalX(),
                                            bounds.totalY(),
                                            bounds.totalZ(),
                                            bounds.totalVolume()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (data.placed()) {
            tooltipAdder.accept(
                    Component.literal(
                                    "Якорь: "
                                            + data.anchorPos().toShortString()
                                            + " · Поворот: "
                                            + data.transform().rotationLabel())
                            .withStyle(ChatFormatting.GREEN));
        } else {
            tooltipAdder.accept(
                    Component.literal("ПКМ по блоку — разместить голограмму").withStyle(ChatFormatting.YELLOW));
        }
        tooltipAdder.accept(
                Component.literal("Shift+ПКМ: настройка и 3D-шаблонирование · Ctrl+Колесо: вытянуть грань")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
