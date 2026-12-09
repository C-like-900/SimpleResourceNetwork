package io.github.c_like_900.simpleresourcenetwork.entangled.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.EnergyModeButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.PatternPresentation;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.entangled.ProviderAddress;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** Nine ordered targets remain visible beside 54 templates, return buffer and player inventory. */
public final class EntangledPatternStorageScreen extends AbstractContainerScreen<EntangledPatternStorageMenu> {
    private static final int GREEN = 0xFF8CDB56;

    private EnergyModeButton energyModeButton;

    public EntangledPatternStorageScreen(EntangledPatternStorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 358, 270);
    }

    @Override
    protected void init() {
        super.init();
        this.energyModeButton =
                addRenderableWidget(
                        new EnergyModeButton(
                                this.leftPos + 226,
                                this.topPos + 248,
                                106,
                                15,
                                menu.getEnergyMode(),
                                menu.getEnergyTransferUpgradeLevel(),
                                button -> {
                                    if (this.minecraft != null && this.minecraft.gameMode != null) {
                                        this.minecraft.gameMode.handleInventoryButtonClick(
                                                this.menu.containerId,
                                                EntangledPatternStorageMenu.CYCLE_ENERGY_MODE_BUTTON);
                                    }
                                }));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.energyModeButton != null) {
            this.energyModeButton.updateState(menu.getEnergyMode(), menu.getEnergyTransferUpgradeLevel());
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF282C28);
        g.outline(x, y, imageWidth, imageHeight, 0xFF52654B);
        g.fill(x + 176, y + 4, x + 177, y + 266, 0xFF52654B);
        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                slot(g, x + 7 + col * 18, y + 23 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(g, x + 7 + col * 18, y + 149);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slot(g, x + 7 + col * 18, y + 185 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            slot(g, x + 7 + col * 18, y + 243);
        }
        arrow(g, x + 120, y + 5, "<", menu.patternPage() > 0);
        text(g, (menu.patternPage() + 1) + "/" + menu.patternPageCount(), x + 136, y + 8, GREEN);
        arrow(g, x + 158, y + 5, ">", menu.patternPage() + 1 < menu.patternPageCount());
        var rows = menu.storage().providerRows();
        int start = menu.providerPage() * 9;
        for (int row = 0; row < 9 && start + row < rows.size(); row++) {
            int index = start + row, py = y + 26 + row * 24;
            ProviderAddress address = rows.get(index);
            int targetNumber = menu.storage().providerTargetNumber(address);
            boolean online = menu.storage().isProviderConnected(address);
            g.fill(x + 183, py, x + 351, py + 22, 0xFF1C221C);
            text(
                    g,
                    clipped(
                            (targetNumber == 0 ? "Авто" : targetNumber)
                                    + ". "
                                    + address.pos().getX()
                                    + " "
                                    + address.pos().getY()
                                    + " "
                                    + address.pos().getZ(),
                            128),
                    x + 187,
                    py + 3,
                    online ? GREEN : 0xFF888888);
            text(
                    g,
                    clipped(address.dimension().identifier().getPath(), 126),
                    x + 187,
                    py + 13,
                    online ? 0xFFAAAAAA : 0xFF6A6A6A);
            arrow(g, x + 319, py + 4, "^", index > 0);
            arrow(g, x + 336, py + 4, "v", index + 1 < rows.size());
        }
        if (rows.isEmpty()) {
            var message = font.split(Component.translatable("gui.simple_resource_network.entangled_no_providers"), 154);
            for (int i = 0; i < message.size(); i++) {
                g.text(font, message.get(i), x + 188, y + 34 + i * 11, 0xFFAAAAAA, false);
            }
        }
        arrow(g, x + 184, y + 248, "<", menu.providerPage() > 0);
        text(g, (menu.providerPage() + 1) + "/" + menu.providerPageCount(), x + 204, y + 251, GREEN);
        arrow(g, x + 336, y + 248, ">", menu.providerPage() + 1 < menu.providerPageCount());
    }

    private void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF171C17);
        g.outline(x, y, 18, 18, 0xFF4B5547);
    }

    private void arrow(GuiGraphicsExtractor g, int x, int y, String label, boolean enabled) {
        g.fill(x, y, x + 13, y + 15, 0xFF353D31);
        g.outline(x, y, 13, 15, 0xFF52654B);
        text(g, label, x + 4, y + 4, enabled ? GREEN : 0xFF62685D);
    }

    private void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        g.text(font, Component.literal(text), x, y, color, false);
    }

    private String clipped(String text, int width) {
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, width - font.width("…")) + "…";
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        text(g, clipped(title.getString(), 110), 8, 8, GREEN);
        g.text(font, Component.translatable("gui.simple_resource_network.entangled_return"), 8, 138, 0xFFAAAAAA, false);
        g.text(font, playerInventoryTitle, 8, 174, 0xFFAAAAAA, false);
        g.text(font, Component.translatable("gui.simple_resource_network.entangled_order"), 184, 8, GREEN, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        double x = event.x() - leftPos, y = event.y() - topPos;
        if (inside(x, y, 120, 5, 13, 15)) {
            menu.setPatternPage(menu.patternPage() - 1);
            return true;
        }
        if (inside(x, y, 158, 5, 13, 15)) {
            menu.setPatternPage(menu.patternPage() + 1);
            return true;
        }
        if (inside(x, y, 184, 248, 13, 15)) {
            menu.setProviderPage(menu.providerPage() - 1);
            return true;
        }
        if (inside(x, y, 336, 248, 13, 15)) {
            menu.setProviderPage(menu.providerPage() + 1);
            return true;
        }
        for (int row = 0; row < 9; row++) {
            int index = menu.providerPage() * 9 + row;
            if (index >= menu.storage().providerRows().size()) {
                break;
            }
            int py = 30 + row * 24;
            if (inside(x, y, 319, py, 13, 15) || inside(x, y, 336, py, 13, 15)) {
                int delta = x < 336 ? 0 : 1;
                if (minecraft != null && minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(
                            menu.containerId, EntangledPatternStorageMenu.ORDER_BUTTON_START + index * 2 + delta);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private static boolean inside(double x, double y, int bx, int by, int width, int height) {
        return x >= bx && y >= by && x < bx + width && y < by + height;
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (this.energyModeButton != null && this.energyModeButton.isMouseOverArea(mouseX, mouseY)) {
            var wrapped =
                    EnergyModeButton.tooltip(menu.getEnergyMode(), menu.getEnergyTransferUpgradeLevel()).stream()
                            .flatMap(line -> font.split(line, Math.max(80, Math.min(280, width - 24))).stream())
                            .toList();
            g.setTooltipForNextFrame(font, wrapped, mouseX, mouseY);
            return;
        }
        if (inside(mouseX - leftPos, mouseY - topPos, 8, 5, 110, 15)) {
            g.setTooltipForNextFrame(font, List.of(title), Optional.empty(), mouseX, mouseY);
            return;
        }
        if (menu.getCarried().isEmpty()
                && hoveredSlot != null
                && hoveredSlot.index < EntangledPatternStorageMenu.PATTERN_SLOTS
                && hoveredSlot.hasItem()) {
            g.setTooltipForNextFrame(
                    font, PatternPresentation.tooltip(hoveredSlot.getItem()), Optional.empty(), mouseX, mouseY);
            return;
        }
        for (int row = 0; row < 9; row++) {
            int index = menu.providerPage() * 9 + row;
            if (index >= menu.storage().providerRows().size()) {
                break;
            }
            if (inside(mouseX - leftPos, mouseY - topPos, 183, 26 + row * 24, 168, 22)) {
                var address = menu.storage().providerRows().get(index);
                g.setTooltipForNextFrame(
                        font,
                        List.of(
                                Component.translatable(
                                        "gui.simple_resource_network.entangled_provider_number",
                                        menu.storage().providerTargetNumber(address) == 0
                                                ? "Авто"
                                                : menu.storage().providerTargetNumber(address)),
                                Component.literal(address.dimension().identifier().toString()),
                                Component.literal(address.pos().toShortString()),
                                Component.translatable(
                                        menu.storage().isProviderConnected(address)
                                                ? "gui.simple_resource_network.entangled_connected"
                                                : "gui.simple_resource_network.entangled_disconnected"),
                                Component.translatable("gui.simple_resource_network.entangled_order_help")),
                        Optional.empty(),
                        mouseX,
                        mouseY);
                return;
            }
        }
        super.extractTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderSlotContents(GuiGraphicsExtractor g, ItemStack stack, Slot slot, String count) {
        super.renderSlotContents(
                g,
                slot.index < EntangledPatternStorageMenu.PATTERN_SLOTS ? PatternPresentation.icon(stack) : stack,
                slot,
                slot.index < EntangledPatternStorageMenu.PATTERN_SLOTS ? null : count);
    }
}
