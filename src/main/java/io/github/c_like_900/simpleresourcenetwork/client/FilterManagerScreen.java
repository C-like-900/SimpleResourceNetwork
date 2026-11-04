package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.filter.*;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.*;

/** A category list and a small editor; rule and value selection are separate steps. */
public class FilterManagerScreen extends AbstractContainerScreen<FilterManagerMenu> {

    private static final int SAVE_REPLY_TIMEOUT_TICKS = 60;
    private static final int KEY_ESCAPE = 256;
    private static final int CATEGORY_ROW_HEIGHT = 18;
    private static final int RULE_ROW_HEIGHT = 23;
    private static final int PICKER_ROW_HEIGHT = 17;

    private static final int COLOR_PANEL = 0xFF26262D;
    private static final int COLOR_PANEL_BORDER = 0xFF565662;
    private static final int COLOR_HEADING = 0xFFFFCC66;
    private static final int COLOR_LABEL = 0xFFAAAABB;
    private static final int COLOR_MUTED_TEXT = 0xFF888899;
    private static final int COLOR_TEXT = 0xFFDDDDDD;
    private static final int COLOR_SELECTED_ROW = 0xFF344653;

    private static final int WIDTH = 384, HEIGHT = 240;
    private static final int FILTER_ROWS = 8, RULE_ROWS = 4, PICKER_ROWS = 8;

    private enum Page {
        MAIN,
        RULE,
        PICKER,
        CATEGORY,
        DELETE,
        CLOSE
    }

    private record Choice(String value, String name, ItemStack icon) {}

    private final Map<String, TerminalFilter> drafts = new LinkedHashMap<>();
    private List<TerminalFilter> knownFilters = List.of();
    private TerminalFilter draft;
    private String name = "";
    private String icon = "minecraft:chest";
    private List<TerminalFilter.Rule> rules = new ArrayList<>();
    private int order;
    private int filterOffset;
    private int ruleOffset;
    private int pickerOffset;
    private int editedRule = -1;
    private int observedRevision = -1;
    private int pendingReplyTicks;
    private int pendingEditAction;
    private long observedSnapshotSerial = -1;
    private String observedMessage = "";
    private String localMessage = "";
    private String pendingFilterId = "";
    private TerminalFilter pendingFilter;
    private boolean awaitingReply;
    private boolean excluded;
    private boolean pickingIcon;
    private TerminalFilter.RuleType ruleType = TerminalFilter.RuleType.ITEM;
    private String chosenValue = "";
    private String searchQuery = "";
    private Page page = Page.MAIN;
    private Page pickerReturn = Page.MAIN;
    private List<Choice> choices = List.of();
    private EditBox nameBox;
    private EditBox searchBox;
    private DarkButton saveButton;
    private DarkButton newButton;
    private final List<DarkButton> wirelessTabs = new ArrayList<>();

    public FilterManagerScreen(FilterManagerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        if (menu.isWireless()) {
            leftPos = WirelessTerminalTabs.centeredLeft(width, imageWidth);
        }
        receiveState();
        rebuild();
    }

    private void rebuild() {
        if (draft == null && page != Page.MAIN && page != Page.CLOSE) {
            page = Page.MAIN;
        }
        clearWidgets();
        wirelessTabs.clear();
        if (menu.isWireless()) {
            WirelessTerminalTabs.add(
                    button -> {
                        wirelessTabs.add(button);
                        addRenderableWidget(button);
                    },
                    menu.containerId,
                    leftPos + imageWidth,
                    topPos,
                    imageHeight,
                    -1,
                    menu.getTerminalData());
        }
        nameBox = null;
        searchBox = null;
        saveButton = null;
        newButton = null;
        if (page == Page.MAIN) {
            buildMainWidgets();
        } else if (page == Page.RULE) {
            buildRuleWidgets();
        } else if (page == Page.PICKER) {
            buildPickerWidgets();
        } else if (page == Page.CATEGORY) {
            buildCategoryWidgets();
        } else if (page == Page.DELETE) {
            buildDeleteWidgets();
        } else if (page == Page.CLOSE) {
            buildCloseWidgets();
        }
        updateButtons();
    }

    private DarkButton button(int x, int y, int buttonWidth, int buttonHeight, String label, Runnable action) {
        var button =
                addRenderableWidget(
                        DarkButton.builder(Component.literal(fit(label, buttonWidth - 8)), ignored -> action.run())
                                .bounds(leftPos + x, topPos + y, buttonWidth, buttonHeight)
                                .build());
        if (font.width(label) > buttonWidth - 8) {
            tip(button, label);
        }
        return button;
    }

