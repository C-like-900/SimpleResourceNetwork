package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.menu.*;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternStepScreen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** Recipe above, player inventory below, physical template operation in a separate card. */
public class PatternTerminalScreen extends AbstractContainerScreen<PatternTerminalMenu> {
    private static final int COLOR_TITLE = 0xFFE7BD6A;
    private static final int COLOR_HINT = 0xFF9BAAB8;
    private static final int COLOR_RESULT_TEXT = 0xFF8ACCB9;
    private static final int COLOR_PANEL = 0xFF25272D;
    private static final int COLOR_PANEL_BORDER = 0xFF59616B;
    private static final int COLOR_ACTIVE_MODE = 0xFF75B8C0;

    // Ghost samples occupy fixed menu indices even when crafting mode hides most of them.
    private static final int CRAFTING_INPUT_COUNT = 9;
    private static final int PROCESSING_INPUT_COUNT = 81;
    private static final int FIRST_RESULT_SLOT = 81;
    private static final int PROCESSING_RESULT_END = 108;
    private static final int BLANK_PATTERN_SLOT = 108;
    private static final int ENCODED_PATTERN_SLOT = 109;
    private static final int FIRST_PLAYER_SLOT = 110;
    private static final int MENU_SLOT_COUNT = 146;
    private static final int ACTION_ENCODE = 0;
    private static final int ACTION_CLEAR = 1;
    private static final int ACTION_TOGGLE_MODE = 2;
    private static final int MAX_ROW_OFFSET = 6;
    private static final int SCROLL_TRACK_Y = 68;
    private static final int SCROLL_THUMB_TRAVEL = 39;
    private static final int SCROLL_THUMB_HEIGHT = 15;

    private int inputRowOffset;
    private int outputRowOffset;
    private boolean lastProcessingMode;
    private boolean draggingInputs;
    private boolean draggingOutputs;
    private DarkButton craftModeButton;
    private DarkButton processingModeButton;
    private DarkButton encodeButton;
    private boolean ghostMousePressed;

