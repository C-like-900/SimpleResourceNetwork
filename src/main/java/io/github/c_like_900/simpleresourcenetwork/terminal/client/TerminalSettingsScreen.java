package io.github.c_like_900.simpleresourcenetwork.terminal.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalItemOwnership;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalActionPayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSnapshotPayload;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** Fixed-size pages keep development, rule overview and one unsaved rule editor separate. */
public class TerminalSettingsScreen extends AbstractContainerScreen<TerminalSettingsMenu> {
    private static final int WIDTH = 384;
    private static final int HEIGHT = 240;
    private static final int TEXT = 0xFFE4EAF0;
    private static final int MUTED = 0xFF99A8B6;
    private static final int ACCENT = 0xFF80DDE0;
    private static final int GOOD = 0xFF9DDAAC;
    private static final int WARN = 0xFFFFC67C;
    private static final int GRID_X = 14;
    private static final int GRID_Y = 84;
    private static final int SLOT_SIZE = 18;
    private static final int BRANCH_X = 8;
    private static final int BRANCH_Y = 64;
    private static final int BRANCH_WIDTH = 112;
    private static final int BRANCH_HEIGHT = 31;
    private static final int BRANCH_STEP = 34;
    private static final int PATH_X = 126;
    private static final int PATH_WIDTH = 250;
    private static final int NODE_Y = 87;
    private static final int NODE_WIDTH = 36;
    private static final int NODE_HEIGHT = 23;
    private static final int COST_X = 130;
    private static final int COST_Y = 165;
    private static final int COST_WIDTH = 136;
    private static final int COST_HEIGHT = 34;
    private static final int VISIBLE_COSTS = 2;
    private static final int COST_ITEM_X = 134;
    private static final int COST_ITEM_STEP = 66;
    private static final String[] MODES = {
        "Поддерживать N из сети", "В сеть: всё", "Оставлять N", "В сеть: по N за цикл"
    };
    private static final String[] MODE_HELP = {
        "Пополнять выбранный слот до N. Нужен точный образец предмета; лишнее остаётся в слоте.",
        "Отправлять в сеть всё содержимое слота, которое подходит под образец.",
        "Оставлять в слоте N предметов; весь избыток отправлять в сеть.",
        "Каждый цикл отправлять в сеть до N предметов из выбранного слота."
    };

    private enum Page {
        DEVELOPMENT,
        QUANTUM,
        EDITOR,
        MODE
    }

    private final Inventory inventory;
    private Page page;
    private TerminalUpgrade selectedUpgrade = TerminalUpgrade.CRAFTING;
    private int selectedLevel = -1;
    private int costOffset;
    private TerminalUpgrade costUpgrade;
    private int costLevel = -1;
    private int costRevision = -1;
    private List<TerminalSnapshotPayload.Cost> displayedCosts = List.of();
    private int replySerial;
    private int requestSerial;
    private int awaitingRequest;
    private int pendingTicks;
    private int pendingAction;
    private int editIndex;
    private int draftRevision;
    private int targetSlot;
    private int mode;
    private int sampleSource;
    private boolean ruleEnabled;
    private boolean pickingSample;
    private ItemStack sample = ItemStack.EMPTY;
    private String amount = "1";
    private String message = "";
    private EditBox amountBox;

