package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.BusFilterUi;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.menu.StorageBusMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Screen for the universal Storage Bus. Manages storage priority and 9 universal resource filter slots. */
public class StorageBusScreen extends AbstractContainerScreen<StorageBusMenu> {
    private DarkButton listModeButton;
    private DarkButton filterModeButton;

    public StorageBusScreen(StorageBusMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 196);
        this.inventoryLabelY = 103;
    }

    @Override
    protected void init() {
        super.init();
        int x = this.leftPos;
        int y = this.topPos;

        this.addRenderableWidget(
                DarkButton.builder(Component.literal("-10"), b -> sendButton(0)).bounds(x + 7, y + 27, 30, 14).build());
        this.addRenderableWidget(
                DarkButton.builder(Component.literal("-1"), b -> sendButton(1)).bounds(x + 39, y + 27, 26, 14).build());
        this.addRenderableWidget(
                DarkButton.builder(Component.literal("+1"), b -> sendButton(2))
                        .bounds(x + 111, y + 27, 26, 14)
                        .build());
        this.addRenderableWidget(
                DarkButton.builder(Component.literal("+10"), b -> sendButton(3))
                        .bounds(x + 139, y + 27, 30, 14)
                        .build());

        this.listModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(getListModeText(), b -> sendButton(4))
                                .bounds(x + 7, y + 44, 78, 14)
                                .build());
        this.listModeButton.setTooltip(
                net.minecraft.client.gui.components.Tooltip.create(Component.literal("Режим списка: Белый / Чёрный")));

        this.filterModeButton =
                this.addRenderableWidget(
                        DarkButton.builder(getFilterModeText(), b -> sendButton(5))
                                .bounds(x + 89, y + 44, 80, 14)
                                .build());
        this.filterModeButton.setTooltip(
                net.minecraft.client.gui.components.Tooltip.create(
                        Component.literal("Фильтрация предметов: Точно / Нечётко / По тегам")));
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
    }

    private Component getListModeText() {
        return menu.isBlacklist() ? Component.literal("Чёрный список") : Component.literal("Белый список");
    }

    private Component getFilterModeText() {
        return Component.literal(
                "Режим: "
                        + io.github.c_like_900.simpleresourcenetwork.network.FilterMatching.FilterMode.byId(
                                        menu.getFilterMode())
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
                menu, leftPos, topPos, StorageBusMenu.FILTER_ROW_Y, event.x(), event.y(), event.button())) {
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
        extractor.outline(x, y, imageWidth, imageHeight, 0xFF1B6B40);
        extractor.outline(x + 1, y + 1, imageWidth - 2, imageHeight - 2, 0xFF181818);
        extractor.fill(x + 2, y + 2, x + imageWidth - 2, y + 15, 0xFF1B3D2B);

        extractor.fill(x + 67, y + 27, x + 109, y + 41, 0xFF181818);
        extractor.outline(x + 67, y + 27, 42, 14, 0xFF228850);

        BusFilterUi.render(extractor, font, menu, x, y, StorageBusMenu.FILTER_ROW_Y, 0xFF1F804C, mouseX, mouseY);

        int startX = x + 7;
        int startY = y + StorageBusMenu.INVENTORY_START_Y - 1;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int px = startX + col * 18;
                int py = startY + row * 18;
                extractor.fill(px, py, px + 18, py + 18, 0xFF1E1E1E);
                extractor.outline(px, py, 18, 18, 0xFF444444);
            }
        }

        int hotbarY = y + StorageBusMenu.HOTBAR_Y - 1;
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
        int textX = 67 + (42 - this.font.width(prioText)) / 2;
        extractor.text(this.font, Component.literal(prioText), textX, 30, 0xFF44FF99, false);
        extractor.text(this.font, Component.literal("Приоритет:"), 7, 16, 0xFFAAAAAA, false);
        extractor.text(
                this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFF888888, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
        if (BusFilterUi.renderTooltip(
                extractor, font, menu, leftPos, topPos, StorageBusMenu.FILTER_ROW_Y, mouseX, mouseY)) {
            return;
        }
        super.extractTooltip(extractor, mouseX, mouseY);
    }
}