    private void tip(DarkButton button, String value) {
        button.setTooltip(Tooltip.create(Component.literal(value)));
    }

    private void show(Page next) {
        page = next;
        rebuild();
    }

    private TerminalFilter currentDraft() {
        return new TerminalFilter(
                draft.id(), name.strip(), icon, Math.clamp(order, 0, TerminalFilter.MAX_FILTERS - 1), rules);
    }

    private TerminalFilter saved(String id) {
        return knownFilters.stream().filter(filter -> filter.id().equals(id)).findFirst().orElse(null);
    }

    private boolean isDirty() {
        return draft != null && !currentDraft().equals(saved(draft.id()));
    }

    private void changed() {
        localMessage = "";
        if (draft != null) {
            if (isDirty()) {
                drafts.put(draft.id(), currentDraft());
            } else {
                drafts.remove(draft.id());
            }
        }
        updateButtons();
    }

    private void load(TerminalFilter filter) {
        draft = filter;
        editedRule = -1;
        ruleOffset = 0;
        if (filter == null) {
            name = "";
            icon = "minecraft:chest";
            rules = new ArrayList<>();
            order = 0;
            return;
        }
        name = filter.name();
        icon = filter.icon();
        order = filter.order();
        rules = new ArrayList<>(filter.rules());
    }

    private List<TerminalFilter> displayedFilters() {
        List<TerminalFilter> list = new ArrayList<>(knownFilters);
        for (TerminalFilter edit : drafts.values()) {
            list.removeIf(filter -> filter.id().equals(edit.id()));
            list.add(Math.clamp(edit.order(), 0, list.size()), edit);
        }
        return list;
    }

    private void newFilter() {
        changed();
        List<TerminalFilter> list = displayedFilters();
        if (list.size() >= TerminalFilter.MAX_FILTERS) {
            return;
        }
        int number = 1;
        Set<String> names = new HashSet<>();
        list.forEach(filter -> names.add(filter.name()));
        while (names.contains("Категория " + number)) {
            number++;
        }
        load(
                new TerminalFilter(
                        UUID.randomUUID().toString(),
                        "Категория " + number,
                        "minecraft:chest",
                        list.size(),
                        List.of()));
        changed();
        page = Page.MAIN;
        filterOffset = Math.max(0, displayedFilters().size() - FILTER_ROWS);
        rebuild();
    }

    private void moveDraft(int direction) {
        order = Math.clamp(order + direction, 0, Math.max(0, displayedFilters().size() - 1));
        changed();
    }

    private void editRule(int index) {
        editedRule = index;
        if (index >= 0) {
            var rule = rules.get(index);
            ruleType = rule.type();
            excluded = rule.exclude();
            chosenValue = rule.value();
        } else {
            ruleType = TerminalFilter.RuleType.ITEM;
            excluded = false;
            chosenValue = "";
        }
        show(Page.RULE);
    }

    private void applyRule() {
        if (chosenValue.isEmpty()) {
            return;
        }
        var rule = new TerminalFilter.Rule(ruleType, chosenValue, excluded);
        if (editedRule >= 0) {
            rules.set(editedRule, rule);
        } else if (rules.size() < TerminalFilter.MAX_RULES && !rules.contains(rule)) {
            rules.add(rule);
        } else if (rules.size() >= TerminalFilter.MAX_RULES) {
            localMessage = "Достигнут лимит условий: 64.";
            return;
        }
        ruleOffset = Math.max(0, rules.indexOf(rule) - RULE_ROWS + 1);
        changed();
        show(Page.MAIN);
    }

