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

        // Left: Active Craft Status Panel (width 66, height 54)
        int panelX = x + 10;
        int panelY = y + 17;
        extractor.fill(panelX, panelY, panelX + 66, panelY + 54, 0xFF1E1E22);
        extractor.outline(panelX, panelY, 66, 54, 0xFF3E3E44);

        // Active Craft Item Slot (x=27, y=19)
        int slotX = x + 27;
        int slotY = y + 19;
        extractor.fill(slotX, slotY, slotX + 18, slotY + 18, 0xFF141414);
        extractor.outline(slotX, slotY, 18, 18, menu.isBusy() ? 0xFFFFB300 : 0xFF35353C);

        // Progress bar (x=16, y=56, width=54, height=7)
        int pbX = x + 16;
        int pbY = y + 56;
        extractor.fill(pbX, pbY, pbX + 54, pbY + 7, 0xFF141414);
        extractor.outline(pbX, pbY, 54, 7, 0xFF35353C);

        if (menu.isBusy()) {
            int progress = menu.getProgress();
            int maxProgress = Math.max(1, menu.getMaxProgress());
            int width = Math.min(52, (int) ((progress / (float) maxProgress) * 52));
            if (width > 0) {
                extractor.fill(pbX + 1, pbY + 1, pbX + 1 + width, pbY + 6, 0xFFFF9800);
            }
        }

        // Right: 3x3 Pattern Slots (x=87, y=17)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 87 + col * 18;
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

        // Active craft status text
        if (menu.isBusy()) {
            String countText = "Осталось: " + menu.getRemainingCount();
            extractor.text(this.font, Component.literal(countText), 14, 43, 0xFFFFAA00, false);
        } else {
            extractor.text(this.font, Component.literal("Ожидание"), 21, 43, 0xFF777777, false);
        }

        // Patterns header (centered above pattern slots at x=97)
        extractor.text(this.font, Component.literal("Шаблоны"), 97, 5, 0xFFAAAAAA, false);

        // Player Inventory title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
