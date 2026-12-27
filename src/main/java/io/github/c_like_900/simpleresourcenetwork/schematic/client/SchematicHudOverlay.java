package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintScannerItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.ScannerSelectionData;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.Locale;

/** Compact bottom HUD strip displayed when holding Blueprint Scanner (Сканер чертежей) or Blueprint (Чертёж). */
public final class SchematicHudOverlay {
    private SchematicHudOverlay() {}

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            return;
        }
        Player player = mc.player;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();

        if (main.is(SchematicFeature.BLUEPRINT_SCANNER.get()) || off.is(SchematicFeature.BLUEPRINT_SCANNER.get())) {
            ItemStack scanner = main.is(SchematicFeature.BLUEPRINT_SCANNER.get()) ? main : off;
            renderScannerHud(mc, event.getGuiGraphics(), player, BlueprintScannerItem.getSelection(scanner));
        } else if (main.is(SchematicFeature.BLUEPRINT.get()) || off.is(SchematicFeature.BLUEPRINT.get())) {
            ItemStack bp = main.is(SchematicFeature.BLUEPRINT.get()) ? main : off;
            renderBlueprintHud(mc, event.getGuiGraphics(), player, BlueprintItem.getData(bp));
        }
    }

    private static void renderScannerHud(
            Minecraft mc, GuiGraphicsExtractor graphics, Player player, ScannerSelectionData sel) {
        String top;
        int accent;
        if (sel.isComplete()) {
            boolean fits = sel.fitsCaptureLimits();
            accent = fits ? 0xFF48E5FF : 0xFFFF5544;
            String faceHint =
                    BlueprintHologramRenderer.isCtrlDown(mc)
                            ? " · Грань: "
                                    + faceName(
                                            BlueprintHologramRenderer.pickAimedFace(player, sel.minPos(), sel.maxPos()))
                            : "";
            top =
                    String.format(
                            Locale.ROOT,
                            "Сканер чертежей · %d×%d×%d (%,d бл.)%s",
                            sel.sizeX(),
                            sel.sizeY(),
                            sel.sizeZ(),
                            sel.volume(),
                            faceHint);
        } else if (sel.hasPos1()) {
            accent = 0xFFE7BD6A;
            top = "Сканер чертежей · Точка 1: " + sel.pos1().toShortString() + " · Укажите точку 2 (ПКМ)";
        } else {
            accent = 0xFF75B8C0;
            top = "Сканер чертежей · ЛКМ — точка 1 · ПКМ — точка 2";
        }
        String bottom = "Ctrl+Колесо: сдвинуть грань · Shift+ПКМ: сохранить .nbt";
        drawBanner(mc.font, graphics, top, bottom, accent);
    }

    private static void renderBlueprintHud(
            Minecraft mc, GuiGraphicsExtractor graphics, Player player, BlueprintData data) {
        if (!data.hasSchematic()) {
            drawBanner(mc.font, graphics, "Чертёж не записан", "ПКМ — выбрать локальный .nbt файл", 0xFF9BAAB8);
            return;
        }
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        String top;
        int accent = bounds.isTiled() ? 0xFFD08BFF : 0xFF48E5FF;
        if (data.placed()) {
            String tilePart =
                    bounds.isTiled()
                            ? String.format(
                                    Locale.ROOT,
                                    " · Шаблон %d×%d×%d (итого %d×%d×%d)",
                                    bounds.tilesX(),
                                    bounds.tilesY(),
                                    bounds.tilesZ(),
                                    bounds.totalX(),
                                    bounds.totalY(),
                                    bounds.totalZ())
                            : String.format(
                                    Locale.ROOT, " · %d×%d×%d", bounds.moduleX(), bounds.moduleY(), bounds.moduleZ());
            String modeHint = "";
            if (BlueprintHologramRenderer.isCtrlDown(mc)) {
                modeHint = " · Продлить: " + faceName(BlueprintHologramRenderer.pickAimedFace(player, bounds));
            } else if (BlueprintHologramRenderer.isAltDown(mc)) {
                modeHint = " · Сдвиг: " + faceName(BlueprintHologramRenderer.pickAimedFace(player, bounds));
            }
            top = "Чертёж «" + data.schematicName() + "»" + tilePart + modeHint;
        } else {
            top =
                    "Чертёж «"
                            + data.schematicName()
                            + "» · "
                            + data.sizeX()
                            + "×"
                            + data.sizeY()
                            + "×"
                            + data.sizeZ()
                            + " · ПКМ по блоку — разместить";
        }
        String bottom = "Shift+ПКМ: настройка / 3D-тайлинг · Ctrl+Колесо: продлить грань · Alt+Колесо: сдвиг";
        drawBanner(mc.font, graphics, top, bottom, accent);
    }

    private static void drawBanner(Font font, GuiGraphicsExtractor graphics, String line1, String line2, int accent) {
        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        int w = Math.min(sw - 24, Math.max(font.width(line1), font.width(line2)) + 20);
        int h = 28;
        int x = (sw - w) / 2;
        int y = sh - 74;
        graphics.fill(x, y, x + w, y + h, 0xCC161A21);
        graphics.outline(x, y, w, h, accent);
        String t1 = font.plainSubstrByWidth(line1, w - 12);
        String t2 = font.plainSubstrByWidth(line2, w - 12);
        graphics.text(font, Component.literal(t1), x + (w - font.width(t1)) / 2, y + 4, accent, false);
        graphics.text(font, Component.literal(t2), x + (w - font.width(t2)) / 2, y + 16, 0xFFAAB6C4, false);
    }

    public static String faceName(Direction dir) {
        return switch (dir) {
            case NORTH -> "Север (-Z)";
            case SOUTH -> "Юг (+Z)";
            case WEST -> "Запад (-X)";
            case EAST -> "Восток (+X)";
            case UP -> "Вверх (+Y)";
            case DOWN -> "Вниз (-Y)";
        };
    }
}
