package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Screen for the Autocrafter (Автокрафтер сети).
 * Displays active craft status with item icon and progress on the left, and 3x3 pattern slots on the right.
 */
public class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    public CrafterScreen(CrafterMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 166);
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 73;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Main body background - Industrial dark steel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Left: Active Craft Status Panel (width 80, height 56, x=15)
        int panelX = x + 15;
        int panelY = y + 17;
        extractor.fill(panelX, panelY, panelX + 80, panelY + 56, 0xFF1E1E22);
        extractor.outline(panelX, panelY, 80, 56, 0xFF3E3E44);

        // Active Craft Item Slot (box at x=46, y=20)
        int slotX = x + 46;
        int slotY = y + 20;
        extractor.fill(slotX, slotY, slotX + 18, slotY + 18, 0xFF141414);
        int slotBorder = menu.isWaitingForResources() ? 0xFFFF5555 : (menu.isWaitingForMachine() ? 0xFFFF9800 : (menu.isWaitingForOutput() ? 0xFF00E5FF : (menu.isBusy() ? 0xFF44FF88 : 0xFF35353C)));
        extractor.outline(slotX, slotY, 18, 18, slotBorder);

        // Progress bar (x=22, y=58, width=66, height=6)
        int pbX = x + 22;
        int pbY = y + 58;
        extractor.fill(pbX, pbY, pbX + 66, pbY + 6, 0xFF141414);
        extractor.outline(pbX, pbY, 66, 6, 0xFF35353C);

        if (menu.isBusy()) {
            int progress = menu.getProgress();
            int maxProgress = Math.max(1, menu.getMaxProgress());
            int width = Math.min(64, (int) ((progress / (float) maxProgress) * 64));
            if (width > 0) {
                int pbColor = menu.isWaitingForResources() ? 0xFFFF7744 : (menu.isWaitingForMachine() ? 0xFFFF9800 : 0xFF44FF88);
                extractor.fill(pbX + 1, pbY + 1, pbX + 1 + width, pbY + 5, pbColor);
            }
        }

        // Right: 3x3 Pattern Slots (x=107, y=17)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 107 + col * 18;
                int py = y + 17 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF3E3E44);
            }
        }

        // Player Inventory backdrop (startY = 83)
        int startX = x + 7;
        int startY = y + 83;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Hotbar backdrop
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Title
        extractor.text(this.font, this.title, 8, 5, 0xFFFFAA00, false);

        // Active craft status text - centered in left panel (panel center at x=55)
        Component statusText;
        int textColor;
        if (menu.isWaitingForResources()) {
            statusText = Component.literal("Нет ресурсов");
            textColor = 0xFFFF5555;
        } else if (menu.isWaitingForMachine()) {
            statusText = Component.literal("Нет сборщика");
            textColor = 0xFFFF9800;
        } else if (menu.isWaitingForOutput()) {
            statusText = Component.literal("Ожид. возврата");
            textColor = 0xFF00E5FF;
        } else if (menu.isBusy()) {
            statusText = Component.literal("Осталось: " + menu.getRemainingCount());
            textColor = 0xFFFFAA00;
        } else {
            statusText = Component.literal("Ожидание");
            textColor = 0xFF777777;
        }
        extractor.text(this.font, statusText, 55 - this.font.width(statusText) / 2, 42, textColor, false);

        // Patterns header (centered above pattern slots at x=134)
        Component patternsTitle = Component.literal("Шаблоны");
        extractor.text(this.font, patternsTitle, 134 - this.font.width(patternsTitle) / 2, 5, 0xFFAAAAAA, false);

        // Player Inventory title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