    public TerminalSettingsScreen(TerminalSettingsMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
        this.inventory = inventory;
        page = menu.isQuantumPage() ? Page.QUANTUM : Page.DEVELOPMENT;
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        boolean withTabs = page == Page.DEVELOPMENT || page == Page.QUANTUM;
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!withTabs
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    protected void init() {
        readAmount();
        super.init();
        leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
        rebuild();
    }

    private void rebuild() {
        readAmount();
        clearWidgets();
        amountBox = null;
        if (page == Page.DEVELOPMENT || page == Page.QUANTUM) {
            button("Обновить", 294, 23, 82, this::refresh).active = !waiting();
            WirelessTerminalTabs.add(
                    this::addRenderableWidget,
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    page == Page.QUANTUM ? 4 : 3,
                    menu.getData());
            button("Закрыть", 296, 218, 80, this::onClose);
        }
        if (page == Page.DEVELOPMENT) {
            developmentWidgets();
        } else if (page == Page.QUANTUM) {
            quantumWidgets();
        } else if (page == Page.EDITOR) {
            editorWidgets();
        } else {
            for (int i = 0; i < MODES.length; i++) {
                int choice = i;
                tip(
                        button(
                                MODES[i],
                                14,
                                40 + i * 38,
                                356,
                                () -> {
                                    mode = choice;
                                    if (mode == QuantumRule.SUPPLY && sample.isEmpty()) {
                                        pickingSample = true;
                                    }
                                    show(Page.EDITOR);
                                }),
                        MODE_HELP[i]);
            }
            button("Назад", 14, 218, 96, () -> show(Page.EDITOR));
        }
    }

    private void developmentWidgets() {
        TerminalData data = menu.getData();
        int current = data.level(selectedUpgrade);
        if (selectedLevel < 0) {
            selectedLevel = Math.min(current + 1, selectedUpgrade.maxLevel());
        }
        synchronizeCostViewport();
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            int y = BRANCH_Y + upgrade.ordinal() * BRANCH_STEP;
            addRenderableWidget(
                    new DarkButton(
                            leftPos + BRANCH_X,
                            topPos + y,
                            BRANCH_WIDTH,
                            BRANCH_HEIGHT,
                            Component.literal(
                                    upgrade.title() + ", уровень " + data.level(upgrade) + " из " + upgrade.maxLevel()),
                            ignored -> {
                                selectedUpgrade = upgrade;
                                selectedLevel = Math.min(data.level(upgrade) + 1, upgrade.maxLevel());
                                rebuild();
                            }) {
                        @Override
                        protected void extractWidgetRenderState(
                                GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
                            drawBranch(graphics, upgrade, y, isHoveredOrFocused());
                        }
                    });
        }
        for (int level = 0; level <= selectedUpgrade.maxLevel(); level++) {
            int targetLevel = level;
            int x = nodeX(level);
            addRenderableWidget(
                    new DarkButton(
                            leftPos + x,
                            topPos + NODE_Y,
                            NODE_WIDTH,
                            NODE_HEIGHT,
                            Component.literal(
                                    selectedUpgrade.title() + ", уровень " + level + ", " + stageState(level, current)),
                            ignored -> {
                                selectedLevel = targetLevel;
                                rebuild();
                            }) {
                        @Override
                        protected void extractWidgetRenderState(
                                GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
                            drawStage(graphics, targetLevel, current, isHoveredOrFocused());
                        }
                    });
        }
        var quote = quote(selectedUpgrade, selectedLevel);
        String buyLabel =
                selectedLevel == 0
                        ? "Базовый"
                        : selectedLevel <= current
                                ? "Открыто"
                                : selectedLevel == current + 1
                                        ? "Открыть " + selectedLevel
                                        : "Сначала " + (current + 1);
        DarkButton buy =
                button(
                        buyLabel,
                        270,
                        179,
                        98,
                        () ->
                                send(
                                        TerminalActionPayload.BUY,
                                        selectedUpgrade.ordinal(),
                                        current,
                                        0,
                                        0,
                                        0,
                                        0,
                                        false,
                                        data.revision()));
        buy.active =
                !waiting()
                        && selectedLevel == current + 1
                        && current < selectedUpgrade.maxLevel()
                        && quote != null
                        && (menu.getState().freeUpgrades()
                                || (!quote.costs().isEmpty()
                                        && quote.costs().stream().allMatch(cost -> cost.available() >= cost.needed())));
        tip(
                buy,
                selectedLevel <= current
                        ? "Этот уровень уже открыт в данном терминале."
                        : selectedLevel > current + 1
                                ? "Сначала откройте уровень " + (current + 1) + " этой ветки."
                                : menu.getState().freeUpgrades()
                                        ? "В творческом режиме улучшение открывается бесплатно."
                                        : "Постоянное улучшение этого терминала. Оплата из инвентаря и привязанной"
                                                + " сети.");
    }

    private void quantumWidgets() {
        TerminalData data = menu.getData();
        DarkButton toggle =
                button(
                        data.quantumEnabled() ? "Автообмен: ВКЛ" : "Автообмен: ВЫКЛ",
                        234,
                        48,
                        142,
                        () ->
                                send(
                                        TerminalActionPayload.GLOBAL,
                                        0,
                                        0,
                                        0,
                                        0,
                                        0,
                                        0,
                                        !data.quantumEnabled(),
                                        data.revision()));
        toggle.active = !waiting() && data.ruleCapacity() > 0;
        tip(toggle, "При открытом контейнере или предмете на курсоре автообмен приостанавливается.");
        button("+ Добавить правило", 8, 194, 166, () -> edit(data.rules().size())).active =
                !waiting() && data.rules().size() < data.ruleCapacity();
    }

