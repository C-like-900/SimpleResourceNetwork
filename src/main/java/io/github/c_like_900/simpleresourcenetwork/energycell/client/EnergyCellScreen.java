package io.github.c_like_900.simpleresourcenetwork.energycell.client;

import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Centered battery-module screen for EnergyCell with animated segmented gauge, telemetry, and charge/discharge slots.
 */
public final class EnergyCellScreen extends AbstractContainerScreen<EnergyCellMenu> {
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int FLOW_IN = 0xFF66E2A8;
    private static final int FLOW_OUT = 0xFFF2A45A;
    private static final int SLOT_SIZE = 18;

    private static final int BATTERY_W = 54;
    private static final int BATTERY_H = 72;
    private static final int BATTERY_X = (EnergyCellMenu.WIDTH - BATTERY_W) / 2;
    private static final int BATTERY_Y = 28;
    private static final int BATTERY_SEGMENTS = 8;

    public EnergyCellScreen(EnergyCellMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, EnergyCellMenu.WIDTH, EnergyCellMenu.HEIGHT);
        inventoryLabelX = EnergyCellMenu.PLAYER_X;
        inventoryLabelY = 112;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        // Left telemetry card
        fill(graphics, 10, 28, 78, 68, PANEL);
        graphics.outline(leftPos + 10, topPos + 28, 78, 68, 0xFF36454F);

        // Centered battery housing and animated LED segments
        drawBatteryModule(graphics);

        // Right item charge/discharge card
        fill(graphics, 158, 28, 78, 68, PANEL);
        graphics.outline(leftPos + 158, topPos + 28, 78, 68, 0xFF36454F);
        slot(graphics, EnergyCellMenu.CHARGE_SLOT_X, EnergyCellMenu.CHARGE_SLOT_Y, 0xFF4CA8E0);
        slot(graphics, EnergyCellMenu.DISCHARGE_SLOT_X, EnergyCellMenu.DISCHARGE_SLOT_Y, 0xFFF0A050);

