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
 * Supports Crafting mode (3x3 grid + auto-recipe) and Processing mode (freeform inputs & outputs for machines/furnaces).
 */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    private DarkButton modeBtn;

    public PatternTerminalScreen(PatternTerminalMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 198, 186);
        this.inventoryLabelX = 18;
        this.inventoryLabelY = 90;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        // Mode button: toggle between Crafting and Processing (positioned with 18px+ gap from title)
        modeBtn = this.addRenderableWidget(DarkButton.builder(getModeText(), b -> sendButton(2))
                .bounds(x + 118, y + 2, 74, 13).build());

        // Button: Clear Grid (id 1) - aligned exactly under the 3x3 matrix (width 54, x=22)
        this.addRenderableWidget(DarkButton.builder(Component.literal("Очистить"), b -> sendButton(1))
                .bounds(x + 22, y + 78, 54, 14).build());

        // Button: Encode Pattern (id 0) - aligned under output & arrow (width 54, x=88)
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

        // 3x3 Ghost Crafting Grid backdrop (x=22, y=22, width=54, height=54)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 22 + col * 18;
                int py = y + 22 + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF181818);
                extractor.outline(px, py, 18, 18, 0xFF554422);
            }
        }

        // Crafting arrow centered vertically with row 1 (y=44)
        extractor.text(this.font, Component.literal("➔"), x + 88, y + 44, 0xFFFFAA00, false);

        // Output Preview Slot (box at x=113, y=39)
        boolean isProcessing = this.menu.isProcessingMode();
        int outBorder = isProcessing ? 0xFF00E5FF : 0xFFFFB300;
        extractor.fill(x + 113, y + 39, x + 131, y + 57, 0xFF1C1A16);
        extractor.outline(x + 113, y + 39, 18, 18, outBorder);

        // Right Pattern Column (x=158):
        // Blank Pattern Input Slot (box at x=158, y=22) - aligned with row 0 of 3x3 grid
        extractor.fill(x + 158, y + 22, x + 176, y + 40, 0xFF181818);
        extractor.outline(x + 158, y + 22, 18, 18, 0xFF777777);

        // Down arrow between blank and encoded pattern
        extractor.text(this.font, Component.literal("↓"), x + 163, y + 44, 0xFF888888, false);

        // Encoded Pattern Output Slot (box at x=158, y=58) - aligned with row 2 of 3x3 grid
        extractor.fill(x + 158, y + 58, x + 176, y + 76, 0xFF181818);
        extractor.outline(x + 158, y + 58, 18, 18, 0xFFCC8800);

        // Player Inventory backdrop (3 rows at y=100)
        int startX = x + 17;
        int startY = y + 100;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        // Hotbar backdrop (y=158)
        int hotbarY = y + 158;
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
