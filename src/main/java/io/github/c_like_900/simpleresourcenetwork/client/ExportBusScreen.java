package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.ExportBusMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Export Bus.
 */
public class ExportBusScreen extends AbstractContainerScreen<ExportBusMenu> {
    private DarkButton modeButton;

    public ExportBusScreen(ExportBusMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 154);
        this.inventoryLabelY = 58;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        // Whitelist / Blacklist Mode Button
        this.modeButton = this.addRenderableWidget(DarkButton.builder(getModeText(), b -> sendButton(0))
                .bounds(x + 76, y + 17, 92, 14).build());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (modeButton != null) {
            modeButton.setMessage(getModeText());
        }
    }

    private Component getModeText() {
        return menu.isBlacklist()
                ? Component.literal("Чёрный список")
                : Component.literal("Белый список");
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
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B2B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF774422);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);

        // Header bar with orange accent
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF482D20);

        // 9 Filter slots backdrop
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 33;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
            extractor.outline(px, py, 18, 18, 0xFF995522);
        }

        // Player Inventory backdrop
        int startX = x + 7;
        int startY = y + 69;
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
        extractor.text(this.font, this.title, 8, 5, 0xFFFFAA60, false);
        extractor.text(this.font, Component.literal("Фильтр:"), 8, 20, 0xFFAAAAAA, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
