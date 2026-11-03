package io.github.c_like_900.simpleresourcenetwork.patterneditor;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Small modal: it edits recipe samples only and retains the underlying open server menu. */
public final class PatternStepScreen extends Screen {
    private static final int WIDTH = 292;
    private static final int HEIGHT = 230;
    private final PatternTerminalMenu menu;
    private final int slot;
    private final int revision;
    private final ItemStack sample;
    private final boolean processing;
    private PatternStep.Mode mode;
    private boolean redstone;
    private boolean sneaking;
    private EditBox amount;
    private EditBox target;
    private DarkButton save;
    private int left;
    private int top;

    public PatternStepScreen(PatternTerminalMenu menu, int slot) {
        super(Component.literal("Настройки образца"));
        this.menu = menu;
        this.slot = slot;
        this.revision = menu.editorRevision();
        this.sample = menu.slots.get(slot).getItem().copy();
        this.processing = menu.isProcessingMode();
        PatternStep step = menu.getGhostStep(slot);
        mode = step.mode();
        redstone = step.redstoneAfter();
        sneaking = step.sneaking();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        amount =
                addRenderableWidget(
                        new EditBox(font, left + 187, top + 49, 88, 18, Component.literal("Количество от 1 до 9999")));
        amount.setMaxLength(4);
        amount.setValue(Integer.toString(sample.getCount()));
        amount.setEditable(processing);
        amount.setTooltip(
                Tooltip.create(
                        Component.literal(
                                processing
                                        ? "Количество предметов для этого шага: 1–9999. Лимит стопки не ограничивает"
                                                + " образец."
                                        : "В каждой ячейке рецепта верстака всегда один предмет.")));
        DarkButton modeButton =
                addRenderableWidget(
                        DarkButton.builder(
                                        Component.literal(mode.label()),
                                        button -> {
                                            mode =
                                                    PatternStep.Mode.values()[
                                                            (mode.ordinal() + 1) % PatternStep.Mode.values().length];
                                            button.setMessage(Component.literal(mode.label()));
                                        })
                                .bounds(left + 12, top + 95, 268, 18)
                                .build());
        modeButton.active = processing;
        modeButton.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "Шаги идут слева направо, затем сверху вниз. Вставка передаёт предметы в машину;"
                                        + " ПКМ/ЛКМ использует предмет на её блоке.")));
        DarkButton sneak =
                addRenderableWidget(
                        DarkButton.builder(
                                        toggle("Красться", sneaking),
                                        button -> {
                                            sneaking = !sneaking;
                                            button.setMessage(toggle("Красться", sneaking));
                                        })
                                .bounds(left + 12, top + 119, 128, 18)
                                .build());
        sneak.active = processing;
        sneak.setTooltip(
                Tooltip.create(Component.literal("Выполнить ПКМ/ЛКМ с зажатым Shift. Для вставки не требуется.")));
        DarkButton signal =
                addRenderableWidget(
                        DarkButton.builder(
                                        toggle("Сигнал после", redstone),
                                        button -> {
                                            redstone = !redstone;
                                            button.setMessage(toggle("Сигнал после", redstone));
                                        })
                                .bounds(left + 146, top + 119, 134, 18)
                                .build());
        signal.active = processing;
        signal.setTooltip(
                Tooltip.create(
                        Component.literal("После успешного шага подать короткий сигнал редстоуна от интерфейса.")));
        target =
                addRenderableWidget(
                        new EditBox(font, left + 187, top + 146, 88, 18, Component.literal("Номер цели или авто")));
        target.setMaxLength(2);
        int initialTarget = menu.getGhostStep(slot).target();
        target.setValue(initialTarget == PatternStep.AUTO ? "" : Integer.toString(initialTarget + 1));
        target.setEditable(processing);
        target.setHint(Component.literal("авто"));
        target.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "Пусто — автоматический выбор. 1–64 — номер поставщика в списке хранилища."
                                        + " Номер сохраняется, даже если другой поставщик временно недоступен.")));
        save = button("Применить", 12, 200, 128, this::apply);
        button("Отмена", 152, 200, 128, this::onClose);
        setInitialFocus(amount);
        updateSave();
    }

    private static Component toggle(String name, boolean value) {
        return Component.literal(name + ": " + (value ? "да" : "нет"));
    }

    private DarkButton button(String label, int x, int y, int width, Runnable action) {
        return addRenderableWidget(
                DarkButton.builder(Component.literal(label), button -> action.run())
                        .bounds(left + x, top + y, width, 18)
                        .build());
    }

    private int amountValue() {
        try {
            return Integer.parseInt(amount.getValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int targetValue() {
        if (target.getValue().isBlank()) {
            return PatternStep.AUTO;
        }
        try {
            return Integer.parseInt(target.getValue()) - 1;
        } catch (NumberFormatException e) {
            return -2;
        }
    }

    private boolean unchanged() {
        return menu.editorRevision() == revision
                && menu.isProcessingMode() == processing
                && ItemStack.matches(menu.slots.get(slot).getItem(), sample);
    }

    private void updateSave() {
        int count = amountValue();
        int endpoint = targetValue();
        save.active =
                unchanged()
                        && count >= 1
                        && count <= 9999
                        && endpoint >= PatternStep.AUTO
                        && endpoint <= PatternStep.MAX_TARGET
                        && (target.getValue().isBlank() || endpoint >= 0);
    }

    private void apply() {
        updateSave();
        if (!save.active) {
            return;
        }
        PatternStep step = processing ? new PatternStep(mode, redstone, sneaking, targetValue()) : PatternStep.DEFAULT;
        ClientPacketDistributor.sendToServer(
                new PatternEditPayload(menu.containerId, revision, slot, sample, processing ? amountValue() : 1, step));
        onClose();
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.containerMenu != menu) {
            minecraft.gui.setScreen(null);
            return;
        }
        updateSave();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xC0101010);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF25272D);
        graphics.outline(left, top, WIDTH, HEIGHT, 0xFF75B8C0);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        label(graphics, "Образец · шаг " + (slot + 1), 12, 12, 0xFFE7BD6A);
        graphics.item(sample.copyWithCount(1), left + 12, top + 29);
        String name = font.plainSubstrByWidth(sample.getHoverName().getString(), WIDTH - 51);
        label(graphics, name, 35, 33, 0xFFE0E4EA);
        label(graphics, "Количество", 12, 54, 0xFFD1D8E0);
        label(
                graphics,
                processing ? "Действие этого шага" : "Действия доступны в режиме обработки",
                12,
                79,
                0xFF9BAAB8);
        label(graphics, "Цель (1–64 / авто)", 12, 151, 0xFFD1D8E0);
        String message =
                !unchanged()
                        ? "Рецепт изменился. Откройте окно заново."
                        : processing
                                ? "Настройки относятся только к этому образцу."
                                : "Верстак: один предмет в каждой ячейке.";
        int lineY = top + 173;
        for (var line : font.split(Component.literal(message), WIDTH - 24)) {
            graphics.text(font, line, left + 12, lineY, unchanged() ? 0xFF9BAAB8 : 0xFFFFA076, false);
            lineY += font.lineHeight;
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void label(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        graphics.text(font, Component.literal(text), left + x, top + y, color, false);
    }

    @Override
    public void onClose() {
        minecraft.gui.popScreenLayer();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