    private void editorWidgets() {
        button(MODES[mode] + "  >", 198, 48, 174, () -> show(Page.MODE));
        button(
                pickingSample ? "Выберите в инвентаре…" : "Выбрать образец",
                198,
                88,
                174,
                () -> {
                    pickingSample = !pickingSample;
                    rebuild();
                });
        tip(
                                button(
                                        "Любой предмет",
                                        198,
                                        110,
                                        100,
                                        () -> {
                                            sampleSource = TerminalActionPayload.ANY_SAMPLE;
                                            sample = ItemStack.EMPTY;
                                            pickingSample = false;
                                            rebuild();
                                        }),
                                "Без фильтра: принимать в сеть любой предмет в выбранном слоте.")
                        .active =
                mode != QuantumRule.SUPPLY;
        if (!menu.getCarried().isEmpty() && !(menu.getCarried().getItem() instanceof WirelessTerminalItem)) {
            tip(
                    button("С курсора", 302, 110, 70, () -> chooseSample(TerminalActionPayload.CURSOR_SAMPLE)),
                    "Взять точный образец с курсора. Сам предмет не расходуется.");
        }
        amountBox =
                addRenderableWidget(
                        new EditBox(font, leftPos + 300, topPos + 140, 72, 18, Component.literal("Количество")) {
                            @Override
                            public void insertText(String value) {
                                if (value.chars().allMatch(character -> character >= '0' && character <= '9')) {
                                    super.insertText(value);
                                }
                            }
                        });
        amountBox.setMaxLength(2);
        amountBox.setValue(amount);
        amountBox.active = mode != QuantumRule.DEPOSIT_ALL;
        amountBox.setTooltip(
                Tooltip.create(
                        Component.literal(
                                "От 0 до 99, в пределах размера стака образца. Для пополнения и"
                                        + " порции — не меньше 1.")));
        button(
                ruleEnabled ? "Правило: ВКЛ" : "Правило: ВЫКЛ",
                198,
                164,
                174,
                () -> {
                    ruleEnabled = !ruleEnabled;
                    rebuild();
                });
        button(
                "Отмена",
                8,
                218,
                90,
                () -> {
                    message = "Черновик отменён.";
                    show(Page.QUANTUM);
                });
        button("Сохранить", 282, 218, 94, this::saveRule).active = !waiting();
        if (editIndex < menu.getData().rules().size()) {
            button(
                                    "Удалить",
                                    104,
                                    218,
                                    76,
                                    () ->
                                            send(
                                                    TerminalActionPayload.DELETE_RULE,
                                                    editIndex,
                                                    0,
                                                    0,
                                                    0,
                                                    0,
                                                    0,
                                                    false,
                                                    draftRevision))
                            .active =
                    !waiting();
        }
    }

    private void edit(int index) {
        TerminalData data = menu.getData();
        editIndex = index;
        draftRevision = data.revision();
        QuantumRule rule = index < data.rules().size() ? data.rules().get(index) : null;
        targetSlot = rule == null ? firstUnusedSlot(data) : rule.slot();
        mode = rule == null ? QuantumRule.SUPPLY : rule.mode();
        amount = rule == null ? "1" : Integer.toString(rule.amount());
        sample = rule == null ? ItemStack.EMPTY : rule.filter().toStack();
        sampleSource = rule == null ? TerminalActionPayload.ANY_SAMPLE : TerminalActionPayload.EXISTING_SAMPLE;
        ruleEnabled = rule == null || rule.enabled();
        pickingSample = rule == null;
        message = "";
        show(Page.EDITOR);
    }

    private int firstUnusedSlot(TerminalData data) {
        for (int i = 0; i < 36; i++) {
            int slot = i;
            if (!(TerminalItemOwnership.getSlot(inventory.player, slot).getItem() instanceof WirelessTerminalItem)
                    && data.rules().stream().noneMatch(rule -> rule.slot() == slot)) {
                return i;
            }
        }
        return 40;
    }

    private void chooseSample(int source) {
        ItemStack actual =
                source == TerminalActionPayload.CURSOR_SAMPLE
                        ? menu.getCarried()
                        : TerminalItemOwnership.getSlot(inventory.player, source);
        if (actual.isEmpty() || actual.getItem() instanceof WirelessTerminalItem) {
            message = "Нужен предмет из инвентаря. Другой терминал выбрать нельзя.";
            return;
        }
        sampleSource = source;
        sample = actual.copyWithCount(1);
        pickingSample = false;
        message = "Образец выбран; предмет остаётся в инвентаре.";
        rebuild();
    }

    private void saveRule() {
        readAmount();
        int count;
        try {
            count = mode == QuantumRule.DEPOSIT_ALL ? 0 : Integer.parseInt(amount);
        } catch (NumberFormatException invalid) {
            message = "Введите количество от 0 до 99.";
            return;
        }
        if (count > QuantumRule.MAX_AMOUNT
                || count < 0
                || (!sample.isEmpty() && count > sample.getMaxStackSize())
                || ((mode == QuantumRule.SUPPLY || mode == QuantumRule.DEPOSIT_BATCH) && count == 0)) {
            message = "Количество выходит за пределы стака или должно быть больше нуля.";
            return;
        }
        if (mode == QuantumRule.SUPPLY && sample.isEmpty()) {
            pickingSample = true;
            message = "Для пополнения выберите точный образец в инвентаре.";
            rebuild();
            return;
        }
        send(
                TerminalActionPayload.SAVE_RULE,
                editIndex,
                0,
                targetSlot,
                mode,
                count,
                sampleSource,
                ruleEnabled,
                draftRevision);
    }

