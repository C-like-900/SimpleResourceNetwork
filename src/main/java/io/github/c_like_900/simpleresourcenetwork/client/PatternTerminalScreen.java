package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Pattern Terminal (Стол кодирования шаблонов).
 * Visualizes 3x3 ghost crafting matrix, preview result, blank/encoded pattern slots, and buttons.
 */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    public PatternTerminalScreen(PatternTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 176);
        this.inventoryLabelY = 82;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        // Button: Encode Pattern (id 0)
        this.addRenderableWidget(DarkButton.builder(Component.literal("Записать"), b -> sendButton(0))
                .bounds(x + 84, y + 58, 50, 14).build());

        // Button: Clear Grid (id 1)
        this.addRenderableWidget(DarkButton.builder(Component.literal("Очистить"), b -> sendButton(1))
                .bounds(x + 84, y + 74, 50, 13).build());
    }

    private void sendButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial background panel
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF242220);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF886622);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181614);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF3D2E14);

        // 3x3 Ghost Crafting Grid backdrop (x=25, y=19)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 25 + col * 18;
                int py = y + 19 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                extractor.outline(px, py, 18, 18, 0xFF554422);
            }
        }

        // Crafting arrow backdrop between grid and preview
        extractor.text(this.font, Component.literal("➔"), x + 83, y + 42, 0xFFFFAA00, false);

        // Output Preview Slot (x=99, y=37)
        extractor.fill(x + 99, y + 37, x + 117, y + 55, 0xFF1C1A16);
        extractor.outline(x + 99, y + 37, 18, 18, 0xFFFFB300);

        // Blank Pattern Input Slot (x=141, y=19)
        extractor.fill(x + 141, y + 19, x + 159, y + 37, 0xFF181818);
        extractor.outline(x + 141, y + 19, 18, 18, 0xFF777777);

        // Encoded Pattern Output Slot (x=141, y=55)
        extractor.fill(x + 141, y + 55, x + 159, y + 73, 0xFF181818);
        extractor.outline(x + 141, y + 55, 18, 18, 0xFFCC8800);

        // Player Inventory backdrop
        int startX = x + 7;
        int startY = y + 93;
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
        extractor.text(this.font, this.title, 8, 5, 0xFFFFCC33, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
