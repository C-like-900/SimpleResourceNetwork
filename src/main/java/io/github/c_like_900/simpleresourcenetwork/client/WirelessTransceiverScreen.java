package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Screen for Wireless & Dimensional Network Transceivers.
 * 176px wide dark UI showing card slot, connection status, distance, energy drain, and target.
 */
public class WirelessTransceiverScreen extends AbstractContainerScreen<WirelessTransceiverMenu> {

    public WirelessTransceiverScreen(WirelessTransceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 166);
        this.inventoryLabelY = 73;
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

        // Card slot backdrop (at x = 15, y = 34, 18x18)
        extractor.fill(x + 15, y + 34, x + 33, y + 52, 0xFF1E1E1E);
        extractor.outline(x + 15, y + 34, 18, 18, 0xFF00AAFF); // Cyan outline for card slot

        // Info box backdrop (x = 38, y = 20, width = 131, height = 48)
        extractor.fill(x + 38, y + 20, x + 169, y + 68, 0xFF181818);
        extractor.outline(x + 38, y + 20, 131, 48, 0xFF1F804C);

        // Player Inventory backdrop (starts at y = 83)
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
        extractor.text(this.font, this.title, 8, 5, 0xFF66FFAA, false);

        // Card slot label
        extractor.text(this.font, Component.literal("Карта:"), 11, 23, 0xFF88CCEE, false);

        // Status text & colors
        int status = menu.getStatus();
        Component statusText = switch (status) {
            case 1 -> Component.literal("Статус: Активен");
            case 2 -> Component.literal("Статус: Другой мир!");
            case 3 -> Component.literal("Статус: Не найден");
            default -> Component.literal("Статус: Нет связи");
        };
        int statusColor = switch (status) {
            case 1 -> 0xFF55FF55;
            case 2 -> 0xFFFFAA00;
            case 3 -> 0xFFFF5555;
            default -> 0xFF888888;
        };
        extractor.text(this.font, statusText, 42, 24, statusColor, false);

        // Distance text
        int dist = menu.getDistance();
        String distStr;
        if (status == 1) {
            distStr = dist >= 0 ? dist + " блоков" : "Межмир.";
        } else {
            distStr = "---";
        }
        extractor.text(this.font, Component.literal("Дистанция: " + distStr), 42, 34, 0xFF88DDFF, false);

        // Energy drain text
        int drain = menu.getDrain();
        String drainStr = status == 1 ? drain + " FE/t" : "0 FE/t";
        extractor.text(this.font, Component.literal("Расход: " + drainStr), 42, 44, 0xFFFFDD55, false);

        // Target coordinates
        BlockPos target = menu.getTargetPos();
        String targetStr = (target.getX() != 0 || target.getY() != 0 || target.getZ() != 0)
                ? "[" + target.getX() + ", " + target.getY() + ", " + target.getZ() + "]"
                : "Не указана";
        extractor.text(this.font, Component.literal("Цель: " + targetStr), 42, 54, 0xFFAAAAAA, false);

        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }
}
