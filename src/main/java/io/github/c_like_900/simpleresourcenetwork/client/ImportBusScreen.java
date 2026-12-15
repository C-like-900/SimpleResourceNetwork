package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.BusFilterUi;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.ImportBusMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Screen for the universal Import Bus with 9 multi-resource filter slots and quick essence toggles. */
public class ImportBusScreen extends AbstractContainerScreen<ImportBusMenu> {
    private DarkButton listModeButton;
    private DarkButton filterModeButton;
    private DarkButton redstoneModeButton;

    public ImportBusScreen(ImportBusMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 172);
        this.inventoryLabelY = 76;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        this.listModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(getListModeText(), b -> sendButton(0))
                                .bounds(x + 46, y + 17, 36, 14)
                                .build());
        this.listModeButton.setTooltip(
                net.minecraft.client.gui.components.Tooltip.create(Component.literal("Режим списка: Белый / Чёрный")));

        this.filterModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(getFilterModeText(), b -> sendButton(1))
                                .bounds(x + 84, y + 17, 40, 14)
                                .build());
        this.filterModeButton.setTooltip(
                net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal("Фильтрация предметов: Точно / Нечётко / По тегам")));

        this.redstoneModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(getRedstoneModeText(), b -> sendButton(2))
                                .bounds(x + 126, y + 17, 44, 14)
                                .build());
        this.redstoneModeButton.setTooltip(
                net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal("Редстоун: Игнор / При сигнале / Без сигнала")));
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (listModeButton != null) {
            listModeButton.setMessage(getListModeText());
        }
        if (filterModeButton != null) {
            filterModeButton.setMessage(getFilterModeText());
        }
        if (redstoneModeButton != null) {
            redstoneModeButton.setMessage(getRedstoneModeText());
        }
    }

    private Component getListModeText() {
        return menu.isBlacklist() ? Component.literal("Чёрный") : Component.literal("Белый");
    }

    private Component getFilterModeText() {
        return Component.literal(
                io.github.c_like_900.simpleresourcenetwork.network.FilterMatching.FilterMode.byId(menu.getFilterMode())
                        .getShortName());
    }

    private Component getRedstoneModeText() {
        return Component.literal(
                io.github.c_like_900.simpleresourcenetwork.network.FilterMatching.RedstoneMode.byId(
                                menu.getRedstoneMode())
                        .getShortName());
    }

    private void sendButton(int buttonId) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (BusFilterUi.handleMouseClicked(
                menu, leftPos, topPos, ImportBusMenu.FILTER_ROW_Y, event.x(), event.y(), event.button())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        int x = this.leftPos;
        int y = this.topPos;

        extractor.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B2B);
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF225577);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF203548);

        BusFilterUi.render(extractor, font, menu, x, y, ImportBusMenu.FILTER_ROW_Y, 0xFF337799, mouseX, mouseY);

        int startX = x + 7;
        int startY = y + ImportBusMenu.INVENTORY_START_Y - 1;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        int hotbarY = y + ImportBusMenu.HOTBAR_Y - 1;
        for (int col = 0; col < 9; col++) {
            int px = startX + col * 18;
            extractor.fill(px, hotbarY, px + 18, hotbarY + 18, 0xFF1E1E1E);
            extractor.outline(px, hotbarY, 18, 18, 0xFF555555);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        extractor.text(this.font, this.title, 8, 5, 0xFF60D0FF, false);
        extractor.text(this.font, Component.literal("Фильтр:"), 8, 20, 0xFFAAAAAA, false);
        extractor.text(
                this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        if (BusFilterUi.renderTooltip(
                extractor, font, menu, leftPos, topPos, ImportBusMenu.FILTER_ROW_Y, mouseX, mouseY)) {
            return;
        }
        super.extractTooltip(extractor, mouseX, mouseY);
    }
}
