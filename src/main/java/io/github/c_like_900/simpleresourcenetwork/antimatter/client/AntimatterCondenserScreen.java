package io.github.c_like_900.simpleresourcenetwork.antimatter.client;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserMenu;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.text.NumberFormat;
import java.util.Locale;

/** A compact ordinary inventory with an explicit warning before the player fills its real slots. */
public final class AntimatterCondenserScreen extends AbstractContainerScreen<AntimatterCondenserMenu> {
    private static final int TEXT = 0xFFE2EAF1;
    private static final int MUTED = 0xFF9AAAB8;
    private static final int ACCENT = 0xFFC6A4F2;
    private static final int BORDER = 0xFF535B67;
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"));
    private DarkButton pauseButton;

    public AntimatterCondenserScreen(AntimatterCondenserMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, AntimatterCondenserMenu.WIDTH, AntimatterCondenserMenu.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        pauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Пауза"),
                                        ignored -> {
                                            if (minecraft != null && minecraft.gameMode != null) {
                                                minecraft.gameMode.handleInventoryButtonClick(
                                                        menu.containerId, AntimatterCondenserMenu.BUTTON_PAUSE);
                                            }
                                        })
                                .bounds(leftPos + 152, topPos + 112, 68, 18)
                                .build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        pauseButton.setMessage(Component.literal(menu.isPaused() ? "Пуск" : "Пауза"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, imageWidth, imageHeight, 0xFF25272E);
        outline(graphics, 0, 0, imageWidth, imageHeight, BORDER);
        fill(graphics, 2, 2, imageWidth - 4, 16, 0xFF181C23);
        for (int slot = 0; slot < AntimatterCondenserBlockEntity.INPUT_COUNT; slot++) {
            slot(graphics, AntimatterCondenserMenu.INPUT_X + slot * 18, AntimatterCondenserMenu.SLOT_Y, BORDER);
        }
        slot(graphics, AntimatterCondenserMenu.OUTPUT_X, AntimatterCondenserMenu.SLOT_Y, ACCENT);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(
                        graphics,
                        AntimatterCondenserMenu.PLAYER_X + column * 18,
                        AntimatterCondenserMenu.PLAYER_Y + row * 18,
                        BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, AntimatterCondenserMenu.PLAYER_X + column * 18, AntimatterCondenserMenu.HOTBAR_Y, BORDER);
        }
        fill(graphics, 84, 62, 96, 8, 0xFF10151B);
        int progressWidth =
                menu.getRequired() <= 0 ? 0 : (int) Math.clamp(94.0 * menu.getProgress() / menu.getRequired(), 0, 94);
        fill(graphics, 85, 63, progressWidth, 6, ACCENT);
        outline(graphics, 84, 62, 96, 8, BORDER);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, 8, 6, TEXT, false);
        graphics.text(font, "Сырьё уничтожается навсегда,", 8, 23, 0xFFE49A90, false);
        graphics.text(font, "Антиматерия проходит на выход.", 8, 34, 0xFFE49A90, false);
        graphics.text(font, "Вход", AntimatterCondenserMenu.INPUT_X, 46, MUTED, false);
        graphics.text(font, "Выход", AntimatterCondenserMenu.OUTPUT_X - 5, 46, ACCENT, false);
        String amount = numbers.format(menu.getProgress()) + " / " + numbers.format(menu.getRequired()) + " ед. вклада";
        graphics.text(font, amount, (imageWidth - font.width(amount)) / 2, 85, TEXT, false);
        graphics.text(
                font,
                menu.isPaused()
                        ? "Пауза"
                        : menu.isOutputFull()
                                ? "Освободите выход"
                                : "Предмет = " + menu.getCreditPerItem() + " ед. вклада",
                8,
                100,
                menu.isOutputFull() ? 0xFFE49A90 : MUTED,
                false);
        graphics.text(font, menu.getItemsPerTick() + " предм./такт", 8, 117, MUTED, false);
        graphics.text(font, playerInventoryTitle, AntimatterCondenserMenu.PLAYER_X, 138, MUTED, false);
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int border) {
        fill(graphics, x - 1, y - 1, 18, 18, 0xFF10151B);
        outline(graphics, x - 1, y - 1, 18, 18, border);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        fill(graphics, x, y, width, 1, color);
        fill(graphics, x, y + height - 1, width, 1, color);
        fill(graphics, x, y, 1, height, color);
        fill(graphics, x + width - 1, y, 1, height, color);
    }
}
