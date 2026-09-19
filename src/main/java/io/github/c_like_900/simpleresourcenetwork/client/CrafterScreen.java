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
        int x = this.leftPos;
        int y = this.topPos;

        // Main body background
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242220);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF7A4B20);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181614);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 14, 0xFF3D2410);

        // Left: Active Craft Status Panel (width 66, height 54)
        int panelX = x + 10;
        int panelY = y + 17;
        extractor.fill(panelX, panelY, panelX + 66, panelY + 54, 0xFF1A1816);
        extractor.outline(panelX, panelY, 66, 54, 0xFF5A3A1A);

        // Active Craft Item Slot (x=27, y=19)
        int slotX = x + 27;
        int slotY = y + 19;
        extractor.fill(slotX, slotY, slotX + 18, slotY + 18, 0xFF141414);
        extractor.outline(slotX, slotY, 18, 18, menu.isBusy() ? 0xFFFFB300 : 0xFF444444);

        // Progress bar (x=16, y=56, width=54, height=7)
        int pbX = x + 16;
        int pbY = y + 56;
        extractor.fill(pbX, pbY, pbX + 54, pbY + 7, 0xFF141414);
        extractor.outline(pbX, pbY, 54, 7, 0xFF444444);

        if (menu.isBusy()) {
            int progress = menu.getProgress();
            int maxProgress = Math.max(1, menu.getMaxProgress());
            int width = Math.min(52, (int) ((progress / (float) maxProgress) * 52));
            if (width > 0) {
                extractor.fill(pbX + 1, pbY + 1, pbX + 1 + width, pbY + 6, 0xFFFFAA00);
            }
        }

        // Right: 3x3 Pattern Slots (x=87, y=17)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 87 + col * 18;
                int py = y + 17 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                extractor.outline(px, py, 18, 18, 0xFF885522);
            }
        }

        // Player Inventory backdrop (startY = 83)
        int startX = x + 7;
        int startY = y + 83;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop
        int hotbarY = startY + 58;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        // Title
        extractor.text(this.font, this.title, 8, 4, 0xFFFF9933, false);

        // Active craft status text
        if (menu.isBusy()) {
            String countText = "Осталось: " + menu.getRemainingCount();
            extractor.text(this.font, Component.literal(countText), 14, 43, 0xFFFFAA00, false);
        } else {
            extractor.text(this.font, Component.literal("Ожидание"), 21, 43, 0xFF777777, false);
        }

        // Patterns header
        extractor.text(this.font, Component.literal("Шаблоны"), 88, 6, 0xFFAAAAAA, false);

        // Player Inventory title
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