    private void fromHand() {
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        ItemStack held = minecraft.player.getMainHandItem();
        if (held.isEmpty()) {
            localMessage = "Возьмите образец в основную руку перед открытием GUI.";
            return;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (ruleType == TerminalFilter.RuleType.TAG) {
            openPicker(false, true);
        } else {
            chosenValue = ruleType == TerminalFilter.RuleType.MOD ? id.getNamespace() : id.toString();
            rebuild();
        }
    }

    private void openPicker(boolean forIcon, boolean sampleTags) {
        pickingIcon = forIcon;
        pickerReturn = page;
        pickerOffset = 0;
        searchQuery = "";
        List<Choice> list = new ArrayList<>();
        if (forIcon || ruleType == TerminalFilter.RuleType.ITEM) {
            BuiltInRegistries.ITEM.forEach(
                    item -> {
                        if (item != Items.AIR) {
                            ItemStack stack = new ItemStack(item);
                            list.add(
                                    new Choice(
                                            BuiltInRegistries.ITEM.getKey(item).toString(),
                                            stack.getHoverName().getString(),
                                            stack));
                        }
                    });
        } else if (ruleType == TerminalFilter.RuleType.TAG) {
            Set<String> selected = new HashSet<>();
            if (sampleTags && minecraft != null && minecraft.player != null) {
                minecraft
                        .player
                        .getMainHandItem()
                        .typeHolder()
                        .tags()
                        .forEach(tag -> selected.add(tag.location().toString()));
            }
            BuiltInRegistries.ITEM
                    .getTags()
                    .forEach(
                            tag -> {
                                String id = tag.key().location().toString();
                                if (tag.size() > 0 && (!sampleTags || selected.contains(id))) {
                                    list.add(new Choice(id, "#" + id, new ItemStack(tag.get(0).value())));
                                }
                            });
        } else {
            BuiltInRegistries.ITEM.keySet().stream()
                    .map(Identifier::getNamespace)
                    .distinct()
                    .forEach(
                            namespace -> {
                                ItemStack sample =
                                        BuiltInRegistries.ITEM.keySet().stream()
                                                .filter(k -> k.getNamespace().equals(namespace))
                                                .findFirst()
                                                .flatMap(BuiltInRegistries.ITEM::getOptional)
                                                .map(ItemStack::new)
                                                .orElse(ItemStack.EMPTY);
                                list.add(new Choice(namespace, namespace, sample));
                            });
        }
        list.sort(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::value));
        choices = List.copyOf(list);
        show(Page.PICKER);
    }

    private List<Choice> matchingChoices() {
        String query = searchQuery.strip().toLowerCase(Locale.ROOT);
        return query.isEmpty()
                ? choices
                : choices.stream()
                        .filter(
                                choice ->
                                        choice.value().contains(query)
                                                || choice.name().toLowerCase(Locale.ROOT).contains(query))
                        .toList();
    }

    private void saveCurrent() {
        if (draft == null || awaitingReply) {
            return;
        }
        TerminalFilter value = currentDraft();
        Optional<String> error = value.validateForServer();
        if (error.isPresent()) {
            localMessage = error.get();
            return;
        }
        send(FilterPackets.Edit.UPSERT, value);
    }

    private void deleteCurrent() {
        if (draft == null || awaitingReply) {
            return;
        }
        if (saved(draft.id()) != null) {
            send(FilterPackets.Edit.DELETE, null);
        } else {
            drafts.remove(draft.id());
            List<TerminalFilter> remaining = displayedFilters();
            load(remaining.isEmpty() ? null : remaining.getFirst());
            localMessage = "Черновик удалён.";
            show(Page.MAIN);
        }
    }

    private void send(int action, TerminalFilter value) {
        if (awaitingReply || menu.terminalFilterState().revision() < 0) {
            return;
        }
        awaitingReply = true;
        pendingReplyTicks = 0;
        pendingFilterId = draft.id();
        pendingEditAction = action;
        pendingFilter = value;
        observedMessage = menu.terminalFilterState().message();
        localMessage = "";
        ClientPacketDistributor.sendToServer(
                new FilterPackets.Edit(
                        menu.containerId, menu.terminalFilterState().revision(), action, draft.id(), value, order));
        updateButtons();
    }

    private static boolean sameContents(TerminalFilter first, TerminalFilter second) {
        return first != null
                && second != null
                && first.id().equals(second.id())
                && first.name().equals(second.name())
                && first.icon().equals(second.icon())
                && first.rules().equals(second.rules());
    }

