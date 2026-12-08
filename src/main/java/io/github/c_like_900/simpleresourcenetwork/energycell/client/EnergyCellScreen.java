package io.github.c_like_900.simpleresourcenetwork.energycell.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellData;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellMenu;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergySideMode;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Battery-module screen for EnergyCell with animated segmented gauge, telemetry, item slots, and 6-side I/O grid. */
public final class EnergyCellScreen extends AbstractContainerScreen<EnergyCellMenu> {
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int ACCENT = 0xFF42C9A0;
    private static final int FLOW_IN = 0xFF66E2A8;
    private static final int FLOW_OUT = 0xFFF2A45A;
    private static final int SLOT_SIZE = 18;

    private static final int BATTERY_X = 14;
    private static final int BATTERY_Y = 28;
    private static final int BATTERY_W = 52;
    private static final int BATTERY_H = 74;
    private static final int BATTERY_SEGMENTS = 8;

    private static final int SIDE_GRID_X = 178;
    private static final int SIDE_GRID_Y = 34;
    private static final int SIDE_CELL = 16;
    private static final int SIDE_STEP = 18;

    private DarkButton redstoneButton;

    public EnergyCellScreen(EnergyCellMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, EnergyCellMenu.WIDTH, EnergyCellMenu.HEIGHT);
        inventoryLabelX = EnergyCellMenu.PLAYER_X;
        inventoryLabelY = 114;
    }

    @Override
    protected void init() {
        super.init();
        redstoneButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(redstoneLabel()),
                                        button -> sendMenuButton(EnergyCellMenu.BUTTON_REDSTONE))
                                .bounds(leftPos + 162, topPos + 92, 76, 16)
                                .build());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (redstoneButton != null) {
            redstoneButton.setMessage(Component.literal(redstoneLabel()));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        // Battery housing and animated LED segments
        drawBatteryModule(graphics);

        // Telemetry card (left of side configurator)
        fill(graphics, 74, 24, 96, 56, PANEL);
        graphics.outline(leftPos + 74, topPos + 24, 96, 56, 0xFF36454F);

        // Charge / Discharge slots
        slot(graphics, EnergyCellMenu.CHARGE_SLOT_X, EnergyCellMenu.CHARGE_SLOT_Y, 0xFF4CA8E0);
        slot(graphics, EnergyCellMenu.DISCHARGE_SLOT_X, EnergyCellMenu.DISCHARGE_SLOT_Y, 0xFFF0A050);

        // 6-side configurator cube
        drawSideConfigurator(graphics, mouseX, mouseY);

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

        // Network status bar
        fill(graphics, 8, 204, imageWidth - 16, 14, PANEL);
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
                // Top highlight strip on active segment
                fill(graphics, innerX + 1, segTop + (segHeight - h), innerW - 2, 1, 0x44FFFFFF);
            }
        }
    }

    private void drawSideConfigurator(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (SideCell cell : SIDE_CELLS) {
            int x = SIDE_GRID_X + cell.col * SIDE_STEP;
            int y = SIDE_GRID_Y + cell.row * SIDE_STEP;
            EnergySideMode mode = menu.getSideMode(cell.side);
            boolean hovered =
                    mouseX >= leftPos + x
                            && mouseX < leftPos + x + SIDE_CELL
                            && mouseY >= topPos + y
                            && mouseY < topPos + y + SIDE_CELL;
            fill(graphics, x, y, SIDE_CELL, SIDE_CELL, hovered ? 0xFF2E3B44 : 0xFF1A2228);
            graphics.outline(leftPos + x, topPos + y, SIDE_CELL, SIDE_CELL, mode.color());
            int textW = font.width(cell.shortLabel);
            graphics.text(
                    font, cell.shortLabel, leftPos + x + (SIDE_CELL - textW) / 2, topPos + y + 4, mode.color(), false);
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

        // Telemetry text inside 96px card
        graphics.text(font, compactFe(stored), 78, 28, TEXT, false);
        graphics.text(font, "/ " + compactFe(capacity), 78, 39, MUTED, false);
        long netRate = menu.getNetRate();
        String flowText =
                netRate > 0L
                        ? "+" + compactFe(netRate) + "/т"
                        : netRate < 0L ? "−" + compactFe(-netRate) + "/т" : "0 FE/т";
        int flowColor = netRate > 0L ? FLOW_IN : netRate < 0L ? FLOW_OUT : MUTED;
        graphics.text(font, flowText, 78, 51, flowColor, false);
        graphics.text(font, etaText(stored, capacity, netRate), 78, 63, MUTED, false);

        // Slot mini labels
        graphics.text(
                font, "⚡↑", EnergyCellMenu.CHARGE_SLOT_X + 2, EnergyCellMenu.CHARGE_SLOT_Y - 10, 0xFF4CA8E0, false);
        graphics.text(
                font,
                "⚡↓",
                EnergyCellMenu.DISCHARGE_SLOT_X + 2,
                EnergyCellMenu.DISCHARGE_SLOT_Y - 10,
                0xFFF0A050,
                false);
        graphics.text(font, "Стороны", SIDE_GRID_X + 6, SIDE_GRID_Y - 10, MUTED, false);

        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        String netLabel =
                menu.hasActiveNetwork()
                        ? "Сеть: ёмкость и мощность контроллера активны"
                        : "Автономно: базовые параметры (1M FE)";
        graphics.text(font, netLabel, 12, 207, menu.hasActiveNetwork() ? ACCENT : MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (SideCell cell : SIDE_CELLS) {
                int x = leftPos + SIDE_GRID_X + cell.col * SIDE_STEP;
                int y = topPos + SIDE_GRID_Y + cell.row * SIDE_STEP;
                if (event.x() >= x && event.x() < x + SIDE_CELL && event.y() >= y && event.y() < y + SIDE_CELL) {
                    sendMenuButton(EnergyCellMenu.BUTTON_SIDE_BASE + cell.side.ordinal());
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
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
                                                    Locale.ROOT, "Макс. передача: %,d FE/т", menu.getMaxTransfer()))
                                    .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        for (SideCell cell : SIDE_CELLS) {
            int x = leftPos + SIDE_GRID_X + cell.col * SIDE_STEP;
            int y = topPos + SIDE_GRID_Y + cell.row * SIDE_STEP;
            if (mouseX >= x && mouseX < x + SIDE_CELL && mouseY >= y && mouseY < y + SIDE_CELL) {
                EnergySideMode mode = menu.getSideMode(cell.side);
                graphics.setTooltipForNextFrame(
                        font,
                        List.of(
                                Component.literal(cell.fullLabel + ": " + mode.label()).withStyle(ChatFormatting.WHITE),
                                Component.literal("ЛКМ — переключить режим стороны").withStyle(ChatFormatting.GRAY)),
                        Optional.empty(),
                        mouseX,
                        mouseY);
                return;
            }
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private void sendMenuButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private String redstoneLabel() {
        return switch (menu.getRedstoneMode()) {
            case EnergyCellData.REDSTONE_HIGH -> "Редст.: Выс.";
            case EnergyCellData.REDSTONE_LOW -> "Редст.: Низ.";
            default -> "Редст.: Игнор";
        };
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

    private record SideCell(Direction side, int col, int row, String shortLabel, String fullLabel) {}

    private static final SideCell[] SIDE_CELLS = {
        new SideCell(Direction.UP, 1, 0, "В", "Верх (UP)"),
        new SideCell(Direction.WEST, 0, 1, "З", "Запад (WEST)"),
        new SideCell(Direction.NORTH, 1, 1, "С", "Север (NORTH)"),
        new SideCell(Direction.EAST, 2, 1, "Вс", "Восток (EAST)"),
        new SideCell(Direction.DOWN, 1, 2, "Н", "Низ (DOWN)"),
        new SideCell(Direction.SOUTH, 2, 2, "Ю", "Юг (SOUTH)")
    };
}
