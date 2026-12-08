package io.github.c_like_900.simpleresourcenetwork.fluid.client;

import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultClickPayload;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Multi-cell fluid vault GUI styled as a dark industrial grid of liquid vials. */
public final class FluidVaultScreen extends AbstractContainerScreen<FluidVaultMenu> {
    private static final int SLOT_SIZE = 18;
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int ACTIVE = 0xFF4CA8C7;
    private static final int LOCKED = 0xFF373C43;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int WARNING = 0xFFE2B775;
    private static final int HOVER_OVERLAY = 0x44FFFFFF;
    private static final int GLASS_HIGHLIGHT = 0x33D8F4FF;
    private static final float CELL_COUNT_SCALE = 0.72f;

    public FluidVaultScreen(FluidVaultMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FluidVaultMenu.WIDTH, FluidVaultMenu.HEIGHT);
        inventoryLabelX = FluidVaultMenu.PLAYER_X;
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
        int cellCapacity = menu.getCellCapacityMb();

        for (int cell = 0; cell < FluidVaultBlockEntity.MAX_CELLS; cell++) {
            int x = FluidVaultMenu.CELL_X + cell % 9 * SLOT_SIZE;
            int y = FluidVaultMenu.CELL_Y + cell / 9 * SLOT_SIZE;
            boolean active = cell < activeSlots;
            FluidResource fluid = menu.getCellFluid(cell);
            int amount = menu.getCellAmount(cell);
            boolean occupied = !fluid.isEmpty() && amount > 0;
            slot(graphics, x, y, active ? ACTIVE : occupied ? WARNING : LOCKED);

            if (!active && !occupied) {
                fill(graphics, x, y, 16, 16, 0xFF30353A);
                graphics.text(font, "×", leftPos + x + 5, topPos + y + 4, 0xFF62676D, false);
            } else if (occupied) {
                renderFluidCell(graphics, x, y, fluid, amount, cellCapacity);
            } else {
                // Subtle gauge ticks on empty active vials
                fill(graphics, x + 1, y + 4, 2, 1, 0xFF2B3A44);
                fill(graphics, x + 1, y + 8, 3, 1, 0xFF2B3A44);
                fill(graphics, x + 1, y + 12, 2, 1, 0xFF2B3A44);
            }

            if (cell == hoveredCell && (active || occupied)) {
                fill(graphics, x, y, 16, 16, HOVER_OVERLAY);
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(
                        graphics,
                        FluidVaultMenu.PLAYER_X + column * SLOT_SIZE,
                        FluidVaultMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, FluidVaultMenu.PLAYER_X + column * SLOT_SIZE, FluidVaultMenu.HOTBAR_Y, BORDER);
        }
        fill(graphics, 8, 246, imageWidth - 16, 16, PANEL);
    }

    private void renderFluidCell(
            GuiGraphicsExtractor graphics, int x, int y, FluidResource fluid, int amount, int capacity) {
        float fillRatio = FluidFormat.fill(amount, capacity);
        int fillHeight = Math.max(2, Math.round(16f * fillRatio));
        int drawX = leftPos + x;
        int drawY = topPos + y + (16 - fillHeight);
        TextureAtlasSprite sprite = FluidVisuals.stillSprite(fluid);
        if (sprite != null) {
            graphics.blitSprite(
                    RenderPipelines.GUI_TEXTURED, sprite, drawX, drawY, 16, fillHeight, FluidVisuals.tintColor(fluid));
        } else {
            graphics.fill(drawX, drawY, drawX + 16, drawY + fillHeight, FluidVisuals.accentColor(fluid));
        }
        // Subtle vertical glass sheen along the left edge of the vial
        graphics.fill(drawX + 1, topPos + y + 1, drawX + 3, topPos + y + 15, GLASS_HIGHLIGHT);

        String label = FluidFormat.compactCellAmount(amount);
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
                        + FluidVaultBlockEntity.MAX_CELLS
                        + "  ·  По "
                        + FluidFormat.formatAmount(menu.getCellCapacityMb());
        graphics.text(font, capacity, 10, 139, TEXT, false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        String status =
                menu.hasActiveNetwork()
                        ? "Сеть: жидкости и бонусы контроллера активны"
                        : "Автономно: без бонусов контроллера";
        graphics.text(font, status, 12, 250, menu.hasActiveNetwork() ? ACTIVE : MUTED, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int button = event.button();
        if (button == 0 || button == 1) {
            int cell = cellAt(event.x(), event.y());
            if (cell >= 0) {
                ClientPacketDistributor.sendToServer(
                        new FluidVaultClickPayload(menu.containerId, cell, button, event.hasShiftDown()));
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
            FluidResource fluid = menu.getCellFluid(cell);
            int amount = menu.getCellAmount(cell);
            int capacity = menu.getCellCapacityMb();
            if (!fluid.isEmpty() && amount > 0) {
                lines.add(fluid.getHoverName());
                lines.add(
                        Component.literal(
                                        String.format(
                                                Locale.ROOT,
                                                "%,d / %,d mB (%s)",
                                                amount,
                                                capacity,
                                                FluidFormat.formatAmount(amount)))
                                .withStyle(ChatFormatting.AQUA));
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
                        Component.literal("ЛКМ с ведром — залить / набрать · ПКМ — набрать")
                                .withStyle(ChatFormatting.DARK_GRAY));
            } else if (active) {
                lines.add(Component.literal("Свободная ячейка жидкости").withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Вместимость: " + FluidFormat.formatAmount(capacity))
                                .withStyle(ChatFormatting.DARK_GRAY));
                lines.add(
                        Component.literal("Кликните ведром или канистрой, чтобы залить")
                                .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.literal("Ячейка закрыта").withStyle(ChatFormatting.GRAY));
                lines.add(
                        Component.literal("Откройте в контроллере: Жидкости → Ячейки гидрохранилища")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
            graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private int cellAt(double mouseX, double mouseY) {
        double relX = mouseX - leftPos - FluidVaultMenu.CELL_X;
        double relY = mouseY - topPos - FluidVaultMenu.CELL_Y;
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