    private boolean receiveState() {
        var state = menu.terminalFilterState();
        if (state.revision() < 0) {
            return false;
        }
        if (observedSnapshotSerial == state.snapshotSerial()) {
            return false;
        }
        observedSnapshotSerial = state.snapshotSerial();
        boolean revisionChanged = observedRevision != state.revision(),
                messageChanged = !observedMessage.equals(state.message());
        // An identical rejection is still a fresh reply to a repeated save attempt.
        if (!revisionChanged && !messageChanged && !awaitingReply) {
            return false;
        }
        boolean edited = isDirty();
        observedRevision = state.revision();
        observedMessage = state.message();
        knownFilters = state.filters();
        if (awaitingReply) {
            TerminalFilter serverValue = saved(pendingFilterId);
            boolean applied =
                    pendingEditAction == FilterPackets.Edit.DELETE
                            ? serverValue == null
                            : sameContents(serverValue, pendingFilter)
                                    && serverValue.order()
                                            == Math.clamp(
                                                    pendingFilter.order(), 0, Math.max(0, knownFilters.size() - 1));
            if (applied) {
                TerminalFilter latestDraft = drafts.get(pendingFilterId);
                if (pendingEditAction == FilterPackets.Edit.DELETE || Objects.equals(latestDraft, pendingFilter)) {
                    drafts.remove(pendingFilterId);
                }
                if (draft != null && draft.id().equals(pendingFilterId)) {
                    if (pendingEditAction == FilterPackets.Edit.DELETE) {
                        var list = displayedFilters();
                        load(list.isEmpty() ? null : list.getFirst());
                    } else if (currentDraft().equals(pendingFilter)) {
                        load(serverValue);
                    }
                }
                page = Page.MAIN;
            }
            awaitingReply = false;
            if (!state.message().isEmpty()) {
                localMessage = state.message();
            } else if (applied) {
                localMessage = "Сохранено.";
            } else {
                localMessage = "Сеть обновилась. Проверьте изменения и сохраните ещё раз.";
            }
        } else if (!edited) {
            String selected = draft == null ? "" : draft.id();
            TerminalFilter value = saved(selected);
            if (value != null) {
                load(value);
            } else {
                load(knownFilters.isEmpty() ? null : knownFilters.getFirst());
            }
        } else if (revisionChanged) {
            if (isDirty()) {
                localMessage = "Сеть обновилась. Ваши несохранённые изменения оставлены.";
            } else {
                load(saved(draft.id()));
                localMessage = state.message();
            }
        }
        drafts.entrySet().removeIf(entry -> entry.getValue().equals(saved(entry.getKey())));
        if (draft == null) {
            page = Page.MAIN;
        }
        return true;
    }

