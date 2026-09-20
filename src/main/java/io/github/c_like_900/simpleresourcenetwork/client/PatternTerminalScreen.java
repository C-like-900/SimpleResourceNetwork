package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Pattern Terminal (Стол кодирования шаблонов).
 * Beautifully symmetrical and aligned layout.
 * Supports Crafting mode (3x3 grid + auto-recipe) and Processing mode (multi-item inputs & up to 3 outputs).
 */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    private DarkButton modeBtn;

    public PatternTerminalScreen(PatternTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 196, 186);
        this.inventoryLabelX = 17;
        this.inventoryLabelY = 90;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        // Mode button: toggle between Crafting and Processing
        modeBtn = this.addRenderableWidget(DarkButton.builder(getModeText(), b -> sendButton(2))
                .bounds(x + 116, y + 2, 74, 13).build());

        // Button: Clear Grid (id 1) - aligned under the 3x3 matrix (width 54, x=18)
        this.addRenderableWidget(DarkButton.builder(Component.literal("Очистить"), b -> sendButton(1))
                .bounds(x + 18, y + 78, 54, 14).build());

        // Button: Encode Pattern (id 0) - aligned under outputs (width 54, x=88)
        this.addRenderableWidget(DarkButton.builder(Component.literal("Записать"), b -> sendButton(0))
                .bounds(x + 88, y + 78, 54, 14).build());
    }

    private Component getModeText() {
        return this.menu.isProcessingMode() ? Component.literal("⚙ Обработка") : Component.literal("⚒ Верстак");
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (modeBtn != null) {
            modeBtn.setMessage(getModeText());
        }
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
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 16, 0xFF3D2E14);

        // 3x3 Ghost Crafting Grid backdrop (x=18, y=22, width=54, height=54)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 18 + col * 18;
                int py = y + 22 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                extractor.outline(px, py, 18, 18, 0xFF554422);
            }
        }

        // Crafting arrow centered vertically with row 1 (y=44)
        extractor.text(this.font, Component.literal("➔"), x + 77, y + 44, 0xFFFFAA00, false);

        // Output Preview Slots (x=96)
        boolean isProcessing = this.menu.isProcessingMode();
        int[] outY = new int[]{22, 40, 58};

        if (isProcessing) {
            for (int i = 0; i < 3; i++) {
                int py = y + outY[i];
                extractor.fill(x + 96, py, x + 114, py + 18, 0xFF1C1A16);
                extractor.outline(x + 96, py, 18, 18, 0xFF00E5FF);
            }
        } else {
            // Crafting mode: center slot only
            extractor.fill(x + 96, y + 40, x + 114, y + 58, 0xFF1C1A16);
            extractor.outline(x + 96, y + 40, 18, 18, 0xFFFFB300);
        }

        // Right Pattern Column (x=156):
        // Blank Pattern Input Slot (box at x=156, y=22) - aligned with row 0
        extractor.fill(x + 156, y + 22, x + 174, y + 40, 0xFF181818);
        extractor.outline(x + 156, y + 22, 18, 18, 0xFF777777);

        // Down arrow between blank and encoded pattern
        extractor.text(this.font, Component.literal("↓"), x + 161, y + 44, 0xFF888888, false);

        // Encoded Pattern Output Slot (box at x=156, y=58) - aligned with row 2
        extractor.fill(x + 156, y + 58, x + 174, y + 76, 0xFF181818);
        extractor.outline(x + 156, y + 58, 18, 18, 0xFFCC8800);

        // Player Inventory backdrop (3 rows at y=101)
        int startX = x + 17;
        int startY = y + 101;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop (y=159)
        int hotbarY = y + 159;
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