    private void send(
            int action,
            int index,
            int level,
            int target,
            int selectedMode,
            int count,
            int source,
            boolean enabled,
            int revision) {
        if (waiting()) {
            return;
        }
        awaitingRequest = ++requestSerial;
        pendingAction = action;
        pendingTicks = 0;
        message = "Ожидание ответа сервера…";
        ClientPacketDistributor.sendToServer(
                new TerminalActionPayload(
                        menu.containerId,
                        awaitingRequest,
                        revision,
                        action,
                        index,
                        level,
                        target,
                        selectedMode,
                        count,
                        source,
                        enabled));
        rebuild();
    }

    private void refresh() {
        send(TerminalActionPayload.REFRESH, 0, 0, 0, 0, 0, 0, false, menu.getData().revision());
    }

    private boolean waiting() {
        return awaitingRequest != 0;
    }

    private void readAmount() {
        if (amountBox != null) {
            amount = amountBox.getValue();
        }
    }

    private void show(Page next) {
        readAmount();
        page = next;
        rebuild();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (replySerial != menu.getReplySerial()) {
            replySerial = menu.getReplySerial();
            var state = menu.getState();
            if (state.request() == awaitingRequest && waiting()) {
                awaitingRequest = 0;
                message = state.message();
                if (state.accepted()
                        && (pendingAction == TerminalActionPayload.SAVE_RULE
                                || pendingAction == TerminalActionPayload.DELETE_RULE
                                || pendingAction == TerminalActionPayload.TOGGLE_RULE)) {
                    page = Page.QUANTUM;
                } else if (state.accepted() && pendingAction == TerminalActionPayload.BUY) {
                    selectedLevel = Math.min(state.data().level(selectedUpgrade) + 1, selectedUpgrade.maxLevel());
                } else if (!state.accepted()
                        && (page == Page.EDITOR || page == Page.MODE)
                        && draftRevision != state.data().revision()) {
                    // Reusing an index after a concurrent deletion could overwrite a different
                    // rule.
                    message += " Черновик в окне сохранён. Отмените и откройте правило заново.";
                }
            }
            rebuild();
        }
        if (waiting() && ++pendingTicks >= 100) {
            awaitingRequest = 0;
            message = "Ответ задерживается. Обновите данные перед повторной правкой.";
            rebuild();
        }
    }

    private TerminalSnapshotPayload.Quote quote(TerminalUpgrade upgrade, int targetLevel) {
        return menu.getState().quotes().stream()
                .filter(quote -> quote.upgrade() == upgrade.ordinal() && quote.nextLevel() == targetLevel)
                .findFirst()
                .orElse(null);
    }

