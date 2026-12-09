package io.github.c_like_900.simpleresourcenetwork.gas.client;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultClickPayload;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Multi-cell gas vault GUI styled as a dark industrial grid of pressurized Mekanism gas cylinders. */
public final class GasVaultScreen extends AbstractContainerScreen<GasVaultMenu> {
    private static final int SLOT_SIZE = 18;
    private static final int BACKGROUND = 0xFF232B29;
    private static final int PANEL = 0xFF151F1D;
    private static final int BORDER = 0xFF4F6960;
    private static final int ACTIVE = 0xFF4EC79A;
    private static final int LOCKED = 0xFF363F3C;
    private static final int TEXT = 0xFFE1ECE8;
    private static final int MUTED = 0xFF99B0A7;
    private static final int WARNING = 0xFFE2B775;
    private static final int HOVER_OVERLAY = 0x44FFFFFF;
    private static final float CELL_COUNT_SCALE = 0.72f;

    public GasVaultScreen(GasVaultMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, GasVaultMenu.WIDTH, GasVaultMenu.HEIGHT);
        inventoryLabelX = GasVaultMenu.PLAYER_X;
        inventoryLabelY = 155;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);

        int hoveredCell = cellAt(mouseX, mouseY);
        int activeSlots = menu.getActiveSlots();
        long cellCapacity = menu.getCellCapacityMb();

        for (int cell = 0; cell < GasVaultBlockEntity.MAX_CELLS; cell++) {
            int x = GasVaultMenu.CELL_X + cell % 9 * SLOT_SIZE;
            int y = GasVaultMenu.CELL_Y + cell / 9 * SLOT_SIZE;
            boolean active = cell < activeSlots;
            ChemicalResource chemical = menu.getCellChemical(cell);
            long amount = menu.getCellAmount(cell);
            boolean occupied = !chemical.isEmpty() && amount > 0L;
            slot(graphics, x, y, active ? ACTIVE : occupied ? WARNING : LOCKED);

            if (!active && !occupied) {
                fill(graphics, x, y, 16, 16, 0xFF2D3633);
                graphics.text(font, "×", leftPos + x + 5, topPos + y + 4, 0xFF606B67, false);
            } else if (occupied) {
                renderGasCell(graphics, x, y, chemical, amount, cellCapacity);
            } else {
                // Subtle pressure gauge ticks on empty active gas cells
                fill(graphics, x + 1, y + 4, 2, 1, 0xFF284139);
                fill(graphics, x + 1, y + 8, 3, 1, 0xFF284139);
                fill(graphics, x + 1, y + 12, 2, 1, 0xFF284139);
            }

            if (cell == hoveredCell && (active || occupied)) {
                fill(graphics, x, y, 16, 16, HOVER_OVERLAY);
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(
                        graphics,
                        GasVaultMenu.PLAYER_X + column * SLOT_SIZE,
                        GasVaultMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, GasVaultMenu.PLAYER_X + column * SLOT_SIZE, GasVaultMenu.HOTBAR_Y, BORDER);
        }
    }

    private void renderGasCell(
            GuiGraphicsExtractor graphics, int x, int y, ChemicalResource chemical, long amount, long capacity) {
        float fillRatio = GasFormat.fill(amount, capacity);
        int fillHeight = Math.max(2, Math.round(16f * fillRatio));
        int drawX = leftPos + x;
        int drawY = topPos + y + (16 - fillHeight);
        GasVisuals.renderGasFill(graphics, drawX, drawY, 16, fillHeight, chemical);

        String label = GasFormat.compactCellAmount(amount);
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(
                drawX + 16 - font.width(label) * CELL_COUNT_SCALE,
                topPos + y + 16 - font.lineHeight * CELL_COUNT_SCALE);
        pose.scale(CELL_COUNT_SCALE, CELL_COUNT_SCALE);
        graphics.text(font, label, 0, 0, 0xFFFFFFFF, true);
        pose.popMatrix();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);
        String capacity =
                "Ячейки: "
                        + menu.getActiveSlots()
                        + "/"
                        + GasVaultBlockEntity.MAX_CELLS
                        + "  ·  По "
                        + GasFormat.formatAmount(menu.getCellCapacityMb());
        graphics.text(font, capacity, 10, 139, TEXT, false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int button = event.button();
        if (button == 0 || button == 1) {
            int cell = cellAt(event.x(), event.y());
            if (cell >= 0) {
                ClientPacketDistributor.sendToServer(
                        new GasVaultClickPayload(menu.containerId, cell, button, event.hasShiftDown()));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int cell = cellAt(mouseX, mouseY);
        if (cell >= 0) {
            List<Component> lines = new ArrayList<>();
            boolean active = cell < menu.getActiveSlots();
            ChemicalResource chemical = menu.getCellChemical(cell);
            long amount = menu.getCellAmount(cell);
            long capacity = menu.getCellCapacityMb();
            if (!chemical.isEmpty() && amount > 0L) {
                lines.add(chemical.getHoverName());
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%,d / %,d mB (%s)",
                                                amount,
                                                capacity,
                                                GasFormat.formatAmount(amount)))
                                .withStyle(ChatFormatting.GREEN));
                lines.add(Component.literal(chemical.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
                if (!active) {
                    lines.add(
                            Component.literal("Ячейка закрыта контроллером (извлечение доступно)")
                                    .withStyle(ChatFormatting.GOLD));
                } else if (amount > capacity) {
                    lines.add(
                            Component.literal("Превышена текущая ёмкость (извлечение доступно)")
                                    .withStyle(ChatFormatting.GOLD));
                }
                lines.add(
                        Component.literal("ЛКМ баллоном — залить / набрать · ПКМ — набрать")
                                .withStyle(ChatFormatting.DARK_GRAY));
            } else if (active) {
                lines.add(Component.literal("Свободная газовая ячейка").withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Вместимость: " + GasFormat.formatAmount(capacity))
                                .withStyle(ChatFormatting.DARK_GRAY));
                lines.add(
                        Component.literal("Кликните газовым баллоном Mekanism, чтобы залить")
                                .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.literal("Ячейка закрыта").withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Откройте в контроллере: Газы → Ячейки газохранилища")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
            graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private int cellAt(double mouseX, double mouseY) {
        double relX = mouseX - leftPos - GasVaultMenu.CELL_X;
        double relY = mouseY - topPos - GasVaultMenu.CELL_Y;
        if (relX < 0 || relY < 0) {
            return -1;
        }
        int col = (int) (relX / SLOT_SIZE);
        int row = (int) (relY / SLOT_SIZE);
        if (col < 0 || col >= 9 || row < 0 || row >= 6) {
            return -1;
        }
        if (relX - col * SLOT_SIZE >= 16 || relY - row * SLOT_SIZE >= 16) {
            return -1;
        }
        return row * 9 + col;
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int border) {
        graphics.outline(leftPos + x - 1, topPos + y - 1, SLOT_SIZE, SLOT_SIZE, border);
        fill(graphics, x, y, 16, 16, PANEL);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }
}