        // Player inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(
                        graphics,
                        EnergyCellMenu.PLAYER_X + col * SLOT_SIZE,
                        EnergyCellMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(graphics, EnergyCellMenu.PLAYER_X + col * SLOT_SIZE, EnergyCellMenu.HOTBAR_Y, BORDER);
        }
    }

    private void drawBatteryModule(GuiGraphicsExtractor graphics) {
        // Battery terminal cap
        fill(graphics, BATTERY_X + 16, BATTERY_Y - 5, BATTERY_W - 32, 5, 0xFF647582);
        graphics.outline(leftPos + BATTERY_X + 16, topPos + BATTERY_Y - 5, BATTERY_W - 32, 5, BORDER);

        // Battery body frame
        fill(graphics, BATTERY_X, BATTERY_Y, BATTERY_W, BATTERY_H, PANEL);
        graphics.outline(leftPos + BATTERY_X, topPos + BATTERY_Y, BATTERY_W, BATTERY_H, BORDER);

        long stored = menu.getStored();
        long capacity = Math.max(1L, menu.getCapacity());
        double ratio = Math.clamp((double) stored / capacity, 0.0, 1.0);
        int fillColor = batteryColor(ratio);
        long netRate = menu.getNetRate();

        int innerX = BATTERY_X + 5;
        int innerW = BATTERY_W - 10;
        int segHeight = 6;
        int segStep = 8;
        int bottomY = BATTERY_Y + BATTERY_H - 4;

        double filledSegments = ratio * BATTERY_SEGMENTS;
        long timeMs = System.currentTimeMillis();
        int pulseSegment =
                netRate == 0L
                        ? -1
                        : netRate > 0L
                                ? (int) ((timeMs / 160L) % BATTERY_SEGMENTS)
                                : (BATTERY_SEGMENTS - 1) - (int) ((timeMs / 160L) % BATTERY_SEGMENTS);

        for (int i = 0; i < BATTERY_SEGMENTS; i++) {
            int segTop = bottomY - (i + 1) * segStep + 2;
            fill(graphics, innerX, segTop, innerW, segHeight, 0xFF1F282E);
            double segFill = Math.clamp(filledSegments - i, 0.0, 1.0);
            if (segFill > 0.0) {
                int h = Math.max(1, (int) Math.round(segHeight * segFill));
                int color = i == pulseSegment ? brighten(fillColor) : fillColor;
                fill(graphics, innerX, segTop + (segHeight - h), innerW, h, color);
                fill(graphics, innerX + 1, segTop + (segHeight - h), innerW - 2, 1, 0x44FFFFFF);
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);

        long stored = menu.getStored();
        long capacity = Math.max(1L, menu.getCapacity());
        int percent = (int) Math.round(100.0 * Math.clamp((double) stored / capacity, 0.0, 1.0));
        String pctText = percent + "%";
        graphics.text(
                font,
                pctText,
                BATTERY_X + (BATTERY_W - font.width(pctText)) / 2,
                BATTERY_Y + BATTERY_H + 3,
                TEXT,
                false);

        // Left telemetry readout
        graphics.text(font, compactFe(stored), 15, 34, TEXT, false);
        graphics.text(font, "/ " + compactFe(capacity), 15, 46, MUTED, false);
        long netRate = menu.getNetRate();
        String flowText =
                netRate > 0L
                        ? "+" + compactFe(netRate) + "/т"
                        : netRate < 0L ? "−" + compactFe(-netRate) + "/т" : "0 FE/т";
        int flowColor = netRate > 0L ? FLOW_IN : netRate < 0L ? FLOW_OUT : MUTED;
        graphics.text(font, flowText, 15, 60, flowColor, false);
        graphics.text(font, etaText(stored, capacity, netRate), 15, 74, MUTED, false);

        // Right item charge/discharge labels
        String itemsTitle = "Предметы";
        graphics.text(font, itemsTitle, 158 + (78 - font.width(itemsTitle)) / 2, 33, MUTED, false);
        graphics.text(
                font, "⚡↑", EnergyCellMenu.CHARGE_SLOT_X + 2, EnergyCellMenu.CHARGE_SLOT_Y - 10, 0xFF4CA8E0, false);
        graphics.text(
                font,
                "⚡↓",
                EnergyCellMenu.DISCHARGE_SLOT_X + 2,
                EnergyCellMenu.DISCHARGE_SLOT_Y - 10,
                0xFFF0A050,
                false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (mouseX >= leftPos + BATTERY_X
                && mouseX < leftPos + BATTERY_X + BATTERY_W
                && mouseY >= topPos + BATTERY_Y
                && mouseY < topPos + BATTERY_Y + BATTERY_H) {
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal("Заряд энергоячейки").withStyle(ChatFormatting.WHITE),
                            Component.literal(
                                            String.format(
                                                    Locale.ROOT, "%,d / %,d FE", menu.getStored(), menu.getCapacity()))
                                    .withStyle(ChatFormatting.AQUA),
                            Component.literal(
                                            String.format(
                                                    Locale.ROOT,
                                                    "Ввод со всех сторон: до %,d FE/т",
                                                    menu.getMaxTransfer()))
                                    .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index == 0) {
                graphics.setTooltipForNextFrame(
                        font,
                        List.of(Component.literal("Зарядить предмет из энергоячейки").withStyle(ChatFormatting.AQUA)),
                        Optional.empty(),
                        mouseX,
                        mouseY);
                return;
            }
            if (hoveredSlot.index == 1) {
                graphics.setTooltipForNextFrame(
                        font,
                        List.of(Component.literal("Разрядить предмет в энергоячейку").withStyle(ChatFormatting.GOLD)),
                        Optional.empty(),
                        mouseX,
                        mouseY);
                return;
            }
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private static String etaText(long stored, long capacity, long netRate) {
        if (netRate == 0L) {
            return "Стабильно";
        }
        long ticks = netRate > 0L ? Math.max(0L, capacity - stored) / netRate : stored / Math.max(1L, -netRate);
        long seconds = ticks / 20L;
        if (seconds < 60L) {
            return (netRate > 0L ? "Полн.: ~" : "Остат.: ~") + seconds + "с";
        }
        long minutes = seconds / 60L;
        long remSec = seconds % 60L;
        if (minutes < 60L) {
            return (netRate > 0L ? "Полн.: ~" : "Остат.: ~") + minutes + "м " + remSec + "с";
        }
        return (netRate > 0L ? "Полн.: ~" : "Остат.: ~") + (minutes / 60L) + "ч " + (minutes % 60L) + "м";
    }

    private static String compactFe(long value) {
        if (value >= 1_000_000_000L) {
            return String.format(Locale.ROOT, "%.2fG FE", value / 1_000_000_000.0);
        }
        if (value >= 1_000_000L) {
            return String.format(Locale.ROOT, "%.1fM FE", value / 1_000_000.0);
        }
        if (value >= 1_000L) {
            return String.format(Locale.ROOT, "%.1fk FE", value / 1_000.0);
        }
        return value + " FE";
    }

    private static int batteryColor(double ratio) {
        if (ratio >= 0.70) {
            return 0xFF4AD8E8;
        }
        if (ratio >= 0.35) {
            return 0xFF42C9A0;
        }
        return 0xFFE8A44A;
    }

    private static int brighten(int argb) {
        int r = Math.min(255, ((argb >> 16) & 0xFF) + 42);
        int g = Math.min(255, ((argb >> 8) & 0xFF) + 42);
        int b = Math.min(255, (argb & 0xFF) + 42);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int border) {
        graphics.outline(leftPos + x - 1, topPos + y - 1, SLOT_SIZE, SLOT_SIZE, border);
        fill(graphics, x, y, 16, 16, PANEL);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }
}
