package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.InterfaceMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Optional;

/**
 * Screen for the Network Interface block. Sleek industrial dark-steel design matching the rest of the mod: - Row 1
 * (y=30): 9 Filter slots (network request configuration) - Row 2 (y=63): 9 Buffer storage slots (physical items
 * supplied by network) - Player inventory & hotbar (y=96, y=154)
 */
public class InterfaceScreen extends AbstractContainerScreen<InterfaceMenu> {

    public InterfaceScreen(InterfaceMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 180);
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 85;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main industrial chassis - Dark steel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Row 1: 9 Filter slots backdrop (at y=29, slot at y=30)
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 29;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
            extractor.outline(px, py, 18, 18, 0xFF5A5A66); // Clean metallic frame
        }

        // Row 2: 9 Buffer slots backdrop (at y=62, slot at y=63)
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 62;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
            extractor.outline(px, py, 18, 18, 0xFF3E3E44); // Standard storage slot frame
        }

        // Player Inventory backdrop (3 rows x 9 cols at startX = x + 7, startY = y + 95)
        int startX = x + 7;
        int startY = y + 95;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar backdrop (1 row x 9 cols at y = 153)
        int hotbarY = y + 153;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Window Title
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE0E0E0, false);

        // Section labels
        extractor.text(this.font, Component.literal("Фильтр (заказ из сети):"), 8, 18, 0xFFA0A0A0, false);
        extractor.text(this.font, Component.literal("Буфер (физический склад):"), 8, 51, 0xFFA0A0A0, false);

        // Inventory title
        extractor.text(
                this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFA0A0A0, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        super.extractTooltip(extractor, mouseX, mouseY);
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null && !this.hoveredSlot.hasItem()) {
            if (this.hoveredSlot.index < 9) {
                extractor.setTooltipForNextFrame(
                        this.font,
                        List.of(
                                Component.literal("§6Слот фильтра (Заказ из сети)"),
                                Component.literal("§7Кликните предметом из руки для задания фильтра"),
                                Component.literal("§8ЛКМ - очистить, ПКМ - уменьшить кол-во")),
                        Optional.empty(),
                        mouseX,
                        mouseY);
            } else if (this.hoveredSlot.index < 18) {
                extractor.setTooltipForNextFrame(
                        this.font,
                        List.of(
                                Component.literal("§bБуфер интерфейса (Физический склад)"),
                                Component.literal("§7Сюда сеть поставляет заказанные предметы"),
                                Component.literal("§8Внешние трубы и механизмы могут забирать отсюда")),
                        Optional.empty(),
                        mouseX,
                        mouseY);
            }
        }
    }
}