    private void updateButtons() {
        for (int index = 0; index < wirelessTabs.size(); index++) {
            boolean unlocked =
                    (index != 1 || menu.getTerminalData().canPatterns())
                            && (index != 2 || menu.getTerminalData().canJobs());
            wirelessTabs.get(index).active = unlocked && !isDirty() && drafts.isEmpty() && !awaitingReply;
        }
        boolean ready =
                menu.terminalFilterState().revision() >= 0 && !menu.terminalFilterState().controllerKey().isEmpty();
        if (saveButton != null) {
            saveButton.active = ready && isDirty() && !awaitingReply;
        }
        if (newButton != null) {
            newButton.active = ready && displayedFilters().size() < TerminalFilter.MAX_FILTERS && !awaitingReply;
        }
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && (!menu.isWireless()
                        || !WirelessTerminalTabs.containsColumn(mouseX, mouseY, left + imageWidth, top, imageHeight));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (receiveState()) {
            rebuild();
        }
        if (awaitingReply && ++pendingReplyTicks > SAVE_REPLY_TIMEOUT_TICKS) {
            awaitingReply = false;
            localMessage = "Ожидается ответ сервера. Можно повторить сохранение.";
        }
        updateButtons();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        int x = leftPos, y = topPos;
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, COLOR_PANEL);
        graphics.outline(x, y, WIDTH, HEIGHT, COLOR_PANEL_BORDER);
        graphics.fill(x + 4, y + 4, x + WIDTH - 4, y + 18, 0xFF1C1D23);
        graphics.fill(x + 138, y + 22, x + 139, y + 226, 0xFF454650);
        drawCategories(graphics, mouseX, mouseY);
        if (page == Page.MAIN) {
            drawMain(graphics, mouseX, mouseY);
        } else if (page == Page.RULE) {
            drawRule(graphics);
        } else if (page == Page.PICKER) {
            drawPicker(graphics, mouseX, mouseY);
        } else if (page == Page.CATEGORY) {
            label(graphics, "Настройки категории", 144, 24, 232, COLOR_HEADING);
            label(graphics, "Порядок в терминале", 144, 45, 232, COLOR_LABEL);
            label(graphics, "Место " + (order + 1) + " из " + displayedFilters().size(), 144, 86, 232, COLOR_TEXT);
            label(graphics, "Изменится после сохранения", 144, 101, 232, COLOR_MUTED_TEXT);
            label(graphics, "Удаление", 144, 121, 232, COLOR_LABEL);
        } else if (page == Page.DELETE) {
            label(graphics, "Удалить категорию?", 144, 24, 232, COLOR_HEADING);
            paragraph(
                    graphics,
                    name + "\n\nОна исчезнет из терминалов сети. Предметы в хранилищах останутся на месте.",
                    144,
                    48,
                    232,
                    COLOR_TEXT);
        } else if (page == Page.CLOSE) {
            label(graphics, "Есть несохранённые изменения", 144, 24, 232, COLOR_HEADING);
            paragraph(
                    graphics,
                    "Вернитесь в редактор и сохраните категории со знаком *.\n\nПри закрытии их правки будут отменены.",
                    144,
                    48,
                    232,
                    COLOR_TEXT);
        }
        String status = statusMessage();
        label(graphics, status, 8, 230, 368, awaitingReply || isDirty() ? 0xFFE0BB77 : 0xFF8DBDAB);
        if (inside(mouseX, mouseY, 8, 228, 368, 11)) {
            tooltip(graphics, status, mouseX, mouseY);
        }
    }

    private void drawCategories(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<TerminalFilter> list = displayedFilters();
        label(graphics, "Категории: " + list.size() + "/32", 8, 24, 124, 0xFFBBBBCC);
        filterOffset = Math.clamp(filterOffset, 0, Math.max(0, list.size() - FILTER_ROWS));
        for (int row = 0; row < FILTER_ROWS && row + filterOffset < list.size(); row++) {
            TerminalFilter filter = list.get(row + filterOffset);
            int rowY = 40 + row * CATEGORY_ROW_HEIGHT;
            boolean selected = draft != null && filter.id().equals(draft.id());
            graphics.fill(
                    leftPos + 8,
                    topPos + rowY,
                    leftPos + 132,
                    topPos + rowY + 17,
                    selected ? COLOR_SELECTED_ROW : 0xFF1D1E25);
            graphics.item(filter.iconStack(), leftPos + 9, topPos + rowY);
            String suffix = drafts.containsKey(filter.id()) ? " *" : "";
            label(graphics, filter.name() + suffix, 28, rowY + 4, 100, selected ? 0xFFFFFFFF : COLOR_LABEL);
            if (inside(mouseX, mouseY, 8, rowY, 124, 17)) {
                tooltip(
                        graphics,
                        filter.name() + (suffix.isEmpty() ? "\nСохранена в сети" : "\n* Есть несохранённые изменения"),
                        mouseX,
                        mouseY);
            }
        }
        if (list.isEmpty()) {
            paragraph(
                    graphics,
                    menu.terminalFilterState().revision() < 0
                            ? "Загрузка…"
                            : "Категорий пока нет.\nНажмите «+ Категория».",
                    10,
                    48,
                    120,
                    COLOR_MUTED_TEXT);
        }
    }

    private void drawMain(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (draft == null) {
            label(graphics, "Фильтры для терминала", 144, 24, 232, COLOR_HEADING);
            paragraph(
                    graphics,
                    "Создайте понятные категории: руды, еда, стройматериалы.\n\n"
                            + "Они меняют только список предметов в терминале.",
                    144,
                    48,
                    232,
                    COLOR_LABEL);
            return;
        }
        label(graphics, "Название категории", 144, 22, 232, COLOR_LABEL);
        graphics.item(currentDraft().iconStack(), leftPos + 292, topPos + 35);
        label(graphics, "Условия · " + rules.size() + "/64", 144, 61, 232, COLOR_LABEL);
        ruleOffset = Math.clamp(ruleOffset, 0, Math.max(0, rules.size() - RULE_ROWS));
        for (int row = 0; row < RULE_ROWS && row + ruleOffset < rules.size(); row++) {
            TerminalFilter.Rule rule = rules.get(row + ruleOffset);
            int rowY = 76 + row * RULE_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, 144, rowY, 232, 22);
            graphics.fill(
                    leftPos + 144, topPos + rowY, leftPos + 376, topPos + rowY + 22, hovered ? 0xFF343741 : 0xFF1C1E25);
            graphics.fill(
                    leftPos + 144,
                    topPos + rowY,
                    leftPos + 146,
                    topPos + rowY + 22,
                    rule.exclude() ? 0xFFBC7373 : 0xFF71AF91);
            label(
                    graphics,
                    (rule.exclude() ? "Скрывать" : "Показывать") + " · " + typeName(rule.type()),
                    150,
                    rowY + 2,
                    208,
                    rule.exclude() ? 0xFFE6A0A0 : 0xFF9AD3B5);
            label(graphics, ruleValueName(rule.type(), rule.value()), 150, rowY + 12, 208, 0xFFCCCCDD);
            label(graphics, ">", 364, rowY + 7, 9, COLOR_MUTED_TEXT);
            if (hovered) {
                tooltip(
                        graphics,
                        ruleValueName(rule.type(), rule.value())
                                + "\n"
                                + rule.value()
                                + "\nНажмите, чтобы изменить или удалить условие",
                        mouseX,
                        mouseY);
            }
        }
        if (rules.isEmpty()) {
            paragraph(graphics, "Пока показаны все предметы.\nДобавьте условие для отбора.", 150, 87, 216, 0xFF9999AA);
        } else if (rules.size() > RULE_ROWS) {
            label(
                    graphics,
                    "Прокрутите список: "
                            + (ruleOffset + 1)
                            + "–"
                            + Math.min(rules.size(), ruleOffset + RULE_ROWS)
                            + " из "
                            + rules.size(),
                    144,
                    171,
                    232,
                    COLOR_MUTED_TEXT);
        } else if (inside(mouseX, mouseY, 144, 61, 232, 11)) {
            tooltip(
                    graphics,
                    "Подходит любое включение. Исключения имеют приоритет.\n"
                            + "Без включений показываются все предметы, кроме исключённых.",
                    mouseX,
                    mouseY);
        }
    }

    private void drawRule(GuiGraphicsExtractor graphics) {
        label(graphics, editedRule < 0 ? "Добавить условие" : "Изменить условие", 144, 24, 232, COLOR_HEADING);
        label(graphics, "Сравнивать", 144, 42, 232, COLOR_LABEL);
        graphics.outline(
                leftPos + 143 + ruleType.ordinal() * 78,
                topPos + 54,
                ruleType.ordinal() == 2 ? 78 : 76,
                20,
                0xFF72BAC4);
        label(graphics, "Действие", 144, 82, 232, COLOR_LABEL);
        graphics.outline(leftPos + (excluded ? 263 : 143), topPos + 94, 114, 20, excluded ? 0xFFCC9999 : 0xFF86C7A6);
        label(graphics, "Выбранное значение", 144, 124, 232, COLOR_LABEL);
        label(
                graphics,
                ruleType == TerminalFilter.RuleType.TAG ? "Проверяется только выбранный тег" : "Образец не расходуется",
                144,
                190,
                232,
                COLOR_MUTED_TEXT);
    }

    private void drawPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(
                graphics,
                pickingIcon ? "Выберите иконку" : "Выберите: " + typeName(ruleType),
                144,
                24,
                232,
                COLOR_HEADING);
        List<Choice> list = matchingChoices();
        pickerOffset = Math.clamp(pickerOffset, 0, Math.max(0, list.size() - PICKER_ROWS));
        for (int row = 0; row < PICKER_ROWS && row + pickerOffset < list.size(); row++) {
            Choice choice = list.get(row + pickerOffset);
            int rowY = 64 + row * PICKER_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, 144, rowY, 232, 17);
            graphics.fill(
                    leftPos + 144,
                    topPos + rowY,
                    leftPos + 376,
                    topPos + rowY + 16,
                    hovered ? COLOR_SELECTED_ROW : 0xFF1B1D24);
            graphics.item(choice.icon(), leftPos + 145, topPos + rowY);
            label(graphics, choice.name(), 164, rowY + 4, 208, COLOR_TEXT);
            if (hovered) {
                tooltip(graphics, choice.name() + "\n" + choice.value(), mouseX, mouseY);
            }
        }
        if (list.isEmpty()) {
            paragraph(
                    graphics,
                    choices.isEmpty()
                            ? "Нет доступных значений.\nУ образца могут отсутствовать теги."
                            : "Ничего не найдено.\nИзмените поисковую строку.",
                    150,
                    78,
                    216,
                    0xFF9999AA);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(graphics, "Фильтры сети", 8, 7, 368, 0xFFFFBB55, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            if (page == Page.MAIN && inside(event.x(), event.y(), 8, 40, 124, FILTER_ROWS * CATEGORY_ROW_HEIGHT)) {
                int index = filterOffset + (int) (event.y() - topPos - 40) / CATEGORY_ROW_HEIGHT;
                List<TerminalFilter> list = displayedFilters();
                if (index < list.size()) {
                    changed();
                    load(list.get(index));
                    localMessage = "";
                    rebuild();
                }
                return true;
            }
            if (page == Page.MAIN
                    && draft != null
                    && inside(event.x(), event.y(), 144, 76, 232, RULE_ROWS * RULE_ROW_HEIGHT)) {
                int index = ruleOffset + (int) (event.y() - topPos - 76) / RULE_ROW_HEIGHT;
                if (index < rules.size()) {
                    editRule(index);
                }
                return true;
            }
            if (page == Page.PICKER && inside(event.x(), event.y(), 144, 64, 232, PICKER_ROWS * PICKER_ROW_HEIGHT)) {
                int index = pickerOffset + (int) (event.y() - topPos - 64) / PICKER_ROW_HEIGHT;
                List<Choice> list = matchingChoices();
                if (index < list.size()) {
                    if (pickingIcon) {
                        icon = list.get(index).value();
                        changed();
                    } else {
                        chosenValue = list.get(index).value();
                    }
                    show(pickerReturn);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int delta = scrollY < 0 ? 1 : -1;
        if (page == Page.MAIN && inside(mouseX, mouseY, 8, 40, 124, 144)) {
            filterOffset = Math.clamp(filterOffset + delta, 0, Math.max(0, displayedFilters().size() - FILTER_ROWS));
        } else if (page == Page.MAIN && inside(mouseX, mouseY, 144, 76, 232, RULE_ROWS * RULE_ROW_HEIGHT)) {
            ruleOffset = Math.clamp(ruleOffset + delta, 0, Math.max(0, rules.size() - RULE_ROWS));
        } else if (page == Page.PICKER && inside(mouseX, mouseY, 144, 64, 232, PICKER_ROWS * PICKER_ROW_HEIGHT)) {
            pickerOffset = Math.clamp(pickerOffset + delta, 0, Math.max(0, matchingChoices().size() - PICKER_ROWS));
        } else {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        EditBox focused = null;
        if (nameBox != null && nameBox.isFocused()) {
            focused = nameBox;
        } else if (searchBox != null && searchBox.isFocused()) {
            focused = searchBox;
        }
        if (focused != null) {
            if (event.key() == KEY_ESCAPE) {
                focused.setFocused(false);
            } else {
                focused.keyPressed(event);
            }
            return true;
        }
        if (event.key() == KEY_ESCAPE && page != Page.MAIN) {
            show(page == Page.PICKER ? pickerReturn : Page.MAIN);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (nameBox != null && nameBox.isFocused()) {
            return nameBox.charTyped(event);
        }
        if (searchBox != null && searchBox.isFocused()) {
            return searchBox.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        if (!drafts.isEmpty() && page != Page.CLOSE) {
            show(Page.CLOSE);
        } else {
            closeNow();
        }
    }

    private void closeNow() {
        super.onClose();
    }

    private String typeName(TerminalFilter.RuleType type) {
        return switch (type) {
            case ITEM -> "Предмет";
            case TAG -> "Тег";
            case MOD -> "Мод";
        };
    }

    private String ruleValueName(TerminalFilter.RuleType type, String value) {
        if (type == TerminalFilter.RuleType.TAG) {
            return "#" + value;
        }
        if (type == TerminalFilter.RuleType.MOD) {
            return value;
        }
        Identifier id = Identifier.tryParse(value);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id)
                ? value
                : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int buttonWidth, int buttonHeight) {
        return mouseX >= leftPos + x
                && mouseX < leftPos + x + buttonWidth
                && mouseY >= topPos + y
                && mouseY < topPos + y + buttonHeight;
    }

    private String fit(String text, int maxWidth) {
        return font.width(text) <= maxWidth
                ? text
                : font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private void label(GuiGraphicsExtractor graphics, String text, int x, int y, int maxWidth, int color) {
        label(graphics, text, x, y, maxWidth, color, true);
    }

    private void label(
            GuiGraphicsExtractor graphics, String text, int x, int y, int maxWidth, int color, boolean absolute) {
        graphics.text(
                font,
                Component.literal(fit(text, maxWidth)),
                x + (absolute ? leftPos : 0),
                y + (absolute ? topPos : 0),
                color,
                false);
    }

    private void paragraph(GuiGraphicsExtractor graphics, String text, int x, int y, int maxWidth, int color) {
        for (var line : font.split(Component.literal(text), maxWidth)) {
            graphics.text(font, line, leftPos + x, topPos + y, color, false);
            y += 12;
        }
    }

    private void tooltip(GuiGraphicsExtractor graphics, String text, int mouseX, int mouseY) {
        graphics.setTooltipForNextFrame(
                font, font.split(Component.literal(text), Math.min(250, Math.max(120, width - 32))), mouseX, mouseY);
    }

    private void buildMainWidgets() {
        newButton = button(8, 188, 124, 18, "+ Категория", this::newFilter);
        if (draft != null) {
            nameBox = new EditBox(font, leftPos + 144, topPos + 34, 142, 18, Component.literal("Название категории"));
            nameBox.setMaxLength(TerminalFilter.MAX_NAME);
            nameBox.setValue(name);
            nameBox.setResponder(
                    value -> {
                        name = value;
                        changed();
                    });
            addRenderableWidget(nameBox);
            tip(button(314, 34, 62, 18, "Иконка…", () -> openPicker(true, false)), "Изменить иконку категории");
            button(144, 181, 144, 18, "+ Условие", () -> editRule(-1));
            button(294, 181, 82, 18, "Настройки…", () -> show(Page.CATEGORY));
            saveButton = button(144, 207, 142, 18, "Сохранить", this::saveCurrent);
        }
        button(292, 207, 84, 18, "Закрыть", this::onClose);
    }

    private void buildRuleWidgets() {
        for (int i = 0; i < 3; i++) {
            var type = TerminalFilter.RuleType.values()[i];
            button(
                    144 + i * 78,
                    55,
                    i == 2 ? 76 : 74,
                    18,
                    typeName(type),
                    () -> {
                        if (ruleType != type) {
                            chosenValue = "";
                        }
                        ruleType = type;
                        rebuild();
                    });
        }
        button(
                144,
                95,
                112,
                18,
                "Показывать",
                () -> {
                    excluded = false;
                    rebuild();
                });
        button(
                264,
                95,
                112,
                18,
                "Скрывать",
                () -> {
                    excluded = true;
                    rebuild();
                });
        String choice = chosenValue.isEmpty() ? "Выбрать…" : ruleValueName(ruleType, chosenValue);
        tip(
                button(144, 137, 232, 22, choice, () -> openPicker(false, false)),
                chosenValue.isEmpty()
                        ? "Открыть список с поиском"
                        : chosenValue + "\nНажмите, чтобы выбрать другое значение");
        tip(
                button(144, 165, 112, 18, "Из руки", this::fromHand),
                "Взять образец из основной руки. Для тега нужно явно выбрать один тег образца");
        if (editedRule >= 0) {
            button(
                    264,
                    165,
                    112,
                    18,
                    "Удалить условие",
                    () -> {
                        rules.remove(editedRule);
                        changed();
                        show(Page.MAIN);
                    });
        }
        button(144, 207, 104, 18, "Отмена", () -> show(Page.MAIN));
        DarkButton apply = button(254, 207, 122, 18, editedRule < 0 ? "Добавить" : "Применить", this::applyRule);
        apply.active = !chosenValue.isEmpty();
    }

    private void buildPickerWidgets() {
        searchBox = new EditBox(font, leftPos + 144, topPos + 39, 232, 18, Component.literal("Поиск значения"));
        searchBox.setMaxLength(64);
        searchBox.setHint(Component.literal("Поиск по названию или ID"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(
                value -> {
                    searchQuery = value;
                    pickerOffset = 0;
                });
        addRenderableWidget(searchBox);
        button(144, 207, 80, 18, "Назад", () -> show(pickerReturn));
        button(230, 207, 70, 18, "<", () -> pickerOffset = Math.max(0, pickerOffset - PICKER_ROWS));
        button(306, 207, 70, 18, ">", () -> pickerOffset += PICKER_ROWS);
    }

    private void buildCategoryWidgets() {
        button(144, 62, 112, 18, "Выше", () -> moveDraft(-1));
        button(264, 62, 112, 18, "Ниже", () -> moveDraft(1));
        button(144, 137, 232, 18, "Удалить категорию…", () -> show(Page.DELETE));
        button(144, 207, 104, 18, "Назад", () -> show(Page.MAIN));
        saveButton = button(254, 207, 122, 18, "Сохранить", this::saveCurrent);
    }

    private void buildDeleteWidgets() {
        button(144, 207, 104, 18, "Отмена", () -> show(Page.CATEGORY));
        button(254, 207, 122, 18, "Удалить", this::deleteCurrent);
    }

    private void buildCloseWidgets() {
        button(144, 207, 104, 18, "Вернуться", () -> show(Page.MAIN));
        button(254, 207, 122, 18, "Закрыть", this::closeNow);
    }

    private String statusMessage() {
        if (awaitingReply) {
            return "Сохранение на сервере…";
        }
        if (!localMessage.isEmpty()) {
            return localMessage;
        }
        if (isDirty()) {
            return "* Черновик — ещё не сохранён";
        }
        return draft == null ? "Выберите или создайте категорию" : "Сохранено в контроллере";
    }
}
