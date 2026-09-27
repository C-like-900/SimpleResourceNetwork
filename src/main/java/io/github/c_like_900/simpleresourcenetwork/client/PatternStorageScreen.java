package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.menu.PatternStorageMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Optional;

/**
 * Screen for Pattern Vault / Pattern Storage (Хранилище шаблонов).
 * Industrial 176x220 dark panel with orange accentuation and 2-page navigation (108 slots).
 */
public class PatternStorageScreen extends AbstractContainerScreen<PatternStorageMenu> {

    public PatternStorageScreen(PatternStorageMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 220);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 126;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        // Dark industrial chassis background (176 x 220)
        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2A2A2E);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF4A4A52);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF18181A);

        // Header bar (y=2..15)
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF202024);
        extractor.outline(x + 2, y + 2, imageWidth - 4, 13, 0xFF3E3E44);

        // Page navigation buttons in header (x=115..170, y=3..14)
        int curPage = menu.getCurrentPage() + 1;
        int prevBtnX = x + 120;
        int nextBtnX = x + 160;
        int btnY = y + 3;

        // Prev Button [<]
        boolean prevHover = mouseX >= prevBtnX && mouseX <= prevBtnX + 11 && mouseY >= btnY && mouseY <= btnY + 11;
        extractor.fill(prevBtnX, btnY, prevBtnX + 11, btnY + 11, prevHover ? 0xFF3E3E44 : 0xFF28282C);
        extractor.outline(prevBtnX, btnY, 11, 11, prevHover ? 0xFFFF9500 : 0xFF4A4A52);
        extractor.text(this.font, Component.literal("<"), prevBtnX + 3, btnY + 2, prevHover ? 0xFFFFAA00 : 0xFFCCCCCC, false);

        // Page text "1/2"
        String pageText = curPage + "/" + PatternStorageMenu.TOTAL_PAGES;
        extractor.text(this.font, Component.literal(pageText), x + 135, btnY + 2, 0xFFFF9500, false);

        // Next Button [>]
        boolean nextHover = mouseX >= nextBtnX && mouseX <= nextBtnX + 11 && mouseY >= btnY && mouseY <= btnY + 11;
        extractor.fill(nextBtnX, btnY, nextBtnX + 11, btnY + 11, nextHover ? 0xFF3E3E44 : 0xFF28282C);
        extractor.outline(nextBtnX, btnY, 11, 11, nextHover ? 0xFFFF9500 : 0xFF4A4A52);
        extractor.text(this.font, Component.literal(">"), nextBtnX + 3, btnY + 2, nextHover ? 0xFFFFAA00 : 0xFFCCCCCC, false);

        // 54 Pattern Slots (6 rows x 9 columns at y=17)
        int startX = x + 7;
        int startY = y + 17;
        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1A1A1E);
                extractor.outline(px, py, 18, 18, 0xFF3E3E44);
            }
        }

        // Player Inventory (3 rows x 9 columns at y=137)
        int invY = y + 137;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = invY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E22);
                extractor.outline(px, py, 18, 18, 0xFF35353C);
            }
        }

        // Player Hotbar (1 row x 9 columns at y=195)
        int hotbarY = y + 195;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E22);
            extractor.outline(px, hotbarY, 18, 18, 0xFF35353C);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFAA00, false);
        extractor.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (event.button() == 0) {
            int x = this.leftPos;
            int y = this.topPos;
            int prevBtnX = x + 120;
            int nextBtnX = x + 160;
            int btnY = y + 3;

            if (mouseX >= prevBtnX && mouseX <= prevBtnX + 11 && mouseY >= btnY && mouseY <= btnY + 11) {
                int newPage = (menu.getCurrentPage() - 1 + PatternStorageMenu.TOTAL_PAGES) % PatternStorageMenu.TOTAL_PAGES;
                menu.setPage(newPage);
                if (minecraft != null && minecraft.player != null) {
                    minecraft.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.0F);
                }
                return true;
            }

            if (mouseX >= nextBtnX && mouseX <= nextBtnX + 11 && mouseY >= btnY && mouseY <= btnY + 11) {
                int newPage = (menu.getCurrentPage() + 1) % PatternStorageMenu.TOTAL_PAGES;
                menu.setPage(newPage);
                if (minecraft != null && minecraft.player != null) {
                    minecraft.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.0F);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        super.extractTooltip(extractor, mouseX, mouseY);

        int x = this.leftPos;
        int y = this.topPos;
        int prevBtnX = x + 120;
        int nextBtnX = x + 160;
        int btnY = y + 3;

        if (mouseX >= prevBtnX && mouseX <= nextBtnX + 11 && mouseY >= btnY && mouseY <= btnY + 11) {
            extractor.setTooltipForNextFrame(this.font, List.of(
                    Component.literal("§6Страницы хранилища"),
                    Component.literal("§7Стр. " + (menu.getCurrentPage() + 1) + " из " + PatternStorageMenu.TOTAL_PAGES),
                    Component.literal("§8Всего слотов: 108 (по 54 на страницу)")
            ), Optional.empty(), mouseX, mouseY);
        }
    }
}
