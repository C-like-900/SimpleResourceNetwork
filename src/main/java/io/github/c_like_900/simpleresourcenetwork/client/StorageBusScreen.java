package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.StorageBusMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for the Storage Bus.
 * Allows setting storage priority (-10, -1, +1, +10) and configuring filter items.
 */
public class StorageBusScreen extends AbstractContainerScreen<StorageBusMenu> {
    private DarkButton modeButton;

    public StorageBusScreen(StorageBusMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 178);
        this.inventoryLabelY = 85;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        // Centered Priority Buttons (total width = 128, left margin = (176 - 128) / 2 = 24)
        this.addRenderableWidget(DarkButton.builder(Component.literal("-10"), b -> sendButton(0))
                .bounds(x + 24, y + 27, 24, 14).build());
        this.addRenderableWidget(DarkButton.builder(Component.literal("-1"), b -> sendButton(1))
                .bounds(x + 50, y + 27, 20, 14).build());
        this.addRenderableWidget(DarkButton.builder(Component.literal("+1"), b -> sendButton(2))
                .bounds(x + 106, y + 27, 20, 14).build());
        this.addRenderableWidget(DarkButton.builder(Component.literal("+10"), b -> sendButton(3))
                .bounds(x + 128, y + 27, 24, 14).build());

        // Centered Mode Button (width = 128, perfectly aligned with priority row)
        this.modeButton = this.addRenderableWidget(DarkButton.builder(getModeText(), b -> sendButton(4))
                .bounds(x + 24, y + 44, 128, 14).build());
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
                ? Component.literal("Режим: Чёрный список")
                : Component.literal("Режим: Белый список");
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
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF1B6B40);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);

        // Header bar
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF1B3D2B);

        // Centered Priority display box
        extractor.fill(x + 72, y + 27, x + 104, y + 41, 0xFF181818);
        extractor.outline(x + 72, y + 27, 32, 14, 0xFF228850);

        // 9 Filter slots backdrop
        for (int i = 0; i < 9; i++) {
            int px = x + 7 + i * 18;
            int py = y + 62;
            extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
            extractor.outline(px, py, 18, 18, 0xFF1F804C);
        }

        // Player Inventory backdrop
        int startX = x + 7;
        int startY = y + 95;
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
        extractor.text(this.font, this.title, 8, 5, 0xFF66FFAA, false);

        int prio = menu.getPriority();
        String prioText = String.valueOf(prio);
        int textX = 72 + (32 - this.font.width(prioText)) / 2;
        extractor.text(this.font, Component.literal(prioText), textX, 30, 0xFF44FF99, false);

        // Centered "Приоритет:" label above the priority row
        Component prioLabel = Component.literal("Приоритет:");
        int prioLabelX = 24;
        extractor.text(this.font, prioLabel, prioLabelX, 16, 0xFFAAAAAA, false);

        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
