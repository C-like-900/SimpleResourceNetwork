package io.github.c_like_900.simpleresourcenetwork.schematic.client;

import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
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

/**
 * Clean, single-pill bottom HUD displayed when holding Blank Blueprint (Пустой чертёж) or Blueprint (Чертёж), with an
 * integrated transient toast slot so notifications never overlap Minecraft's vanilla actionbar.
 */
public final class SchematicHudOverlay {
    private static final long TOAST_DURATION_MS = 2_800L;

    private static volatile String toastText = "";
    private static volatile int toastColor = 0xFF66E896;
    private static volatile long toastUntilMs = 0L;

    private SchematicHudOverlay() {}

    /** Displays a clean transient status toast inside the schematic HUD bar (no vanilla actionbar overlap). */
    public static void showToast(String message, int color) {
        if (message == null || message.isEmpty()) {
            return;
        }
        toastText = message;
        toastColor = color;
        toastUntilMs = System.currentTimeMillis() + TOAST_DURATION_MS;
    }

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null) {
            return;
        }
        Player player = mc.player;
        ItemStack blank = BlueprintItem.findHeldBlank(player);
        boolean hasToast = System.currentTimeMillis() < toastUntilMs && !toastText.isEmpty();

        if (!blank.isEmpty()) {
            renderBlankHud(mc, event.getGuiGraphics(), player, BlueprintItem.getSelection(blank), hasToast);
            return;
        }

        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (main.is(SchematicFeature.BLUEPRINT.get()) || off.is(SchematicFeature.BLUEPRINT.get())) {
            ItemStack bp = main.is(SchematicFeature.BLUEPRINT.get()) ? main : off;
            renderBlueprintHud(mc, event.getGuiGraphics(), player, BlueprintItem.getData(bp), hasToast);
            return;
        }

        if (hasToast) {
            drawSinglePill(mc.font, event.getGuiGraphics(), toastText, toastColor);
        }
    }

    private static void renderBlankHud(
            Minecraft mc, GuiGraphicsExtractor graphics, Player player, ScannerSelectionData sel, boolean hasToast) {
        String top;
        String bottom;
        int accent;
        if (sel.isComplete()) {
            boolean fits = sel.fitsCaptureLimits();
            accent = fits ? 0xFF48E5FF : 0xFFFF6655;
            String faceHint =
                    BlueprintHologramRenderer.isCtrlDown(mc)
                            ? " · Грань: "
                                    + faceName(
                                            BlueprintHologramRenderer.pickAimedFace(player, sel.minPos(), sel.maxPos()))
                            : "";
            top =
                    String.format(
                            Locale.ROOT,
                            "Пустой чертёж · %d×%d×%d (%,d бл.)%s",
                            sel.sizeX(),
                            sel.sizeY(),
                            sel.sizeZ(),
                            sel.volume(),
                            faceHint);
            bottom = "ПКМ в воздух: сохранить .nbt · Ctrl+Колесо: сдвинуть грань";
        } else if (sel.hasPos1() || sel.hasPos2()) {
            accent = 0xFFEAC256;
            top = sel.hasPos1() ? "Пустой чертёж · Точка 1 выбрана" : "Пустой чертёж · Точка 2 выбрана";
            bottom =
                    sel.hasPos1()
                            ? "ПКМ по блоку: точка 2 · ПКМ в воздух: файлы .nbt / сброс"
                            : "ЛКМ по блоку: точка 1 · ПКМ в воздух: файлы .nbt / сброс";
        } else {
            accent = 0xFF75B8C0;
            top = "Пустой чертёж";
            bottom = "ЛКМ: точка 1 · ПКМ: точка 2 · ПКМ в воздух: файлы .nbt";
        }
        drawBanner(mc.font, graphics, top, hasToast ? toastText : bottom, accent, hasToast ? toastColor : 0xFFAAB6C4);
    }

    private static void renderBlueprintHud(
            Minecraft mc, GuiGraphicsExtractor graphics, Player player, BlueprintData data, boolean hasToast) {
        if (!data.hasSchematic()) {
            drawBanner(
                    mc.font,
                    graphics,
                    "Чертёж не записан",
                    hasToast ? toastText : "ПКМ в воздух — выбрать файл .nbt",
                    0xFF9BAAB8,
                    hasToast ? toastColor : 0xFFAAB6C4);
            return;
        }
        BlueprintTransform.TiledBounds bounds = data.tiledBounds();
        String top;
        String bottom;
        int accent = bounds.isTiled() ? 0xFFD08BFF : 0xFF48E5FF;
        if (data.placed()) {
            String tilePart =
                    bounds.isTiled()
                            ? String.format(
                                    Locale.ROOT,
                                    " · Шаблон %d×%d×%d (%d×%d×%d)",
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
            bottom = "ПКМ в воздух: настройка · Ctrl+Колесо: шаблон · Alt+Колесо: сдвиг";
        } else {
            top = "Чертёж «" + data.schematicName() + "» · " + data.sizeX() + "×" + data.sizeY() + "×" + data.sizeZ();
            bottom = "ПКМ по блоку: поставить голограмму · ПКМ в воздух: настройка";
        }
        drawBanner(mc.font, graphics, top, hasToast ? toastText : bottom, accent, hasToast ? toastColor : 0xFFAAB6C4);
    }

    private static void drawBanner(
            Font font, GuiGraphicsExtractor graphics, String line1, String line2, int accent, int line2Color) {
        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        int w = Math.min(sw - 24, Math.max(font.width(line1), font.width(line2)) + 20);
        int h = 26;
        int x = (sw - w) / 2;
        int y = sh - 74;
        graphics.fill(x, y, x + w, y + h, 0xD8151A22);
        graphics.outline(x, y, w, h, accent);
        String t1 = font.plainSubstrByWidth(line1, w - 12);
        String t2 = font.plainSubstrByWidth(line2, w - 12);
        graphics.text(font, Component.literal(t1), x + (w - font.width(t1)) / 2, y + 4, accent, false);
        graphics.text(font, Component.literal(t2), x + (w - font.width(t2)) / 2, y + 15, line2Color, false);
    }

    private static void drawSinglePill(Font font, GuiGraphicsExtractor graphics, String line, int accent) {
        int sw = graphics.guiWidth();
        int sh = graphics.guiHeight();
        int w = Math.min(sw - 24, font.width(line) + 20);
        int h = 16;
        int x = (sw - w) / 2;
        int y = sh - 68;
        graphics.fill(x, y, x + w, y + h, 0xD8151A22);
        graphics.outline(x, y, w, h, accent);
        String t = font.plainSubstrByWidth(line, w - 12);
        graphics.text(font, Component.literal(t), x + (w - font.width(t)) / 2, y + 4, accent, false);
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
