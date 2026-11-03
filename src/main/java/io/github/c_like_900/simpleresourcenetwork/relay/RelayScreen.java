package io.github.c_like_900.simpleresourcenetwork.relay;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Compact per-block development screen. The displayed price remains visible in creative mode. */
public final class RelayScreen extends AbstractContainerScreen<RelayMenu> {
    private DarkButton buy;

    public RelayScreen(RelayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, RelayMenu.WIDTH, RelayMenu.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        buy =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Развить"),
                                        ignored -> {
                                            if (minecraft != null && minecraft.gameMode != null) {
                                                minecraft.gameMode.handleInventoryButtonClick(
                                                        menu.containerId, 100 + menu.level());
                                            }
                                        })
                                .bounds(leftPos + 12, topPos + 230, imageWidth - 24, 20)
                                .build());
        updateButton();
    }

    private void updateButton() {
        buy.active = menu.level() < RelayProgression.MAX_LEVEL && menu.validPrice() && menu.affordable();
        buy.setMessage(
                Component.literal(
                        menu.level() >= RelayProgression.MAX_LEVEL
                                ? "Максимум: 8 связей"
                                : "Открыть " + RelayProgression.capacity(menu.level() + 1) + " связи"));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButton();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF20252D);
        graphics.outline(leftPos, topPos, imageWidth, imageHeight, RelayChannel.fromId(menu.channel()).color());
        for (int row = 0; row < menu.priceCount(); row++) {
            graphics.fill(leftPos + 11, topPos + 47 + 18 * row, leftPos + 29, topPos + 65 + 18 * row, 0xFF11151B);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int color = RelayChannel.fromId(menu.channel()).color();
        graphics.text(font, title, 12, 8, color, false);
        graphics.text(
                font,
                "Канал: "
                        + RelayChannel.fromId(menu.channel()).label()
                        + " · Связей: "
                        + menu.connections()
                        + "/"
                        + menu.capacity(),
                12,
                22,
                0xFFE0E8F0,
                false);
        graphics.text(
                font,
                menu.level() >= RelayProgression.MAX_LEVEL
                        ? "Все уровни открыты"
                        : "Цена уровня "
                                + (menu.level() + 1)
                                + " ("
                                + RelayProgression.capacity(menu.level() + 1)
                                + " связи)",
                12,
                36,
                0xFF9EAEBE,
                false);
        for (int row = 0; row < menu.priceCount(); row++) {
            var item = menu.price(row);
            String count = menu.available(row) + "/" + item.getCount();
            int countX = imageWidth - 12 - font.width(count);
            String name = font.plainSubstrByWidth(item.getHoverName().getString(), countX - 40);
            graphics.text(font, name, 34, 52 + 18 * row, 0xFFE0E8F0, false);
            graphics.text(
                    font,
                    count,
                    countX,
                    52 + 18 * row,
                    menu.available(row) >= item.getCount() ? 0xFF77DD88 : 0xFFEEAA88,
                    false);
        }
        String status =
                menu.level() >= RelayProgression.MAX_LEVEL
                        ? "Развитие сохраняется при переносе блока"
                        : !menu.validPrice()
                                ? "Ошибка стоимости в конфигурации сервера"
                                : menu.creative()
                                        ? "Творческий режим: ресурсы не расходуются"
                                        : menu.affordable()
                                                ? "Ресурсов сети и инвентаря хватает"
                                                : "Недостаточно ресурсов в сети и инвентаре";
        graphics.text(font, status, 12, 216, 0xFF9EAEBE, false);
    }
}
