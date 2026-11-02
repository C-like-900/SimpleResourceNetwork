package io.github.c_like_900.simpleresourcenetwork.generator.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.text.NumberFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class MatterSynthesizerScreen extends AbstractContainerScreen<MatterSynthesizerMenu> {
    private static final int WIDTH = 360;
    private static final int HEIGHT = 248;
    private static final int PADDING = 12;
    private static final int SLOT_SIZE = 18;
    private static final int SAMPLE_X = 20;
    private static final int SAMPLE_Y = 40;
    private static final int INPUT_X = 20;
    private static final int OUTPUT_X = 310;
    private static final int BUFFER_Y = 136;
    private static final int PLAYER_X = 100;
    private static final int PLAYER_Y = 166;
    private static final int HOTBAR_Y = 224;
    private static final int BAR_Y = 79;
    private static final int BAR_HEIGHT = 14;
    private static final int BAR_WIDTH = WIDTH - PADDING * 2;
    private static final int BUTTON_Y = 132;
    private static final int DONATE_X = 60;
    private static final int DONATE_WIDTH = 140;
    private static final int PAUSE_X = 206;
    private static final int PAUSE_WIDTH = 94;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BACKGROUND = 0xFF25272E;
    private static final int PANEL = 0xFF181C23;
    private static final int BORDER = 0xFF535B67;
    private static final int TEXT = 0xFFE2EAF1;
    private static final int MUTED = 0xFF9AAAB8;
    private static final int ACCENT = 0xFF86D9CA;
    private static final int GOLD = 0xFFE7C680;
    private static final int ERROR = 0xFFE49A90;
    private static final int TRACK = 0xFF10151B;
    private static final int CONTRIBUTION_FILL = 0xFF315D61;
    private static final int UNLOCKED_FILL = 0xFF365F4E;
    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"));
    private DarkButton donateButton;
    private DarkButton pauseButton;

    public MatterSynthesizerScreen(MatterSynthesizerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        donateButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Внести из сети"),
                                        ignored -> sendAction(MatterSynthesizerMenu.BUTTON_DONATE_NETWORK))
                                .bounds(leftPos + DONATE_X, topPos + BUTTON_Y, DONATE_WIDTH, BUTTON_HEIGHT)
                                .build());
        pauseButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal("Пауза"),
                                        ignored -> sendAction(MatterSynthesizerMenu.BUTTON_PAUSE))
                                .bounds(leftPos + PAUSE_X, topPos + BUTTON_Y, PAUSE_WIDTH, BUTTON_HEIGHT)
                                .build());
        updateButtons();
    }

    private void sendAction(int action) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    private void updateButtons() {
        if (donateButton == null) {
            return;
        }
        donateButton.active =
                !menu.getSample().isEmpty() && !menu.isUnlocked() && !menu.isPaused() && menu.hasActiveNetwork();
        pauseButton.active = !menu.getSample().isEmpty();
        pauseButton.setMessage(Component.literal(menu.isPaused() ? "Продолжить" : "Пауза"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, WIDTH, HEIGHT, BACKGROUND);
        outline(graphics, 0, 0, WIDTH, HEIGHT, BORDER);
        fill(graphics, 2, 2, WIDTH - 4, 18, PANEL);
        fill(graphics, PADDING, 23, BAR_WIDTH, 38, PANEL);
        slot(graphics, SAMPLE_X, SAMPLE_Y, GOLD);
        slot(graphics, INPUT_X, BUFFER_Y, BORDER);
        slot(graphics, OUTPUT_X, BUFFER_Y, ACCENT);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(graphics, PLAYER_X + column * SLOT_SIZE, PLAYER_Y + row * SLOT_SIZE, BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, PLAYER_X + column * SLOT_SIZE, HOTBAR_Y, BORDER);
        }
        fill(graphics, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT, TRACK);
        int contributionWidth = filledWidth(menu.getContributed(), menu.getRequired(), BAR_WIDTH - 2);
        fill(
                graphics,
                PADDING + 1,
                BAR_Y + 1,
                contributionWidth,
                BAR_HEIGHT - 2,
                menu.isUnlocked() ? UNLOCKED_FILL : CONTRIBUTION_FILL);
        outline(graphics, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT, BORDER);
        fill(graphics, 244, 109, 104, 2, TRACK);
        fill(graphics, 244, 109, filledWidth(menu.getProgressTicks(), menu.getCycleTicks(), 104), 2, ACCENT);
    }

    private static int filledWidth(long current, long required, int width) {
        if (required <= 0) {
            return 0;
        }
        // Division first avoids overflow for legitimate Long.MAX_VALUE contribution requirements.
        return (int) Math.clamp((double) current / required * width, 0, width);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        text(graphics, title, PADDING, 7, TEXT);
        text(graphics, "Образец", PADDING + 2, 26, GOLD);
        if (menu.getSample().isEmpty()) {
            text(graphics, "?", SAMPLE_X + 5, SAMPLE_Y + 4, MUTED);
            text(graphics, "Нажмите предметом на слот образца", 48, 40, TEXT);
        } else {
            text(graphics, font.plainSubstrByWidth(menu.getSample().getHoverName().getString(), 292), 48, 40, TEXT);
        }
        String sampleHint =
                menu.getContributed() > 0 || menu.isUnlocked()
                        ? "Ресурс закреплён. Прогресс переносится с блоком."
                        : "Образец не тратится. Пустая рука — очистить.";
        text(graphics, sampleHint, 48, 52, MUTED);
        text(
                graphics,
                menu.isUnlocked() ? "Образец изучен — синтез открыт" : "Передано / требуется для открытия",
                PADDING,
                66,
                menu.isUnlocked() ? ACCENT : MUTED);
        String contribution = number(menu.getContributed()) + " / " + number(menu.getRequired());
        graphics.text(font, contribution, (WIDTH - font.width(contribution)) / 2, BAR_Y + 3, TEXT, false);
        text(graphics, status(), PADDING, 99, statusColor());
        rightText(graphics, "Цикл: " + menu.getProgressTicks() + " / " + menu.getCycleTicks() + " т.", 348, 99, MUTED);
        String energy = "FE: " + number(menu.getEnergy()) + " / " + number(menu.getEnergyCapacity());
        text(graphics, font.plainSubstrByWidth(energy, 218), PADDING, 113, GOLD);
        rightText(graphics, number(menu.getEnergyPerItem()) + " FE / шт.", 348, 113, MUTED);
        text(graphics, "Вклад", PADDING + 1, 125, MUTED);
        text(graphics, "Выход", OUTPUT_X - 5, 125, ACCENT);
        text(graphics, playerInventoryTitle, PLAYER_X, 155, MUTED);
        text(graphics, "Сеть", PADDING, 169, MUTED);
        text(
                graphics,
                menu.hasActiveNetwork() ? "Подключена" : "Не найдена",
                PADDING,
                182,
                menu.hasActiveNetwork() ? ACCENT : ERROR);
    }

    private String status() {
        return switch (menu.getStatus()) {
            case NO_SAMPLE -> "Выберите образец";
            case COLLECTING -> "Нужен вклад ресурсов";
            case READY -> "Синтез идёт";
            case PAUSED -> "Синтез приостановлен";
            case NO_ENERGY -> "Недостаточно FE";
            case OUTPUT_FULL -> "Освободите выход";
        };
    }

    private int statusColor() {
        return switch (menu.getStatus()) {
            case READY -> ACCENT;
            case NO_ENERGY, OUTPUT_FULL -> ERROR;
            default -> MUTED;
        };
    }

    private String number(long value) {
        return numbers.format(value).replace('\u00A0', ' ').replace('\u202F', ' ');
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractTooltip(graphics, mouseX, mouseY);
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (inside(x, y, 48, 52, 292, 9)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    "Образец остаётся у вас при выборе.",
                    "После первого вклада ресурс нельзя изменить или очистить.",
                    "Вклад и прогресс сохраняются при переносе блока.");
        } else if (inside(x, y, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    "Передано: " + number(menu.getContributed()),
                    "Требуется: " + number(menu.getRequired()),
                    "Вклад расходуется навсегда и открывает синтез этого образца.");
        } else if (inside(x, y, PADDING, 112, BAR_WIDTH, 11)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    "Энергия: " + number(menu.getEnergy()) + " / " + number(menu.getEnergyCapacity()) + " FE",
                    "Цена одного предмета: " + number(menu.getEnergyPerItem()) + " FE",
                    "Длительность цикла: " + number(menu.getCycleTicks()) + " т.");
        } else if (inside(x, y, DONATE_X, BUTTON_Y, DONATE_WIDTH, BUTTON_HEIGHT)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    "Внести выбранный ресурс из подключённой сети.",
                    "Сеть отдаст только недостающую часть вклада.",
                    menu.isPaused()
                            ? "Сначала продолжите работу синтезатора."
                            : menu.hasActiveNetwork()
                                    ? "Ресурсы будут израсходованы."
                                    : "Сначала подключите активную сеть.");
        } else if (inside(x, y, PAUSE_X, BUTTON_Y, PAUSE_WIDTH, BUTTON_HEIGHT)) {
            tooltip(graphics, mouseX, mouseY, "Остановить или продолжить синтез.", "Вклад и прогресс сохраняются.");
        } else if (menu.getCarried().isEmpty() && hoveredSlot != null && !hoveredSlot.hasItem()) {
            switch (hoveredSlot.index) {
                case 0 ->
                        tooltip(
                                graphics,
                                mouseX,
                                mouseY,
                                "Образец ресурса — призрачный слот.",
                                "Нажмите предметом: он останется у вас.",
                                "Пустая рука: очистить до первого вклада.");
                case 1 ->
                        tooltip(
                                graphics,
                                mouseX,
                                mouseY,
                                "Вклад для открытия синтеза.",
                                "Положите такой же ресурс, как в образце.",
                                "Предметы расходуются до заполнения шкалы.");
                case 2 ->
                        tooltip(
                                graphics,
                                mouseX,
                                mouseY,
                                "Готовый ресурс.",
                                "Заберите предметы, чтобы продолжить синтез.");
                default -> {}
            }
        }
    }

    private void tooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, String... lines) {
        List<Component> components = Arrays.stream(lines).<Component>map(Component::literal).toList();
        graphics.setTooltipForNextFrame(font, components, Optional.empty(), mouseX, mouseY);
    }

    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        text(graphics, Component.literal(value), x, y, color);
    }

    private void text(GuiGraphicsExtractor graphics, Component value, int x, int y, int color) {
        graphics.text(font, value, x, y, color, false);
    }

    private void rightText(GuiGraphicsExtractor graphics, String value, int right, int y, int color) {
        text(graphics, value, right - font.width(value), y, color);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private void outline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.outline(leftPos + x, topPos + y, width, height, color);
    }

    private void slot(GuiGraphicsExtractor graphics, int x, int y, int color) {
        fill(graphics, x - 1, y - 1, SLOT_SIZE, SLOT_SIZE, TRACK);
        outline(graphics, x - 1, y - 1, SLOT_SIZE, SLOT_SIZE, color);
    }
}
