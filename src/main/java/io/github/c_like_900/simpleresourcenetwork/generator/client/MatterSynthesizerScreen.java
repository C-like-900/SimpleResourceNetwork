package io.github.c_like_900.simpleresourcenetwork.generator.client;

import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BAR_HEIGHT;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BAR_WIDTH;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BAR_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BUFFER_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BUTTON_HEIGHT;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.BUTTON_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.CYCLE_BAR_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.CYCLE_WIDTH;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.CYCLE_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.CYCLE_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.DONATE_WIDTH;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.DONATE_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.HEIGHT;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.HOTBAR_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.INPUT_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.INVENTORY_CAPTION_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.OUTPUT_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.PADDING;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.PAUSE_WIDTH;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.PAUSE_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.PLAYER_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.PLAYER_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SAMPLE_NAME_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SAMPLE_NAME_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SAMPLE_X;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SAMPLE_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SLOT_CAPTION_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.SLOT_SIZE;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.STATUS_Y;
import static io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerLayout.WIDTH;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.text.NumberFormat;
import java.util.Arrays;
import java.util.Locale;

/** One compact window changes its information and controls when the server unlocks synthesis. */
public final class MatterSynthesizerScreen extends AbstractContainerScreen<MatterSynthesizerMenu> {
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
    private static final int ENERGY_FILL = 0xFF365F4E;
    private static final int CYCLE_BAR_HEIGHT = 3;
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
        boolean hasSample = !menu.getSample().isEmpty();
        boolean creative = isCreativePlayer();
        donateButton.visible = hasSample && !menu.isUnlocked();
        donateButton.active = donateButton.visible && (creative || (!menu.isPaused() && menu.hasActiveNetwork()));
        // A machine paused by an older interface must remain resumable during training.
        pauseButton.visible = hasSample && (menu.isUnlocked() || menu.isPaused());
        pauseButton.active = pauseButton.visible;
        pauseButton.setMessage(Component.literal(menu.isPaused() ? "Пуск" : "Пауза"));
    }

    private boolean isCreativePlayer() {
        return minecraft != null && minecraft.player != null && minecraft.player.isCreative();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        fill(graphics, 0, 0, WIDTH, HEIGHT, BACKGROUND);
        outline(graphics, 0, 0, WIDTH, HEIGHT, BORDER);
        fill(graphics, 2, 2, WIDTH - 4, 18, PANEL);
        fill(graphics, PADDING, 25, BAR_WIDTH, 27, PANEL);
        slot(graphics, SAMPLE_X, SAMPLE_Y, GOLD);
        if (menu.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()) {
            slot(graphics, INPUT_X, BUFFER_Y, BORDER);
        }
        if (menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive()) {
            slot(graphics, OUTPUT_X, BUFFER_Y, ACCENT);
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slot(graphics, PLAYER_X + column * SLOT_SIZE, PLAYER_Y + row * SLOT_SIZE, BORDER);
            }
        }
        for (int column = 0; column < 9; column++) {
            slot(graphics, PLAYER_X + column * SLOT_SIZE, HOTBAR_Y, BORDER);
        }
        if (menu.isUnlocked()) {
            drawBar(graphics, menu.getEnergy(), menu.getEnergyCapacity(), ENERGY_FILL);
            fill(graphics, CYCLE_X, CYCLE_BAR_Y, CYCLE_WIDTH, CYCLE_BAR_HEIGHT, TRACK);
            fill(
                    graphics,
                    CYCLE_X,
                    CYCLE_BAR_Y,
                    filledWidth(menu.getProgressTicks(), menu.getCycleTicks(), CYCLE_WIDTH),
                    CYCLE_BAR_HEIGHT,
                    ACCENT);
        } else if (!menu.getSample().isEmpty()) {
            drawBar(graphics, menu.getContributed(), menu.getRequired(), CONTRIBUTION_FILL);
        }
    }

    private void drawBar(GuiGraphicsExtractor graphics, long current, long required, int color) {
        fill(graphics, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT, TRACK);
        fill(graphics, PADDING + 1, BAR_Y + 1, filledWidth(current, required, BAR_WIDTH - 2), BAR_HEIGHT - 2, color);
        outline(graphics, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT, BORDER);
    }

    private static int filledWidth(long current, long required, int width) {
        if (required <= 0) {
            return 0;
        }
        // Division first avoids overflow for legitimate long contribution counters.
        return (int) Math.clamp((double) current / required * width, 0, width);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(graphics, title.getString(), PADDING, 7, BAR_WIDTH - 60, TEXT);
        rightLabel(graphics, menu.isUnlocked() ? "Синтез" : "Обучение", WIDTH - PADDING, 7, 54, ACCENT);
        if (menu.getSample().isEmpty()) {
            label(graphics, "?", SAMPLE_X + 5, SAMPLE_Y + 4, 10, MUTED);
            label(graphics, "Выберите образец", SAMPLE_NAME_X, SAMPLE_NAME_Y, WIDTH - PADDING - SAMPLE_NAME_X, TEXT);
            label(graphics, "Нажмите предметом на слот", PADDING, STATUS_Y, BAR_WIDTH, MUTED);
        } else {
            label(
                    graphics,
                    menu.getSample().getHoverName().getString(),
                    SAMPLE_NAME_X,
                    SAMPLE_NAME_Y,
                    WIDTH - PADDING - SAMPLE_NAME_X,
                    TEXT);
            if (menu.isUnlocked()) {
                drawSynthesisLabels(graphics);
            } else {
                label(
                        graphics,
                        menu.isPaused() ? "Обучение приостановлено" : "Внесите ресурс для обучения",
                        PADDING,
                        STATUS_Y,
                        BAR_WIDTH,
                        menu.isPaused() ? ERROR : MUTED);
                centeredLabel(
                        graphics,
                        number(menu.getContributed()) + " / " + number(menu.getRequired()),
                        BAR_Y + 2,
                        BAR_WIDTH - 6,
                        TEXT);
            }
        }
        if (menu.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()) {
            label(graphics, menu.isUnlocked() ? "Остаток" : "Вклад", 8, SLOT_CAPTION_Y, 43, MUTED);
        }
        if (menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive()) {
            rightLabel(graphics, "Выход", WIDTH - PADDING, SLOT_CAPTION_Y, 38, ACCENT);
        }
        label(graphics, playerInventoryTitle.getString(), PLAYER_X, INVENTORY_CAPTION_Y, 162, MUTED);
    }

    private void drawSynthesisLabels(GuiGraphicsExtractor graphics) {
        label(graphics, status(), PADDING, STATUS_Y, BAR_WIDTH, statusColor());
        centeredLabel(
                graphics,
                "FE: " + number(menu.getEnergy()) + " / " + number(menu.getEnergyCapacity()),
                BAR_Y + 2,
                BAR_WIDTH - 6,
                GOLD);
        label(
                graphics,
                "Цикл: " + menu.getProgressTicks() + "/" + menu.getCycleTicks() + " т.",
                CYCLE_X,
                CYCLE_Y,
                CYCLE_WIDTH,
                MUTED);
    }

    private String status() {
        return switch (menu.getStatus()) {
            case NO_SAMPLE -> "Выберите образец";
            case COLLECTING -> "Идёт обучение";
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
        int x = mouseX - leftPos, y = mouseY - topPos;
        if (inside(x, y, PADDING, 25, BAR_WIDTH, 27)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    menu.getSample().isEmpty()
                            ? "Образец ресурса — призрачный слот."
                            : menu.getSample().getHoverName().getString(),
                    menu.isUnlocked()
                            ? "Образец изучен. Синтез открыт навсегда."
                            : "Нажмите предметом: он останется у вас. До первого вклада образец можно очистить.",
                    "После первого вклада ресурс закреплён. Прогресс сохраняется при переносе блока.");
        } else if (inside(x, y, PADDING, BAR_Y, BAR_WIDTH, BAR_HEIGHT) && !menu.getSample().isEmpty()) {
            if (menu.isUnlocked()) {
                tooltip(
                        graphics,
                        mouseX,
                        mouseY,
                        "Локальная энергия: "
                                + number(menu.getEnergy())
                                + " / "
                                + number(menu.getEnergyCapacity())
                                + " FE",
                        "На один предмет: " + number(menu.getEnergyPerItem()) + " FE",
                        "Цикл: " + number(menu.getCycleTicks()) + " т.",
                        menu.hasActiveNetwork()
                                ? "Подключена активная сеть; доступ к её энергии зависит от настроек сервера."
                                : "Активная сеть не найдена. Можно подать энергию напрямую.");
            } else {
                tooltip(
                        graphics,
                        mouseX,
                        mouseY,
                        "Внесено: " + number(menu.getContributed()),
                        "Требуется: " + number(menu.getRequired()),
                        "Вклад расходуется навсегда и открывает синтез этого ресурса.");
            }
        } else if (donateButton.visible && inside(x, y, DONATE_X, BUTTON_Y, DONATE_WIDTH, BUTTON_HEIGHT)) {
            if (isCreativePlayer()) {
                tooltip(
                        graphics,
                        mouseX,
                        mouseY,
                        "Завершить обучение выбранного ресурса.",
                        "Производство после обучения требует энергии.");
            } else {
                tooltip(
                        graphics,
                        mouseX,
                        mouseY,
                        "Внести из сети только недостающий ресурс для обучения.",
                        menu.isPaused()
                                ? "Сначала нажмите «Пуск»."
                                : menu.hasActiveNetwork()
                                        ? "Сеть подключена. Внесённые ресурсы расходуются."
                                        : "Сначала подключите активную сеть.");
            }
        } else if (pauseButton.visible && inside(x, y, PAUSE_X, BUTTON_Y, PAUSE_WIDTH, BUTTON_HEIGHT)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    menu.isPaused() ? "Продолжить работу." : "Приостановить синтез.",
                    "Вклад и прогресс сохраняются.");
        } else if (menu.isUnlocked() && inside(x, y, CYCLE_X, BUTTON_Y, CYCLE_WIDTH, BUTTON_HEIGHT)) {
            tooltip(
                    graphics,
                    mouseX,
                    mouseY,
                    "Цикл: " + menu.getProgressTicks() + " / " + menu.getCycleTicks() + " т.",
                    "На один предмет: " + number(menu.getEnergyPerItem()) + " FE");
        } else if (menu.getCarried().isEmpty() && hoveredSlot != null && !hoveredSlot.hasItem()) {
            if (hoveredSlot.index == MatterSynthesizerMenu.INPUT_SLOT) {
                tooltip(graphics, mouseX, mouseY, "Вклад для обучения. Положите ресурс, выбранный в образце.");
            } else if (hoveredSlot.index == MatterSynthesizerMenu.OUTPUT_SLOT) {
                tooltip(graphics, mouseX, mouseY, "Готовый ресурс. Заберите предметы, чтобы продолжить синтез.");
            }
        }
    }

    private void tooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, String... lines) {
        int maximumWidth = Math.max(80, Math.min(280, width - 24));
        var components =
                Arrays.stream(lines)
                        .map(Component::literal)
                        .flatMap(line -> font.split(line, maximumWidth).stream())
                        .toList();
        graphics.setTooltipForNextFrame(font, components, mouseX, mouseY);
    }

    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private String fit(String value, int maximumWidth) {
        return font.width(value) <= maximumWidth
                ? value
                : font.plainSubstrByWidth(value, Math.max(0, maximumWidth - font.width("…"))) + "…";
    }

    private void label(GuiGraphicsExtractor graphics, String value, int x, int y, int maximumWidth, int color) {
        graphics.text(font, Component.literal(fit(value, maximumWidth)), x, y, color, false);
    }

    private void rightLabel(
            GuiGraphicsExtractor graphics, String value, int right, int y, int maximumWidth, int color) {
        String fitted = fit(value, maximumWidth);
        graphics.text(font, Component.literal(fitted), right - font.width(fitted), y, color, false);
    }

    private void centeredLabel(GuiGraphicsExtractor graphics, String value, int y, int maximumWidth, int color) {
        String fitted = fit(value, maximumWidth);
        graphics.text(font, Component.literal(fitted), (WIDTH - font.width(fitted)) / 2, y, color, false);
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