    public PatternTerminalScreen(PatternTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PatternTerminalLayout.WIDTH, PatternTerminalLayout.HEIGHT);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    protected void init() {
        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
            WirelessTerminalTabs.add(
                    button -> addRenderableWidget(button),
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    1,
                    menu.getTerminalData());
        }
        craftModeButton =
                button(
                        "Верстак 3×3",
                        8,
                        26,
                        126,
                        () -> {
                            if (menu.isProcessingMode()) {
                                send(ACTION_TOGGLE_MODE);
                            }
                        });
        processingModeButton =
                button(
                        "Обработка",
                        140,
                        26,
                        126,
                        () -> {
                            if (!menu.isProcessingMode()) {
                                send(ACTION_TOGGLE_MODE);
                            }
                        });
        button("Сброс", 274, 26, 46, () -> send(ACTION_CLEAR))
                .setTooltip(
                        Tooltip.create(
                                Component.literal("Очистить образцы рецепта. Предметы в инвентаре не расходуются.")));
        encodeButton = button("Записать шаблон", 194, 190, 118, () -> send(ACTION_ENCODE));
        encodeButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "Записать рецепт в одну карточку. Ингредиенты в верхних слотах служат образцами и не"
                                        + " расходуются.")));
        syncLayout();
    }

    private DarkButton button(String value, int x, int y, int boxWidth, Runnable action) {
        return addRenderableWidget(
                DarkButton.builder(Component.literal(value), button -> action.run())
                        .bounds(leftPos + x, topPos + y, boxWidth, 18)
                        .build());
    }

    private void send(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private void syncLayout() {
        boolean processingMode = menu.isProcessingMode();
        if (lastProcessingMode != processingMode) {
            inputRowOffset = 0;
            outputRowOffset = 0;
            draggingInputs = false;
            draggingOutputs = false;
            lastProcessingMode = processingMode;
        }
        for (int i = 0; i < menu.slots.size(); i++) {
            var slotPosition = PatternTerminalLayout.position(i, processingMode, inputRowOffset, outputRowOffset);
            SlotPositioner.setSlotPosition(menu.slots.get(i), slotPosition.x(), slotPosition.y());
        }
        if (craftModeButton != null) {
            craftModeButton.active = processingMode;
            processingModeButton.active = !processingMode;
            encodeButton.active = canWrite();
        }
    }

    private boolean hasInput() {
        for (int i = 0; i < (menu.isProcessingMode() ? PROCESSING_INPUT_COUNT : CRAFTING_INPUT_COUNT); i++) {
            if (menu.slots.get(i).hasItem()) {
                return true;
            }
        }
        return false;
    }

    private boolean hasResult() {
        for (int i = FIRST_RESULT_SLOT;
                i < (menu.isProcessingMode() ? PROCESSING_RESULT_END : FIRST_RESULT_SLOT + 1);
                i++) {
            if (menu.slots.get(i).hasItem()) {
                return true;
            }
        }
        return false;
    }

    private boolean canWrite() {
        ItemStack card = menu.slots.get(BLANK_PATTERN_SLOT).getItem();
        return (card.is(ModItems.BLANK_PATTERN.get()) || card.is(ModItems.CRAFTING_PATTERN.get()))
                && !menu.slots.get(ENCODED_PATTERN_SLOT).hasItem()
                && hasInput()
                && hasResult();
    }

    private String status() {
        if (menu.slots.get(ENCODED_PATTERN_SLOT).hasItem()) {
            return "Заберите шаблон";
        }
        if (!menu.slots.get(BLANK_PATTERN_SLOT).hasItem()) {
            return "Нужна карточка";
        }
        if (!menu.slots.get(BLANK_PATTERN_SLOT).getItem().is(ModItems.BLANK_PATTERN.get())
                && !menu.slots.get(BLANK_PATTERN_SLOT).getItem().is(ModItems.CRAFTING_PATTERN.get())) {
            return "Замените карточку";
        }
        if (!hasInput()) {
            return "Задайте рецепт";
        }
        if (!hasResult()) {
            return menu.isProcessingMode() ? "Задайте результат" : "Рецепт не найден";
        }
        return "Готово к записи";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        syncLayout();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        syncLayout();
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        box(graphics, 0, 0, imageWidth, imageHeight, COLOR_PANEL, COLOR_PANEL_BORDER);
        graphics.fill(leftPos + 3, topPos + 3, leftPos + 325, topPos + 20, 0xFF191C22);
        box(graphics, 8, 50, 312, 78, 0xFF191D24, 0xFF39434F);
        box(graphics, 186, 132, 134, 96, 0xFF1A2026, 0xFF46535D);
        boolean processingMode = menu.isProcessingMode();
        for (int i = 0; i < PROCESSING_RESULT_END; i++) {
            var slotPosition = PatternTerminalLayout.position(i, processingMode, inputRowOffset, outputRowOffset);
            if (slotPosition.visible()) {
                box(
                        graphics,
                        slotPosition.x() - 1,
                        slotPosition.y() - 1,
                        18,
                        18,
                        0xFF101419,
                        i < FIRST_RESULT_SLOT ? 0xFF455360 : 0xFF5A8B86);
            }
        }
        if (processingMode) {
            scroll(graphics, 182, inputRowOffset, draggingInputs);
            scroll(graphics, 310, outputRowOffset, draggingOutputs);
        }
        for (int i = BLANK_PATTERN_SLOT; i < MENU_SLOT_COUNT; i++) {
            var slotPosition = PatternTerminalLayout.position(i, processingMode, inputRowOffset, outputRowOffset);
            box(
                    graphics,
                    slotPosition.x() - 1,
                    slotPosition.y() - 1,
                    18,
                    18,
                    0xFF15181D,
                    i < FIRST_PLAYER_SLOT ? 0xFF75AFA1 : 0xFF404650);
        }
        graphics.outline(leftPos + (processingMode ? 139 : 7), topPos + 25, 128, 20, COLOR_ACTIVE_MODE);
    }

    private void box(GuiGraphicsExtractor graphics, int x, int y, int boxWidth, int boxHeight, int fill, int edge) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + boxWidth, topPos + y + boxHeight, fill);
        graphics.outline(leftPos + x, topPos + y, boxWidth, boxHeight, edge);
    }

    private void scroll(GuiGraphicsExtractor graphics, int x, int value, boolean dragging) {
        graphics.fill(leftPos + x, topPos + 68, leftPos + x + 5, topPos + 122, 0xFF303A43);
        int scrollY = SCROLL_TRACK_Y + value * SCROLL_THUMB_TRAVEL / MAX_ROW_OFFSET;
        graphics.fill(
                leftPos + x,
                topPos + scrollY,
                leftPos + x + 5,
                topPos + scrollY + SCROLL_THUMB_HEIGHT,
                dragging ? 0xFF9BDDE0 : 0xFF668A96);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        text(graphics, "Стол кодирования", 8, 7, 290, COLOR_TITLE);
        graphics.outline(304, 4, 16, 14, 0xFF52616C);
        text(graphics, "?", 309, 7, 8, COLOR_RESULT_TEXT);
        text(graphics, menu.isProcessingMode() ? "Входы · образцы" : "Рецепт · образцы", 16, 54, 174, COLOR_HINT);
        text(graphics, "Результат", menu.isProcessingMode() ? 252 : 151, 54, 67, COLOR_RESULT_TEXT);
        text(graphics, "→", menu.isProcessingMode() ? 217 : 128, 88, 20, 0xFF82C9BC);
        text(graphics, playerInventoryTitle.getString(), 8, 133, 168, 0xFF9BA2AD);
        text(graphics, "Карточка шаблона", 194, 137, 118, 0xFFD1D8E0);
        text(graphics, "→", 233, 159, 18, 0xFF7C9EAA);
        text(graphics, "Вход", 204, 174, 42, 0xFF8D9BA6);
        text(graphics, "Готовый", 254, 174, 58, COLOR_RESULT_TEXT);
        text(graphics, status(), 194, 215, 118, canWrite() ? COLOR_RESULT_TEXT : 0xFFABB2BF);
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int maxWidth, int color) {
        if (font.width(value) > maxWidth) {
            value = font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width("…"))) + "…";
        }
        graphics.text(font, Component.literal(value), x, y, color, false);
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (inside(mouseX, mouseY, 304, 4, 16, 14)) {
            String info =
                    "Входы: ЛКМ — взять образец, перенести или поменять образцы местами. В пустой слот копируется"
                            + " предмет с настоящего курсора. ПКМ — очистить слот. СКМ — количество и настройки шага."
                            + " Настоящие предметы не расходуются."
                            + (menu.isProcessingMode()
                                    ? " Шаги идут слева направо, затем сверху вниз. Выходы переносятся так же, отдельно"
                                            + " от входов; СКМ по выходу меняет его количество (1–9999). Колёсико"
                                            + " прокручивает входы и выходы отдельно."
                                    : " Верстак: по одному предмету на ячейку.");
            graphics.setTooltipForNextFrame(
                    font, font.split(Component.literal(info), Math.min(280, width - 24)), mouseX, mouseY);
            return;
        }
        if (inside(mouseX, mouseY, 194, 211, 118, 15)) {
            graphics.setTooltipForNextFrame(
                    font,
                    font.split(
                            Component.literal(
                                    status()
                                            + ". Записанный шаблон загружает рецепт как образец. Можно изменить его и"
                                            + " записать заново в ту же карточку."),
                            260),
                    mouseX,
                    mouseY);
            return;
        }
        Slot sampleSlot = ghostSlotAt(mouseX, mouseY);
        if (sampleSlot != null && sampleSlot.index < PROCESSING_RESULT_END && sampleSlot.hasItem()) {
            PatternStep step = menu.getGhostStep(sampleSlot.index);
            List<Component> lines = new ArrayList<>();
            lines.add(sampleSlot.getItem().getHoverName());
            lines.add(Component.literal("Количество: " + sampleSlot.getItem().getCount()));
            if (menu.isProcessingMode() && sampleSlot.index < FIRST_RESULT_SLOT) {
                lines.add(Component.literal("Шаг " + (sampleSlot.index + 1) + ": " + step.mode().label()));
                if (step.sneaking()) {
                    lines.add(Component.literal("Красться: да"));
                }
                if (step.redstoneAfter()) {
                    lines.add(Component.literal("Сигнал редстоуна после шага"));
                }
                lines.add(
                        Component.literal("Цель: " + (step.target() == PatternStep.AUTO ? "авто" : step.target() + 1)));
            }
            lines.add(
                    Component.literal(
                            sampleSlot.index < FIRST_RESULT_SLOT
                                    ? "ЛКМ: перенести · ПКМ: удалить · СКМ: настройки"
                                    : menu.isProcessingMode()
                                            ? "ЛКМ: перенести · ПКМ: удалить · СКМ: количество"
                                            : "ЛКМ: перенести · ПКМ: удалить"));
            graphics.setTooltipForNextFrame(
                    font, lines.stream().map(Component::getVisualOrderText).toList(), mouseX, mouseY);
            return;
        }
        super.extractTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public void extractCarriedItem(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (menu.getGhostCursor().isEmpty()) {
            super.extractCarriedItem(graphics, mouseX, mouseY);
            return;
        }
        graphics.nextStratum();
        ItemStack sample = menu.getGhostCursor();
        graphics.item(sample, mouseX - 8, mouseY - 8);
        graphics.text(
                font, Component.literal(Integer.toString(sample.getCount())), mouseX + 4, mouseY + 4, 0xFF8ACCB9, true);
    }

    @Override
    protected void renderSlotContents(GuiGraphicsExtractor graphics, ItemStack stack, Slot slot, String count) {
        if (slot.index < PROCESSING_RESULT_END && !stack.isEmpty()) {
            int amount = stack.getCount();
            String label = amount <= 1 ? null : amount >= 1000 ? amount / 1000 + "k" : Integer.toString(amount);
            super.renderSlotContents(graphics, stack.copyWithCount(1), slot, label);
        } else {
            super.renderSlotContents(graphics, stack, slot, count);
        }
    }

    private Slot ghostSlotAt(double x, double y) {
        for (int i = 0; i < PROCESSING_RESULT_END; i++) {
            var position = PatternTerminalLayout.position(i, menu.isProcessingMode(), inputRowOffset, outputRowOffset);
            if (position.visible() && inside(x, y, position.x(), position.y(), 16, 16)) {
                return menu.slots.get(i);
            }
        }
        return null;
    }

    private boolean inside(double x, double y, int regionX, int regionY, int boxWidth, int boxHeight) {
        return x >= leftPos + regionX
                && x < leftPos + regionX + boxWidth
                && y >= topPos + regionY
                && y < topPos + regionY + boxHeight;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (menu.isProcessingMode() && inside(x, y, 8, 65, 312, 59)) {
            int scrollDirection = scrollY < 0 ? 1 : -1;
            if (x < leftPos + 205) {
                inputRowOffset = Math.clamp(inputRowOffset + scrollDirection, 0, MAX_ROW_OFFSET);
            } else {
                outputRowOffset = Math.clamp(outputRowOffset + scrollDirection, 0, MAX_ROW_OFFSET);
            }
            syncLayout();
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Slot ghost = ghostSlotAt(event.x(), event.y());
        if (ghost != null && event.button() == 2) {
            boolean canEdit =
                    ghost.hasItem()
                            && (ghost.index < FIRST_RESULT_SLOT
                                    || (menu.isProcessingMode() && ghost.index < PROCESSING_RESULT_END));
            if (canEdit) {
                minecraft.gui.pushScreenLayer(new PatternStepScreen(menu, ghost.index));
            }
            return true;
        }
        if (ghost != null && (event.button() == 0 || event.button() == 1)) {
            ghostMousePressed = true;
            // Bypass vanilla drag/quick-craft detection: only the menu's ghost cursor may move a sample.
            slotClicked(ghost, ghost.index, event.button(), ContainerInput.PICKUP);
            return true;
        }

        if (menu.isProcessingMode() && event.button() == 0) {
            draggingInputs = inside(event.x(), event.y(), 180, 66, 9, 58);
            draggingOutputs = inside(event.x(), event.y(), 308, 66, 9, 58);
            if (draggingInputs || draggingOutputs) {
                dragScroll(event.y());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void dragScroll(double y) {
        int row =
                Math.clamp(
                        (int)
                                Math.round(
                                        (y - topPos - (SCROLL_TRACK_Y + SCROLL_THUMB_HEIGHT / 2.0))
                                                / SCROLL_THUMB_TRAVEL
                                                * MAX_ROW_OFFSET),
                        0,
                        MAX_ROW_OFFSET);
        if (draggingInputs) {
            inputRowOffset = row;
        }
        if (draggingOutputs) {
            outputRowOffset = row;
        }
        syncLayout();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (ghostMousePressed) {
            return true;
        }
        if (draggingInputs || draggingOutputs) {
            dragScroll(event.y());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (ghostMousePressed) {
            ghostMousePressed = false;
            return true;
        }
        if (draggingInputs || draggingOutputs) {
            draggingInputs = false;
            draggingOutputs = false;
            return true;
        }
        return super.mouseReleased(event);
    }
}
