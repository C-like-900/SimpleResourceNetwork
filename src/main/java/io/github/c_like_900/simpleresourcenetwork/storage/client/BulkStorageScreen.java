package io.github.c_like_900.simpleresourcenetwork.storage.client;

import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class BulkStorageScreen extends AbstractContainerScreen<BulkStorageMenu> {
    private static final int SLOT_SIZE = 18;
    private static final int BACKGROUND = 0xFF252B30;
    private static final int PANEL = 0xFF161C21;
    private static final int BORDER = 0xFF53616B;
    private static final int ACTIVE = 0xFF699EAA;
    private static final int LOCKED = 0xFF373C43;
    private static final int TEXT = 0xFFE1E8EB;
    private static final int MUTED = 0xFF9DAAB2;
    private static final int WARNING = 0xFFE2B775;
    private static final float CELL_COUNT_SCALE = 0.75f;
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"));

    public BulkStorageScreen(BulkStorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, BulkStorageMenu.WIDTH, BulkStorageMenu.HEIGHT);
        inventoryLabelX = BulkStorageMenu.PLAYER_X;
        inventoryLabelY = 155;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, BACKGROUND);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 18, PANEL);
        for (int cell = 0; cell < BulkStorageBlockEntity.MAX_CELLS; cell++) {
            int x = BulkStorageMenu.CELL_X + cell % 9 * SLOT_SIZE;
            int y = BulkStorageMenu.CELL_Y + cell / 9 * SLOT_SIZE;
            boolean active = cell < menu.getActiveSlots();
            boolean occupied = menu.getCellCount(cell) > 0;
            slot(graphics, x, y, active ? ACTIVE : occupied ? WARNING : LOCKED);
            if (!active && !occupied) {
                fill(graphics, x, y, 16, 16, 0xFF30353A);
                graphics.text(font, "×", leftPos + x + 5, topPos + y + 4, 0xFF62676D, false);
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(
                        graphics,
                        BulkStorageMenu.PLAYER_X + column * SLOT_SIZE,
                        BulkStorageMenu.PLAYER_Y + row * SLOT_SIZE,
                        BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, BulkStorageMenu.PLAYER_X + column * SLOT_SIZE, BulkStorageMenu.HOTBAR_Y, BORDER);
        }
        fill(graphics, 8, 246, imageWidth - 16, 16, PANEL);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 10, 7, TEXT, false);
        String capacity = "Ячейки: " + menu.getActiveSlots() + "/54  ·  По " + number(menu.getCellCapacity());
        graphics.text(font, capacity, 10, 139, TEXT, false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        graphics.text(font, connectionLabel(), 12, 250, menu.hasActiveNetwork() ? ACTIVE : MUTED, false);
    }

    private String connectionLabel() {
        if (menu.isExposedToNetwork()) {
            return "Шина: предметы доступны сети";
        }
        return menu.hasActiveNetwork() ? "Кабель: только бонусы контроллера" : "Автономно: без бонусов сети";
    }

    @Override
    protected void renderSlotContents(GuiGraphicsExtractor graphics, ItemStack stack, Slot slot, String count) {
        if (slot.index >= 0 && slot.index < BulkStorageBlockEntity.MAX_CELLS) {
            super.renderSlotContents(graphics, stack, slot, "");
            int storedCount = menu.getCellCount(slot.index);
            if (storedCount > 0) {
                String label = compactCount(storedCount);
                // One fixed scale keeps three-digit counts inside their own 16px cell.
                var pose = graphics.pose();
                pose.pushMatrix();
                pose.translate(
                        slot.x + 16 - font.width(label) * CELL_COUNT_SCALE,
                        slot.y + 16 - font.lineHeight * CELL_COUNT_SCALE);
                pose.scale(CELL_COUNT_SCALE, CELL_COUNT_SCALE);
                graphics.text(font, label, 0, 0, 0xFFFFFFFF, true);
                pose.popMatrix();
            }
            return;
        }
        super.renderSlotContents(graphics, stack, slot, count);
    }

    private static String compactCount(int count) {
        if (count < 1000) {
            return Integer.toString(count);
        }
        // Keep the overlay within a 16px cell; the tooltip always contains the exact amount.
        return count / 1000 + "k";
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (hoveredSlot != null && hoveredSlot.index >= 0 && hoveredSlot.index < BulkStorageBlockEntity.MAX_CELLS) {
            int cell = hoveredSlot.index;
            ItemStack stack = menu.getCellStack(cell);
            List<Component> lines =
                    stack.isEmpty() ? new ArrayList<>() : new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
            if (stack.isEmpty()) {
                lines.add(Component.literal("Ячейка " + (cell + 1)).withStyle(ChatFormatting.WHITE));
            }
            lines.add(
                    Component.literal(
                                    "Количество: "
                                            + number(menu.getCellCount(cell))
                                            + " / "
                                            + number(menu.getCellCapacity()))
                            .withStyle(ChatFormatting.AQUA));
            if (cell >= menu.getActiveSlots()) {
                lines.add(
                        Component.literal(
                                        stack.isEmpty()
                                                ? "Недоступна: нужен бонус ячеек контроллера."
                                                : "Закрыта: предметы можно только забрать.")
                                .withStyle(ChatFormatting.GOLD));
            } else if (menu.getCellCount(cell) > menu.getCellCapacity()) {
                lines.add(
                        Component.literal("Лимит снижен: предметы можно только забрать.")
                                .withStyle(ChatFormatting.GOLD));
            }
            lines.add(Component.literal("ЛКМ: положить / забрать стопку.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("ПКМ: положить один / забрать полстопки.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Shift + ЛКМ: перенести стопку.").withStyle(ChatFormatting.GRAY));
            graphics.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
            return;
        }
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (x >= 8 && x < imageWidth - 8 && y >= 246 && y < 262) {
            graphics.setTooltipForNextFrame(
                    font,
                    List.of(
                            Component.literal(connectionLabel()),
                            Component.literal("Кабель даёт бонусы ячеек и вместимости от контроллера."),
                            Component.literal("Шина хранения дополнительно открывает предметы для сети.")),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    private String number(long value) {
        return numbers.format(value).replace('\u00A0', ' ').replace('\u202F', ' ');
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int color) {
        fill(graphics, x - 1, y - 1, SLOT_SIZE, SLOT_SIZE, PANEL);
        graphics.outline(leftPos + x - 1, topPos + y - 1, SLOT_SIZE, SLOT_SIZE, color);
    }
}