    private void synchronizeCostViewport() {
        int revision = menu.getData().revision();
        var quote = quote(selectedUpgrade, selectedLevel);
        var costs = quote == null ? List.<TerminalSnapshotPayload.Cost>of() : quote.costs();
        boolean changed =
                costUpgrade != selectedUpgrade
                        || costLevel != selectedLevel
                        || costRevision != revision
                        || costs.size() != displayedCosts.size();
        // Incoming inventory counts must not interrupt browsing a long resource price.
        if (!changed) {
            for (int index = 0; index < costs.size(); index++) {
                var cost = costs.get(index);
                var previous = displayedCosts.get(index);
                if (cost.needed() != previous.needed()
                        || !ItemStack.isSameItemSameComponents(cost.item(), previous.item())) {
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            costOffset = 0;
        }
        costUpgrade = selectedUpgrade;
        costLevel = selectedLevel;
        costRevision = revision;
        displayedCosts = costs;
        costOffset = Math.clamp(costOffset, 0, Math.max(0, costs.size() - VISIBLE_COSTS));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (page == Page.DEVELOPMENT
                && scrollY != 0
                && inside(mouseX, mouseY, COST_X, COST_Y, COST_WIDTH, COST_HEIGHT)) {
            synchronizeCostViewport();
            var quote = quote(selectedUpgrade, selectedLevel);
            int count = quote == null ? 0 : quote.costs().size();
            costOffset = Math.clamp(costOffset + (scrollY < 0 ? 1 : -1), 0, Math.max(0, count - VISIBLE_COSTS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, 0, width, height, 0xC010141A, 0xE00A0C10);
        rect(graphics, 0, 0, WIDTH, HEIGHT, 0xFF222831);
        graphics.outline(leftPos, topPos, WIDTH, HEIGHT, 0xFF526575);
        rect(graphics, 1, 1, WIDTH - 2, 20, 0xFF14232D);
        text(
                graphics,
                page == Page.EDITOR
                        ? "Настройка правила " + (editIndex + 1)
                        : page == Page.MODE ? "Режим автообмена" : "Беспроводной контроллер",
                8,
                7,
                368,
                ACCENT);
        if (page == Page.DEVELOPMENT || page == Page.QUANTUM) {
            text(graphics, page == Page.DEVELOPMENT ? "Ветки терминала" : "Квантовые правила", 10, 29, 276, TEXT);
            String status =
                    menu.getState().accessible()
                            ? "Улучшения этого предмета · сеть доступна"
                            : menu.getState().bound()
                                    ? "Сеть недоступна · оплата из инвентаря"
                                    : "Оплата из инвентаря · Shift+ПКМ: привязать сеть";
            text(
                    graphics,
                    page == Page.QUANTUM ? menu.getState().quantumStatus() : status,
                    10,
                    page == Page.DEVELOPMENT ? 49 : 68,
                    364,
                    MUTED);
            if (page == Page.QUANTUM && inside(mouseX, mouseY, 10, 65, 364, 12)) {
                tooltip(
                        graphics,
                        List.of(
                                Component.literal(menu.getState().quantumStatus()),
                                Component.literal(status),
                                Component.literal("Автообмен работает после закрытия окна."),
                                Component.literal("При открытом контейнере или занятом курсоре переноса нет.")),
                        mouseX,
                        mouseY);
            }
        }
        if (page == Page.DEVELOPMENT) {
            drawDevelopment(graphics, mouseX, mouseY);
        } else if (page == Page.QUANTUM) {
            drawQuantum(graphics, mouseX, mouseY);
        } else if (page == Page.EDITOR) {
            drawEditor(graphics, mouseX, mouseY);
        } else {
            for (int i = 0; i < MODE_HELP.length; i++) {
                text(graphics, MODE_HELP[i], 18, 63 + i * 38, 348, MUTED);
            }
        }
        if (page != Page.MODE) {
            String footer =
                    message.isEmpty()
                            ? page == Page.DEVELOPMENT
                                    ? "Выберите ветку и уровень. Есть = инвентарь + сеть."
                                    : page == Page.QUANTUM
                                            ? menu.getState().accessible()
                                                    ? "Сеть доступна"
                                                    : menu.getState().bound()
                                                            ? "Сеть недоступна"
                                                            : "Нет привязки к сети"
                                            : "Автообмен работает после закрытия окна"
                            : message;
            int footerX = page == Page.QUANTUM ? 182 : 8;
            int footerY = page == Page.QUANTUM ? 199 : 207;
            int footerWidth = page == Page.QUANTUM ? 194 : 368;
            text(graphics, footer, footerX, footerY, footerWidth, message.isEmpty() ? MUTED : WARN);
            if (inside(mouseX, mouseY, footerX, footerY - 3, footerWidth, 12)) {
                tooltip(graphics, List.of(Component.literal(footer)), mouseX, mouseY);
            }
        }
    }

    private void drawDevelopment(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TerminalData data = menu.getData();
        int current = data.level(selectedUpgrade);
        rect(graphics, PATH_X, 64, PATH_WIDTH, 136, 0xFF19212A);
        text(
                graphics,
                selectedUpgrade.title() + " · " + current + "/" + selectedUpgrade.maxLevel(),
                134,
                69,
                234,
                TEXT);
        for (int level = 1; level <= selectedUpgrade.maxLevel(); level++) {
            int previousEnd = nodeX(level - 1) + NODE_WIDTH;
            int nextStart = nodeX(level);
            int color = level <= current ? GOOD : 0xFF4B5B68;
            rect(graphics, previousEnd + 1, NODE_Y + 11, nextStart - previousEnd - 2, 2, color);
            text(graphics, ">", nextStart - 10, NODE_Y + 8, 8, color);
        }
        for (int level = 0; level <= selectedUpgrade.maxLevel(); level++) {
            int x = nodeX(level);
            text(graphics, stageState(level, current), x - 9, 114, 56, stageColor(level, current));
            if (inside(mouseX, mouseY, x, NODE_Y, NODE_WIDTH, NODE_HEIGHT)) {
                tooltip(
                        graphics,
                        List.of(
                                Component.literal(selectedUpgrade.title() + ": уровень " + level),
                                Component.literal(stageState(level, current)),
                                Component.literal(stageEffect(selectedUpgrade, level)),
                                Component.literal(stageHelp(selectedUpgrade, level))),
                        mouseX,
                        mouseY);
            }
        }
        text(graphics, "Уровень " + selectedLevel + " · " + stageState(selectedLevel, current), 134, 129, 234, ACCENT);
        text(graphics, stageEffect(selectedUpgrade, selectedLevel), 134, 143, 234, TEXT);
        text(graphics, stageHelp(selectedUpgrade, selectedLevel), 134, 155, 234, MUTED);
        if (inside(mouseX, mouseY, 134, 127, 234, 37)) {
            tooltip(
                    graphics,
                    List.of(
                            Component.literal(stageEffect(selectedUpgrade, selectedLevel)),
                            Component.literal(stageHelp(selectedUpgrade, selectedLevel))),
                    mouseX,
                    mouseY);
        }
        drawStageCost(graphics, mouseX, mouseY, current);
    }

    private void drawBranch(GuiGraphicsExtractor graphics, TerminalUpgrade upgrade, int y, boolean hovered) {
        int level = menu.getData().level(upgrade);
        boolean selected = selectedUpgrade == upgrade;
        rect(
                graphics,
                BRANCH_X,
                y,
                BRANCH_WIDTH,
                BRANCH_HEIGHT,
                selected ? 0xFF2A434D : hovered ? 0xFF29343E : 0xFF191F27);
        graphics.outline(
                leftPos + BRANCH_X,
                topPos + y,
                BRANCH_WIDTH,
                BRANCH_HEIGHT,
                selected ? ACCENT : hovered ? 0xFF8195A5 : 0xFF455360);
        rect(graphics, BRANCH_X, y, 2, BRANCH_HEIGHT, selected ? ACCENT : level > 0 ? GOOD : 0xFF647486);
        text(graphics, upgrade.title(), BRANCH_X + 6, y + 5, BRANCH_WIDTH - 12, selected ? TEXT : MUTED);
        String progress =
                level + " / " + upgrade.maxLevel() + (level == upgrade.maxLevel() ? " · готово" : " · развитие");
        text(graphics, progress, BRANCH_X + 6, y + 18, BRANCH_WIDTH - 12, level == upgrade.maxLevel() ? GOOD : MUTED);
    }

    private void drawStage(GuiGraphicsExtractor graphics, int level, int current, boolean hovered) {
        int x = nodeX(level);
        boolean selected = selectedLevel == level;
        int color = stageColor(level, current);
        int background = level < current ? 0xFF284438 : level == current ? 0xFF28535B : 0xFF111923;
        rect(graphics, x, NODE_Y, NODE_WIDTH, NODE_HEIGHT, hovered ? 0xFF344753 : background);
        graphics.outline(leftPos + x, topPos + NODE_Y, NODE_WIDTH, NODE_HEIGHT, selected ? 0xFFFFFFFF : color);
        if (selected) {
            rect(graphics, x + 2, NODE_Y + NODE_HEIGHT - 3, NODE_WIDTH - 4, 1, ACCENT);
        }
        graphics.centeredText(
                font,
                Component.literal(Integer.toString(level)),
                leftPos + x + NODE_WIDTH / 2,
                topPos + NODE_Y + 8,
                color);
    }

    private void drawStageCost(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int current) {
        synchronizeCostViewport();
        var quote = quote(selectedUpgrade, selectedLevel);
        if (selectedLevel <= current) {
            text(
                    graphics,
                    current == selectedUpgrade.maxLevel() && selectedLevel == current
                            ? "Ветка завершена"
                            : "Уровень уже открыт",
                    134,
                    178,
                    132,
                    GOOD);
            return;
        }
        if (quote == null || quote.costs().isEmpty()) {
            text(graphics, "Цена недоступна", 134, 178, 132, WARN);
            return;
        }
        text(graphics, "Есть / нужно", COST_ITEM_X, 169, 77, MUTED);
        for (int i = 0; i < VISIBLE_COSTS && costOffset + i < quote.costs().size(); i++) {
            var cost = quote.costs().get(costOffset + i);
            int x = COST_ITEM_X + i * COST_ITEM_STEP;
            graphics.item(cost.item(), leftPos + x, topPos + 181);
            text(
                    graphics,
                    compactCount(cost.available()) + "/" + compactCount(cost.needed()),
                    x + 18,
                    185,
                    46,
                    cost.available() >= cost.needed() ? GOOD : WARN);
        }
        if (quote.costs().size() > VISIBLE_COSTS) {
            text(
                    graphics,
                    (costOffset + 1)
                            + "–"
                            + Math.min(quote.costs().size(), costOffset + VISIBLE_COSTS)
                            + "/"
                            + quote.costs().size()
                            + " ↕",
                    214,
                    169,
                    50,
                    ACCENT);
        }
        if (inside(mouseX, mouseY, COST_X, COST_Y, COST_WIDTH, COST_HEIGHT)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Цена уровня " + selectedLevel + ": есть / нужно"));
            lines.add(Component.literal("Доступно суммарно в инвентаре и сети."));
            if (menu.getState().freeUpgrades()) {
                lines.add(Component.literal("В творческом режиме ресурсы не расходуются. Показана полная цена."));
            }
            if (quote.costs().size() > VISIBLE_COSTS) {
                lines.add(Component.literal("Колёсико над ценой прокручивает ресурсы."));
            }
            for (var cost : quote.costs()) {
                lines.add(cost.item().getHoverName().copy().append(": " + cost.available() + " / " + cost.needed()));
            }
            if (selectedLevel > current + 1) {
                lines.add(Component.literal("Покупка после открытия уровня " + (selectedLevel - 1) + "."));
            }
            tooltip(graphics, lines, mouseX, mouseY);
        }
    }

    private int nodeX(int level) {
        return selectedUpgrade.maxLevel() == 1 ? 158 + level * 140 : 139 + level * 62;
    }

    private static int stageColor(int level, int current) {
        return level < current ? GOOD : level == current ? ACCENT : level == current + 1 ? WARN : MUTED;
    }

    private static String stageState(int level, int current) {
        return level < current ? "Пройден" : level == current ? "Текущий" : level == current + 1 ? "След." : "Закрыт";
    }

    private static String stageEffect(TerminalUpgrade upgrade, int level) {
        if (level == 0) {
            return upgrade == TerminalUpgrade.QUANTUM ? "Автообмен закрыт" : "Базовый терминал";
        }
        return switch (upgrade) {
            case CRAFTING -> "Верстак 3×3";
            case PATTERNS -> "Создание и изменение шаблонов";
            case JOBS -> "Запуск и контроль автокрафта";
            case QUANTUM -> (level == 1 ? "1 правило" : level == 2 ? "4 правила" : "9 правил") + " автообмена";
        };
    }

    private static String stageHelp(TerminalUpgrade upgrade, int level) {
        if (level == 0) {
            return upgrade == TerminalUpgrade.QUANTUM ? "Откройте уровень 1 этой ветки" : "Хранение и поиск ресурсов";
        }
        return switch (upgrade) {
            case CRAFTING -> "Во вкладке «Ресурсы»";
            case PATTERNS -> "Во вкладке «Шаблоны»";
            case JOBS -> "Во вкладке «Заказы автокрафта»";
            case QUANTUM -> "Выбор слота, образца и режима";
        };
    }

    private static String compactCount(int count) {
        return count < 1_000
                ? Integer.toString(count)
                : count < 1_000_000 ? (count / 1_000) + "k" : (count / 1_000_000) + "M";
    }

    private void drawQuantum(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TerminalData data = menu.getData();
        text(graphics, "Правила: " + data.rules().size() + " / " + data.ruleCapacity(), 10, 53, 214, TEXT);
        if (data.rules().isEmpty()) {
            text(
                    graphics,
                    data.ruleCapacity() == 0
                            ? "Откройте квантовую связь на странице «Развитие»."
                            : "Добавьте правило, выберите слот и режим обмена.",
                    14,
                    111,
                    354,
                    MUTED);
        }
        for (int i = 0; i < data.rules().size(); i++) {
            QuantumRule rule = data.rules().get(i);
            int y = 80 + i * 12;
            rect(graphics, 8, y, 368, 11, inside(mouseX, mouseY, 8, y, 368, 11) ? 0xFF334C59 : 0xFF19212A);
            rect(graphics, 9, y + 2, 2, 7, rule.enabled() ? GOOD : 0xFF666E78);
            text(graphics, slotName(rule.slot()), 15, y + 2, 92, rule.enabled() ? TEXT : MUTED);
            String sampleName = rule.filter().isEmpty() ? "любой" : rule.filter().toStack().getHoverName().getString();
            text(
                    graphics,
                    MODES[rule.mode()]
                            + (rule.mode() == QuantumRule.DEPOSIT_ALL ? "" : " " + rule.amount())
                            + " · "
                            + sampleName,
                    110,
                    y + 2,
                    252,
                    TEXT);
            if (inside(mouseX, mouseY, 8, y, 368, 11)) {
                tooltip(
                        graphics,
                        List.of(
                                Component.literal("ЛКМ: настроить; ПКМ: включить / выключить"),
                                Component.literal(slotName(rule.slot()) + ": " + sampleName),
                                Component.literal(MODE_HELP[rule.mode()]),
                                Component.literal(rule.enabled() ? "Правило включено" : "Правило выключено")),
                        mouseX,
                        mouseY);
            }
        }
    }

    private void drawEditor(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        text(graphics, pickingSample ? "Выбор образца" : "Выбор слота", 14, 48, 174, ACCENT);
        text(graphics, pickingSample ? "Нажмите предмет в инвентаре" : "Нажмите ячейку для обмена", 14, 64, 176, MUTED);
        for (int visual = 0; visual < 36; visual++) {
            int slot = visual < 27 ? visual + 9 : visual - 27;
            drawSlot(
                    graphics,
                    mouseX,
                    mouseY,
                    slot,
                    GRID_X + (visual % 9) * SLOT_SIZE,
                    GRID_Y + (visual / 9) * SLOT_SIZE + (visual >= 27 ? 4 : 0));
        }
        drawSlot(graphics, mouseX, mouseY, 40, GRID_X, 166);
        text(graphics, "Вторая рука", 38, 171, 144, MUTED);
        text(graphics, slotName(targetSlot), 14, 191, 176, GOOD);
        text(graphics, "Образец · предмет не расходуется", 198, 76, 174, MUTED);
        text(graphics, "Количество N", 198, 145, 98, MUTED);
        if (!sample.isEmpty()) {
            graphics.item(sample, leftPos + 200, topPos + 186);
        }
        String sampleName =
                sample.isEmpty()
                        ? mode == QuantumRule.SUPPLY ? "Выберите образец" : "Любой предмет"
                        : sample.getHoverName().getString();
        text(graphics, sampleName, sample.isEmpty() ? 198 : 220, 190, sample.isEmpty() ? 174 : 152, TEXT);
        if (inside(mouseX, mouseY, 198, 184, 174, 18)) {
            tooltip(
                    graphics,
                    List.of(Component.literal(sampleName), Component.literal(MODE_HELP[mode])),
                    mouseX,
                    mouseY);
        }
    }

    private void drawSlot(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int slot, int x, int y) {
        rect(graphics, x, y, 18, 18, targetSlot == slot ? 0xFF3E7F86 : 0xFF101820);
        graphics.outline(leftPos + x, topPos + y, 18, 18, inside(mouseX, mouseY, x, y, 18, 18) ? ACCENT : 0xFF4B5B68);
        ItemStack stack = TerminalItemOwnership.getSlot(inventory.player, slot);
        if (!stack.isEmpty()) {
            graphics.item(stack, leftPos + x + 1, topPos + y + 1);
        }
        if (inside(mouseX, mouseY, x, y, 18, 18)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(slotName(slot)));
            if (!stack.isEmpty()) {
                lines.add(stack.getHoverName());
            }
            lines.add(Component.literal(pickingSample ? "Выбрать как точный образец" : "Использовать этот слот"));
            tooltip(graphics, lines, mouseX, mouseY);
        }
    }

    private static String slotName(int slot) {
        return slot == 40 ? "Вторая рука" : slot < 9 ? "Панель: " + (slot + 1) : "Инвентарь: " + (slot - 8);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {}

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if ((event.button() == 0 || event.button() == 1)
                && !waiting()
                && page == Page.QUANTUM
                && inside(event.x(), event.y(), 8, 80, 368, 108)) {
            int index = (int) (event.y() - topPos - 80) / 12;
            if (index < menu.getData().rules().size()) {
                if (event.button() == 1) {
                    send(
                            TerminalActionPayload.TOGGLE_RULE,
                            index,
                            0,
                            0,
                            0,
                            0,
                            0,
                            !menu.getData().rules().get(index).enabled(),
                            menu.getData().revision());
                } else {
                    edit(index);
                }
            }
            return true;
        }
        if (event.button() == 0 && !waiting()) {
            if (page == Page.EDITOR) {
                int slot = clickedInventorySlot(event.x(), event.y());
                if (slot >= 0) {
                    if (pickingSample) {
                        chooseSample(slot);
                    } else {
                        targetSlot = slot;
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private int clickedInventorySlot(double x, double y) {
        for (int visual = 0; visual < 36; visual++) {
            if (inside(
                    x,
                    y,
                    GRID_X + (visual % 9) * SLOT_SIZE,
                    GRID_Y + (visual / 9) * SLOT_SIZE + (visual >= 27 ? 4 : 0),
                    18,
                    18)) {
                return visual < 27 ? visual + 9 : visual - 27;
            }
        }
        return inside(x, y, GRID_X, 166, 18, 18) ? 40 : -1;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256 && page == Page.MODE) {
            show(Page.EDITOR);
            return true;
        }
        if (event.key() == 256 && page == Page.EDITOR) {
            message = "Черновик отменён.";
            show(Page.QUANTUM);
            return true;
        }
        if (amountBox != null && amountBox.isFocused()) {
            amountBox.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return amountBox != null && amountBox.isFocused() ? amountBox.charTyped(event) : super.charTyped(event);
    }

    private DarkButton button(String label, int x, int y, int buttonWidth, Runnable action) {
        var button =
                addRenderableWidget(
                        DarkButton.builder(Component.literal(fit(label, buttonWidth - 8)), ignored -> action.run())
                                .bounds(leftPos + x, topPos + y, buttonWidth, 18)
                                .build());
        if (font.width(label) > buttonWidth - 8) {
            tip(button, label);
        }
        return button;
    }

    private DarkButton tip(DarkButton button, String help) {
        button.setTooltip(Tooltip.create(Component.literal(help)));
        return button;
    }

    private void rect(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h, color);
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int limit, int color) {
        graphics.text(font, Component.literal(fit(value, limit)), leftPos + x, topPos + y, color, false);
    }

    private String fit(String value, int limit) {
        return font.width(value) <= limit
                ? value
                : font.plainSubstrByWidth(value, Math.max(0, limit - font.width("…"))) + "…";
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + w && mouseY >= topPos + y && mouseY < topPos + y + h;
    }

    private void tooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font,
                lines.stream()
                        .flatMap(line -> font.split(line, Math.max(80, Math.min(300, width - 24))).stream())
                        .toList(),
                mouseX,
                mouseY);
    }
}
