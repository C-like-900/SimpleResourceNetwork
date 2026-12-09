package io.github.c_like_900.simpleresourcenetwork.essence.client;

import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Centered spectral containment lantern GUI with animated soul wisps for SoulPhylactery (Филактерия). */
public final class SoulPhylacteryScreen extends AbstractContainerScreen<SoulPhylacteryMenu> {
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int SOUL_BRIGHT = 0xFF4BF2E0;
    private static final int SOUL_DEEP = 0xFF125A62;
    private static final int SOUL_CHAMBER = 0xFF0A161C;
    private static final int SOUL_WISP = 0xCC98FFF4;
    private static final int SLOT_SIZE = 18;

    private static final int LANTERN_W = 58;
    private static final int LANTERN_H = 72;
    private static final int LANTERN_X = (SoulPhylacteryMenu.WIDTH - LANTERN_W) / 2;
    private static final int LANTERN_Y = 28;

    public SoulPhylacteryScreen(SoulPhylacteryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SoulPhylacteryMenu.WIDTH, SoulPhylacteryMenu.HEIGHT);
        inventoryLabelX = SoulPhylacteryMenu.PLAYER_X;
        inventoryLabelY = 112;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        // Left telemetry panel
        fill(graphics, 10, 28, 76, 68, PANEL);
        graphics.outline(leftPos + 10, topPos + 28, 76, 68, 0xFF28555C);

        // Centered spectral lantern
        drawSpectralLantern(graphics);

        // Right Industrial Foregoing: Souls compatibility status card
        fill(graphics, 160, 28, 76, 68, PANEL);
        graphics.outline(leftPos + 160, topPos + 28, 76, 68, 0xFF28555C);

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(
                        graphics,
                        SoulPhylacteryMenu.PLAYER_X + col * SLOT_SIZE,
                        SoulPhylacteryMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(graphics, SoulPhylacteryMenu.PLAYER_X + col * SLOT_SIZE, SoulPhylacteryMenu.HOTBAR_Y, BORDER);
        }
    }

    private void drawSpectralLantern(GuiGraphicsExtractor graphics) {
        // Gothic lantern crown
        fill(graphics, LANTERN_X + 13, LANTERN_Y - 5, LANTERN_W - 26, 5, 0xFF45535C);
        graphics.outline(leftPos + LANTERN_X + 13, topPos + LANTERN_Y - 5, LANTERN_W - 26, 5, BORDER);

        // Containment chamber
        fill(graphics, LANTERN_X, LANTERN_Y, LANTERN_W, LANTERN_H, SOUL_CHAMBER);
        graphics.outline(leftPos + LANTERN_X, topPos + LANTERN_Y, LANTERN_W, LANTERN_H, SOUL_BRIGHT);

        long stored = menu.getStoredSouls();
        long capacity = Math.max(1L, menu.getCapacity());
        double ratio = Math.clamp((double) stored / capacity, 0.0, 1.0);
        int innerX = LANTERN_X + 4;
        int innerW = LANTERN_W - 8;
        int innerH = LANTERN_H - 8;
        int fillH = ratio > 0.0 ? Math.max(3, (int) Math.round(innerH * ratio)) : 0;

        if (fillH > 0) {
            int topY = LANTERN_Y + 4 + (innerH - fillH);
            graphics.fillGradient(
                    leftPos + innerX,
                    topPos + topY,
                    leftPos + innerX + innerW,
                    topPos + LANTERN_Y + 4 + innerH,
                    SOUL_BRIGHT,
                    SOUL_DEEP);
        }

        // Animated rising soul wisps
        int wispCount = stored > 0L ? Math.clamp(3 + (int) Math.round(ratio * 12.0), 3, 15) : 0;
        double seconds = (System.currentTimeMillis() % 60_000L) / 1000.0;
        for (int i = 0; i < wispCount; i++) {
            double progress = (seconds * (0.28 + (i % 4) * 0.07) + i * 0.19) % 1.0;
            int wy = LANTERN_Y + 4 + innerH - 3 - (int) Math.round(progress * (innerH - 6));
            double sway = Math.sin(seconds * 2.2 + i * 1.7) * 5.0;
            int baseX = innerX + 5 + ((i * 17) % Math.max(1, innerW - 10));
            int wx = Math.clamp(baseX + (int) Math.round(sway), innerX + 2, innerX + innerW - 4);
            fill(graphics, wx, wy, 2, 2, SOUL_WISP);
        }

        // Subtle vertical cage bars across lantern glass
        fill(graphics, LANTERN_X + 19, LANTERN_Y + 1, 1, LANTERN_H - 2, 0x552E3C45);
        fill(graphics, LANTERN_X + 38, LANTERN_Y + 1, 1, LANTERN_H - 2, 0x552E3C45);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);

        long stored = menu.getStoredSouls();
        long capacity = Math.max(1L, menu.getCapacity());
        int pct = (int) Math.round(100.0 * Math.clamp((double) stored / capacity, 0.0, 1.0));
        graphics.text(font, compactSouls(stored), 15, 34, TEXT, false);
        graphics.text(font, "/ " + compactSouls(capacity), 15, 46, MUTED, false);
        graphics.text(font, rateLabel(menu.getNetRate()), 15, 60, SOUL_BRIGHT, false);
        graphics.text(font, pct + "%", 15, 74, MUTED, false);

        String modLabel = "IF: Souls";
        graphics.text(font, modLabel, 160 + (76 - font.width(modLabel)) / 2, 42, MUTED, false);
        String bridgeText = menu.isSoulsModLoaded() ? "Подключено" : "Автономно";
        int bridgeColor = menu.isSoulsModLoaded() ? 0xFF7CE8A8 : 0xFFE6BD66;
        graphics.text(font, bridgeText, 160 + (76 - font.width(bridgeText)) / 2, 56, bridgeColor, false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (mouseX >= leftPos + LANTERN_X
                && mouseX < leftPos + LANTERN_X + LANTERN_W
                && mouseY >= topPos + LANTERN_Y
                && mouseY < topPos + LANTERN_Y + LANTERN_H) {
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal("Камера удержания душ").withStyle(ChatFormatting.WHITE),
                            Component.literal(
                                            String.format(
                                                    Locale.ROOT,
                                                    "%,d / %,d душ",
                                                    menu.getStoredSouls(),
                                                    menu.getCapacity()))
                                    .withStyle(ChatFormatting.AQUA),
                            Component.literal("Хранилище душ сети и Industrial Foregoing: Souls")
                                    .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private static String rateLabel(long perTick) {
        long perSec = perTick * 20L;
        if (perSec > 0L) {
            return "+" + perSec + "/с";
        }
        if (perSec < 0L) {
            return "−" + (-perSec) + "/с";
        }
        return "0/с";
    }

    private static String compactSouls(long value) {
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000.0);
        }
        return Long.toString(value);
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int border) {
        graphics.outline(leftPos + x - 1, topPos + y - 1, SLOT_SIZE, SLOT_SIZE, border);
        fill(graphics, x, y, 16, 16, PANEL);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }
}
