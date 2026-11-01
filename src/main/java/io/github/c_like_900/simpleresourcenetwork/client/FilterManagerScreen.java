package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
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
    private static final int WIDTH = 384, HEIGHT = 240;
    private static final int FILTER_ROWS = 8, RULE_ROWS = 4, PICKER_ROWS = 8;
    private enum Page { MAIN, RULE, PICKER, CATEGORY, DELETE, CLOSE }
    private record Choice(String value, String name, ItemStack icon) {}

    private final Map<String, TerminalFilter> drafts = new LinkedHashMap<>();
    private List<TerminalFilter> knownFilters = List.of();
    private TerminalFilter draft;
    private String name = "", icon = "minecraft:chest";
    private List<TerminalFilter.Rule> rules = new ArrayList<>();
    private int order, filterOffset, ruleOffset, pickerOffset, editedRule = -1;
    private int observedRevision = -1, pendingTicks, pendingAction;
    private long observedSnapshotSerial = -1;
    private String observedMessage = "", localMessage = "", pendingId = "";
    private TerminalFilter pendingValue;
    private boolean pending, excluded, pickingIcon;
    private TerminalFilter.RuleType ruleType = TerminalFilter.RuleType.ITEM;
    private String chosenValue = "", searchQuery = "";
    private Page page = Page.MAIN, pickerReturn = Page.MAIN;
    private List<Choice> choices = List.of();
    private EditBox nameBox, searchBox;
    private DarkButton saveButton, newButton;

    public FilterManagerScreen(FilterManagerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override protected void init() {
        super.init(); receiveState(); rebuild();
    }

    private void rebuild() {
        if (draft == null && page != Page.MAIN && page != Page.CLOSE) page = Page.MAIN;
        clearWidgets();
        nameBox = null; searchBox = null; saveButton = null; newButton = null;
        if (page == Page.MAIN) {
            newButton = button(8, 188, 124, 18, "+ Категория", this::newFilter);
            if (draft != null) {
                nameBox = new EditBox(font, leftPos + 144, topPos + 34, 142, 18, Component.literal("Название категории"));
                nameBox.setMaxLength(TerminalFilter.MAX_NAME); nameBox.setValue(name);
                nameBox.setResponder(value -> { name = value; changed(); });
                addRenderableWidget(nameBox);
                tip(button(314, 34, 62, 18, "Иконка…", () -> openPicker(true, false)), "Изменить иконку категории");
                button(144, 181, 144, 18, "+ Условие", () -> editRule(-1));
                button(294, 181, 82, 18, "Настройки…", () -> show(Page.CATEGORY));
                saveButton = button(144, 207, 142, 18, "Сохранить", this::saveCurrent);
            }
            button(292, 207, 84, 18, "Закрыть", this::onClose);
        } else if (page == Page.RULE) {
            for (int i = 0; i < 3; i++) {
                var type = TerminalFilter.RuleType.values()[i];
                button(144 + i * 78, 55, i == 2 ? 76 : 74, 18, typeName(type), () -> {
                    if (ruleType != type) chosenValue = "";
                    ruleType = type; rebuild();
                });
            }
            button(144, 95, 112, 18, "Показывать", () -> { excluded = false; rebuild(); });
            button(264, 95, 112, 18, "Скрывать", () -> { excluded = true; rebuild(); });
            String choice = chosenValue.isEmpty() ? "Выбрать…" : ruleValueName(ruleType, chosenValue);
            tip(button(144, 137, 232, 22, choice, () -> openPicker(false, false)), chosenValue.isEmpty()
                    ? "Открыть список с поиском" : chosenValue + "\nНажмите, чтобы выбрать другое значение");
            tip(button(144, 165, 112, 18, "Из руки", this::fromHand),
                    "Взять образец из основной руки. Для тега нужно явно выбрать один тег образца");
            if (editedRule >= 0) button(264, 165, 112, 18, "Удалить условие", () -> {
                rules.remove(editedRule); changed(); show(Page.MAIN);
            });
            button(144, 207, 104, 18, "Отмена", () -> show(Page.MAIN));
            DarkButton apply = button(254, 207, 122, 18, editedRule < 0 ? "Добавить" : "Применить", this::applyRule);
            apply.active = !chosenValue.isEmpty();
        } else if (page == Page.PICKER) {
            searchBox = new EditBox(font, leftPos + 144, topPos + 39, 232, 18, Component.literal("Поиск значения"));
            searchBox.setMaxLength(64); searchBox.setHint(Component.literal("Поиск по названию или ID")); searchBox.setValue(searchQuery);
            searchBox.setResponder(value -> { searchQuery = value; pickerOffset = 0; }); addRenderableWidget(searchBox);
            button(144, 207, 80, 18, "Назад", () -> show(pickerReturn));
            button(230, 207, 70, 18, "<", () -> pickerOffset = Math.max(0, pickerOffset - PICKER_ROWS));
            button(306, 207, 70, 18, ">", () -> pickerOffset += PICKER_ROWS);
        } else if (page == Page.CATEGORY) {
            button(144, 62, 112, 18, "Выше", () -> moveDraft(-1));
            button(264, 62, 112, 18, "Ниже", () -> moveDraft(1));
            button(144, 137, 232, 18, "Удалить категорию…", () -> show(Page.DELETE));
            button(144, 207, 104, 18, "Назад", () -> show(Page.MAIN));
            saveButton = button(254, 207, 122, 18, "Сохранить", this::saveCurrent);
        } else if (page == Page.DELETE) {
            button(144, 207, 104, 18, "Отмена", () -> show(Page.CATEGORY));
            button(254, 207, 122, 18, "Удалить", this::deleteCurrent);
        } else if (page == Page.CLOSE) {
            button(144, 207, 104, 18, "Вернуться", () -> show(Page.MAIN));
            button(254, 207, 122, 18, "Закрыть", this::closeNow);
        }
        updateButtons();
    }

    private DarkButton button(int x, int y, int w, int h, String label, Runnable action) {
        var b = addRenderableWidget(DarkButton.builder(Component.literal(fit(label, w - 8)), ignored -> action.run())
                .bounds(leftPos + x, topPos + y, w, h).build());
        if (font.width(label) > w - 8) tip(b, label);
        return b;
    }
    private void tip(DarkButton button, String value) { button.setTooltip(Tooltip.create(Component.literal(value))); }
    private void show(Page next) { page = next; rebuild(); }
    private TerminalFilter currentDraft() {
        return new TerminalFilter(draft.id(), name.strip(), icon, Math.clamp(order, 0, TerminalFilter.MAX_FILTERS - 1), rules);
    }
    private TerminalFilter saved(String id) { return knownFilters.stream().filter(f -> f.id().equals(id)).findFirst().orElse(null); }
    private boolean isDirty() { return draft != null && !currentDraft().equals(saved(draft.id())); }
    private void changed() {
        localMessage = "";
        if (draft != null) {
            if (isDirty()) drafts.put(draft.id(), currentDraft()); else drafts.remove(draft.id());
        }
        updateButtons();
    }
    private void load(TerminalFilter filter) {
        draft = filter; editedRule = -1; ruleOffset = 0;
        if (filter == null) { name = ""; icon = "minecraft:chest"; rules = new ArrayList<>(); order = 0; return; }
        name = filter.name(); icon = filter.icon(); order = filter.order(); rules = new ArrayList<>(filter.rules());
    }
    private List<TerminalFilter> displayedFilters() {
        List<TerminalFilter> list = new ArrayList<>(knownFilters);
        for (TerminalFilter edit : drafts.values()) {
            list.removeIf(f -> f.id().equals(edit.id())); list.add(Math.clamp(edit.order(), 0, list.size()), edit);
        }
        return list;
    }
    private void newFilter() {
        changed(); List<TerminalFilter> list = displayedFilters();
        if (list.size() >= TerminalFilter.MAX_FILTERS) return;
        int number = 1; Set<String> names = new HashSet<>(); list.forEach(f -> names.add(f.name()));
        while (names.contains("Категория " + number)) number++;
        load(new TerminalFilter(UUID.randomUUID().toString(), "Категория " + number, "minecraft:chest", list.size(), List.of()));
        changed(); page = Page.MAIN; filterOffset = Math.max(0, displayedFilters().size() - FILTER_ROWS); rebuild();
    }
    private void moveDraft(int direction) {
        order = Math.clamp(order + direction, 0, Math.max(0, displayedFilters().size() - 1)); changed();
    }
    private void editRule(int index) {
        editedRule = index;
        if (index >= 0) {
            var rule = rules.get(index); ruleType = rule.type(); excluded = rule.exclude(); chosenValue = rule.value();
        } else { ruleType = TerminalFilter.RuleType.ITEM; excluded = false; chosenValue = ""; }
        show(Page.RULE);
    }
    private void applyRule() {
        if (chosenValue.isEmpty()) return;
        var rule = new TerminalFilter.Rule(ruleType, chosenValue, excluded);
        if (editedRule >= 0) rules.set(editedRule, rule);
        else if (rules.size() < TerminalFilter.MAX_RULES && !rules.contains(rule)) rules.add(rule);
        else if (rules.size() >= TerminalFilter.MAX_RULES) { localMessage = "Достигнут лимит условий: 64."; return; }
        ruleOffset = Math.max(0, rules.indexOf(rule) - RULE_ROWS + 1); changed(); show(Page.MAIN);
    }
    private void fromHand() {
        if (minecraft == null || minecraft.player == null) return;
        ItemStack held = minecraft.player.getMainHandItem();
        if (held.isEmpty()) { localMessage = "Возьмите образец в основную руку перед открытием GUI."; return; }
        Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (ruleType == TerminalFilter.RuleType.TAG) openPicker(false, true);
        else { chosenValue = ruleType == TerminalFilter.RuleType.MOD ? id.getNamespace() : id.toString(); rebuild(); }
    }
    private void openPicker(boolean forIcon, boolean sampleTags) {
        pickingIcon = forIcon; pickerReturn = page; pickerOffset = 0; searchQuery = "";
        List<Choice> list = new ArrayList<>();
        if (forIcon || ruleType == TerminalFilter.RuleType.ITEM) {
            BuiltInRegistries.ITEM.forEach(item -> {
                if (item != Items.AIR) {
                    ItemStack stack = new ItemStack(item);
                    list.add(new Choice(BuiltInRegistries.ITEM.getKey(item).toString(), stack.getHoverName().getString(), stack));
                }
            });
        } else if (ruleType == TerminalFilter.RuleType.TAG) {
            Set<String> selected = new HashSet<>();
            if (sampleTags && minecraft != null && minecraft.player != null)
                minecraft.player.getMainHandItem().typeHolder().tags().forEach(tag -> selected.add(tag.location().toString()));
            BuiltInRegistries.ITEM.getTags().forEach(tag -> {
                String id = tag.key().location().toString();
                if (tag.size() > 0 && (!sampleTags || selected.contains(id))) list.add(new Choice(id, "#" + id, new ItemStack(tag.get(0).value())));
            });
        } else {
            BuiltInRegistries.ITEM.keySet().stream().map(Identifier::getNamespace).distinct().forEach(namespace -> {
                ItemStack sample = BuiltInRegistries.ITEM.keySet().stream().filter(k -> k.getNamespace().equals(namespace))
                        .findFirst().flatMap(BuiltInRegistries.ITEM::getOptional).map(ItemStack::new).orElse(ItemStack.EMPTY);
                list.add(new Choice(namespace, namespace, sample));
            });
        }
        list.sort(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::value));
        choices = List.copyOf(list); show(Page.PICKER);
    }
    private List<Choice> matchingChoices() {
        String query = searchQuery.strip().toLowerCase(Locale.ROOT);
        return query.isEmpty() ? choices : choices.stream().filter(c -> c.value().contains(query) || c.name().toLowerCase(Locale.ROOT).contains(query)).toList();
    }
    private void saveCurrent() {
        if (draft == null || pending) return;
        TerminalFilter value = currentDraft(); Optional<String> error = value.validateForServer();
        if (error.isPresent()) { localMessage = error.get(); return; }
        send(FilterPackets.Edit.UPSERT, value);
    }
    private void deleteCurrent() {
        if (draft == null || pending) return;
        if (saved(draft.id()) != null) send(FilterPackets.Edit.DELETE, null);
        else {
            drafts.remove(draft.id()); List<TerminalFilter> remaining = displayedFilters(); load(remaining.isEmpty() ? null : remaining.getFirst());
            localMessage = "Черновик удалён."; show(Page.MAIN);
        }
    }
    private void send(int action, TerminalFilter value) {
        if (pending || menu.terminalFilterState().revision() < 0) return;
        pending = true; pendingTicks = 0; pendingId = draft.id(); pendingAction = action; pendingValue = value;
        observedMessage = menu.terminalFilterState().message(); localMessage = "";
        ClientPacketDistributor.sendToServer(new FilterPackets.Edit(menu.containerId, menu.terminalFilterState().revision(), action, draft.id(), value, order));
        updateButtons();
    }
    private static boolean sameContents(TerminalFilter first, TerminalFilter second) {
        return first != null && second != null && first.id().equals(second.id()) && first.name().equals(second.name())
                && first.icon().equals(second.icon()) && first.rules().equals(second.rules());
    }
    private boolean receiveState() {
        var state = menu.terminalFilterState();
        if (state.revision() < 0) return false;
        if (observedSnapshotSerial == state.snapshotSerial()) return false;
        observedSnapshotSerial = state.snapshotSerial();
        boolean revisionChanged = observedRevision != state.revision(), messageChanged = !observedMessage.equals(state.message());
        // An identical rejection is still a fresh reply to a repeated save attempt.
        if (!revisionChanged && !messageChanged && !pending) return false;
        boolean edited = isDirty();
        observedRevision = state.revision(); observedMessage = state.message(); knownFilters = state.filters();
        if (pending) {
            TerminalFilter serverValue = saved(pendingId);
            boolean applied = pendingAction == FilterPackets.Edit.DELETE ? serverValue == null : sameContents(serverValue, pendingValue)
                    && serverValue.order() == Math.clamp(pendingValue.order(), 0, Math.max(0, knownFilters.size() - 1));
            if (applied) {
                TerminalFilter latestDraft = drafts.get(pendingId);
                if (pendingAction == FilterPackets.Edit.DELETE || Objects.equals(latestDraft, pendingValue)) drafts.remove(pendingId);
                if (draft != null && draft.id().equals(pendingId)) {
                    if (pendingAction == FilterPackets.Edit.DELETE) { var list = displayedFilters(); load(list.isEmpty() ? null : list.getFirst()); }
                    else if (currentDraft().equals(pendingValue)) load(serverValue);
                }
                page = Page.MAIN;
            }
            pending = false;
            localMessage = state.message().isEmpty() ? applied ? "Сохранено." : "Сеть обновилась. Проверьте изменения и сохраните ещё раз." : state.message();
        } else if (!edited) {
            String selected = draft == null ? "" : draft.id(); TerminalFilter value = saved(selected);
            load(value != null ? value : knownFilters.isEmpty() ? null : knownFilters.getFirst());
        } else if (revisionChanged) {
            if (isDirty()) localMessage = "Сеть обновилась. Ваши несохранённые изменения оставлены.";
            else { load(saved(draft.id())); localMessage = state.message(); }
        }
        drafts.entrySet().removeIf(entry -> entry.getValue().equals(saved(entry.getKey())));
        if (draft == null) page = Page.MAIN;
        return true;
    }
    private void updateButtons() {
        boolean ready = menu.terminalFilterState().revision() >= 0 && !menu.terminalFilterState().controllerKey().isEmpty();
        if (saveButton != null) saveButton.active = ready && isDirty() && !pending;
        if (newButton != null) newButton.active = ready && displayedFilters().size() < TerminalFilter.MAX_FILTERS && !pending;
    }
    @Override protected void containerTick() {
        super.containerTick(); if (receiveState()) rebuild();
        if (pending && ++pendingTicks > 60) { pending = false; localMessage = "Ожидается ответ сервера. Можно повторить сохранение."; }
        updateButtons();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xC0101010, 0xD0101010);
        int x = leftPos, y = topPos;
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xFF26262D); g.outline(x, y, WIDTH, HEIGHT, 0xFF565662);
        g.fill(x + 4, y + 4, x + WIDTH - 4, y + 18, 0xFF1C1D23); g.fill(x + 138, y + 22, x + 139, y + 226, 0xFF454650);
        drawCategories(g, mouseX, mouseY);
        if (page == Page.MAIN) drawMain(g, mouseX, mouseY);
        else if (page == Page.RULE) drawRule(g);
        else if (page == Page.PICKER) drawPicker(g, mouseX, mouseY);
        else if (page == Page.CATEGORY) {
            label(g, "Настройки категории", 144, 24, 232, 0xFFFFCC66);
            label(g, "Порядок в терминале", 144, 45, 232, 0xFFAAAABB);
            label(g, "Место " + (order + 1) + " из " + displayedFilters().size(), 144, 86, 232, 0xFFDDDDDD);
            label(g, "Изменится после сохранения", 144, 101, 232, 0xFF888899);
            label(g, "Удаление", 144, 121, 232, 0xFFAAAABB);
        } else if (page == Page.DELETE) {
            label(g, "Удалить категорию?", 144, 24, 232, 0xFFFFCC66);
            paragraph(g, name + "\n\nОна исчезнет из терминалов сети. Предметы в хранилищах останутся на месте.", 144, 48, 232, 0xFFDDDDDD);
        } else if (page == Page.CLOSE) {
            label(g, "Есть несохранённые изменения", 144, 24, 232, 0xFFFFCC66);
            paragraph(g, "Вернитесь в редактор и сохраните категории со знаком *.\n\nПри закрытии их правки будут отменены.", 144, 48, 232, 0xFFDDDDDD);
        }
        String status = pending ? "Сохранение на сервере…" : !localMessage.isEmpty() ? localMessage
                : isDirty() ? "* Черновик — ещё не сохранён" : draft == null ? "Выберите или создайте категорию" : "Сохранено в контроллере";
        label(g, status, 8, 230, 368, pending || isDirty() ? 0xFFE0BB77 : 0xFF8DBDAB);
        if (inside(mouseX, mouseY, 8, 228, 368, 11)) tooltip(g, status, mouseX, mouseY);
    }
    private void drawCategories(GuiGraphicsExtractor g, int mx, int my) {
        List<TerminalFilter> list = displayedFilters(); label(g, "Категории: " + list.size() + "/32", 8, 24, 124, 0xFFBBBBCC);
        filterOffset = Math.clamp(filterOffset, 0, Math.max(0, list.size() - FILTER_ROWS));
        for (int row = 0; row < FILTER_ROWS && row + filterOffset < list.size(); row++) {
            TerminalFilter filter = list.get(row + filterOffset); int ry = 40 + row * 18;
            boolean selected = draft != null && filter.id().equals(draft.id());
            g.fill(leftPos + 8, topPos + ry, leftPos + 132, topPos + ry + 17, selected ? 0xFF344653 : 0xFF1D1E25);
            g.item(filter.iconStack(), leftPos + 9, topPos + ry);
            String suffix = drafts.containsKey(filter.id()) ? " *" : "";
            label(g, filter.name() + suffix, 28, ry + 4, 100, selected ? 0xFFFFFFFF : 0xFFAAAABB);
            if (inside(mx, my, 8, ry, 124, 17)) tooltip(g, filter.name() + (suffix.isEmpty() ? "\nСохранена в сети" : "\n* Есть несохранённые изменения"), mx, my);
        }
        if (list.isEmpty()) paragraph(g, menu.terminalFilterState().revision() < 0 ? "Загрузка…" : "Категорий пока нет.\nНажмите «+ Категория».", 10, 48, 120, 0xFF888899);
    }
    private void drawMain(GuiGraphicsExtractor g, int mx, int my) {
        if (draft == null) {
            label(g, "Фильтры для терминала", 144, 24, 232, 0xFFFFCC66);
            paragraph(g, "Создайте понятные категории: руды, еда, стройматериалы.\n\nОни меняют только список предметов в терминале.", 144, 48, 232, 0xFFAAAABB); return;
        }
        label(g, "Название категории", 144, 22, 232, 0xFFAAAABB);
        g.item(currentDraft().iconStack(), leftPos + 292, topPos + 35);
        label(g, "Условия · " + rules.size() + "/64", 144, 61, 232, 0xFFAAAABB);
        ruleOffset = Math.clamp(ruleOffset, 0, Math.max(0, rules.size() - RULE_ROWS));
        for (int row = 0; row < RULE_ROWS && row + ruleOffset < rules.size(); row++) {
            TerminalFilter.Rule rule = rules.get(row + ruleOffset); int ry = 76 + row * 23;
            boolean hovered = inside(mx, my, 144, ry, 232, 22);
            g.fill(leftPos + 144, topPos + ry, leftPos + 376, topPos + ry + 22, hovered ? 0xFF343741 : 0xFF1C1E25);
            g.fill(leftPos + 144, topPos + ry, leftPos + 146, topPos + ry + 22, rule.exclude() ? 0xFFBC7373 : 0xFF71AF91);
            label(g, (rule.exclude() ? "Скрывать" : "Показывать") + " · " + typeName(rule.type()), 150, ry + 2, 208, rule.exclude() ? 0xFFE6A0A0 : 0xFF9AD3B5);
            label(g, ruleValueName(rule.type(), rule.value()), 150, ry + 12, 208, 0xFFCCCCDD); label(g, ">", 364, ry + 7, 9, 0xFF888899);
            if (hovered) tooltip(g, ruleValueName(rule.type(), rule.value()) + "\n" + rule.value() + "\nНажмите, чтобы изменить или удалить условие", mx, my);
        }
        if (rules.isEmpty()) paragraph(g, "Пока показаны все предметы.\nДобавьте условие для отбора.", 150, 87, 216, 0xFF9999AA);
        else if (rules.size() > RULE_ROWS) label(g, "Прокрутите список: " + (ruleOffset + 1) + "–" + Math.min(rules.size(), ruleOffset + RULE_ROWS) + " из " + rules.size(), 144, 171, 232, 0xFF888899);
        else if (inside(mx, my, 144, 61, 232, 11)) tooltip(g, "Подходит любое включение. Исключения имеют приоритет.\nБез включений показываются все предметы, кроме исключённых.", mx, my);
    }
    private void drawRule(GuiGraphicsExtractor g) {
        label(g, editedRule < 0 ? "Добавить условие" : "Изменить условие", 144, 24, 232, 0xFFFFCC66);
        label(g, "Сравнивать", 144, 42, 232, 0xFFAAAABB);
        g.outline(leftPos + 143 + ruleType.ordinal() * 78, topPos + 54, ruleType.ordinal() == 2 ? 78 : 76, 20, 0xFF72BAC4);
        label(g, "Действие", 144, 82, 232, 0xFFAAAABB);
        g.outline(leftPos + (excluded ? 263 : 143), topPos + 94, 114, 20, excluded ? 0xFFCC9999 : 0xFF86C7A6);
        label(g, "Выбранное значение", 144, 124, 232, 0xFFAAAABB);
        label(g, ruleType == TerminalFilter.RuleType.TAG ? "Проверяется только выбранный тег" : "Образец не расходуется", 144, 190, 232, 0xFF888899);
    }
    private void drawPicker(GuiGraphicsExtractor g, int mx, int my) {
        label(g, pickingIcon ? "Выберите иконку" : "Выберите: " + typeName(ruleType), 144, 24, 232, 0xFFFFCC66);
        List<Choice> list = matchingChoices(); pickerOffset = Math.clamp(pickerOffset, 0, Math.max(0, list.size() - PICKER_ROWS));
        for (int row = 0; row < PICKER_ROWS && row + pickerOffset < list.size(); row++) {
            Choice choice = list.get(row + pickerOffset); int ry = 64 + row * 17;
            boolean hovered = inside(mx, my, 144, ry, 232, 17);
            g.fill(leftPos + 144, topPos + ry, leftPos + 376, topPos + ry + 16, hovered ? 0xFF344653 : 0xFF1B1D24);
            g.item(choice.icon(), leftPos + 145, topPos + ry); label(g, choice.name(), 164, ry + 4, 208, 0xFFDDDDDD);
            if (hovered) tooltip(g, choice.name() + "\n" + choice.value(), mx, my);
        }
        if (list.isEmpty()) paragraph(g, choices.isEmpty() ? "Нет доступных значений.\nУ образца могут отсутствовать теги." : "Ничего не найдено.\nИзмените поисковую строку.", 150, 78, 216, 0xFF9999AA);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) { label(g, "Фильтры сети", 8, 7, 368, 0xFFFFBB55, false); }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            if (page == Page.MAIN && inside(event.x(), event.y(), 8, 40, 124, FILTER_ROWS * 18)) {
                int index = filterOffset + (int) (event.y() - topPos - 40) / 18; List<TerminalFilter> list = displayedFilters();
                if (index < list.size()) { changed(); load(list.get(index)); localMessage = ""; rebuild(); }
                return true;
            }
            if (page == Page.MAIN && draft != null && inside(event.x(), event.y(), 144, 76, 232, RULE_ROWS * 23)) {
                int index = ruleOffset + (int) (event.y() - topPos - 76) / 23;
                if (index < rules.size()) editRule(index);
                return true;
            }
            if (page == Page.PICKER && inside(event.x(), event.y(), 144, 64, 232, PICKER_ROWS * 17)) {
                int index = pickerOffset + (int) (event.y() - topPos - 64) / 17; List<Choice> list = matchingChoices();
                if (index < list.size()) {
                    if (pickingIcon) { icon = list.get(index).value(); changed(); } else chosenValue = list.get(index).value();
                    show(pickerReturn);
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int delta = sy < 0 ? 1 : -1;
        if (page == Page.MAIN && inside(mx, my, 8, 40, 124, 144)) filterOffset = Math.clamp(filterOffset + delta, 0, Math.max(0, displayedFilters().size() - FILTER_ROWS));
        else if (page == Page.MAIN && inside(mx, my, 144, 76, 232, RULE_ROWS * 23)) ruleOffset = Math.clamp(ruleOffset + delta, 0, Math.max(0, rules.size() - RULE_ROWS));
        else if (page == Page.PICKER && inside(mx, my, 144, 64, 232, PICKER_ROWS * 17)) pickerOffset = Math.clamp(pickerOffset + delta, 0, Math.max(0, matchingChoices().size() - PICKER_ROWS));
        else return super.mouseScrolled(mx, my, sx, sy);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        EditBox focused = nameBox != null && nameBox.isFocused() ? nameBox : searchBox != null && searchBox.isFocused() ? searchBox : null;
        if (focused != null) {
            if (event.key() == 256) focused.setFocused(false); else focused.keyPressed(event);
            return true;
        }
        if (event.key() == 256 && page != Page.MAIN) { show(page == Page.PICKER ? pickerReturn : Page.MAIN); return true; }
        return super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent event) {
        if (nameBox != null && nameBox.isFocused()) return nameBox.charTyped(event);
        if (searchBox != null && searchBox.isFocused()) return searchBox.charTyped(event);
        return super.charTyped(event);
    }
    @Override public void onClose() { if (!drafts.isEmpty() && page != Page.CLOSE) show(Page.CLOSE); else closeNow(); }
    private void closeNow() { super.onClose(); }
    private String typeName(TerminalFilter.RuleType type) { return switch (type) { case ITEM -> "Предмет"; case TAG -> "Тег"; case MOD -> "Мод"; }; }
    private String ruleValueName(TerminalFilter.RuleType type, String value) {
        if (type == TerminalFilter.RuleType.TAG) return "#" + value;
        if (type == TerminalFilter.RuleType.MOD) return value;
        Identifier id = Identifier.tryParse(value);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id) ? value : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
    }
    private boolean inside(double mx, double my, int x, int y, int w, int h) { return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h; }
    private String fit(String text, int max) { return font.width(text) <= max ? text : font.plainSubstrByWidth(text, Math.max(0, max - font.width("…"))) + "…"; }
    private void label(GuiGraphicsExtractor g, String text, int x, int y, int max, int color) { label(g, text, x, y, max, color, true); }
    private void label(GuiGraphicsExtractor g, String text, int x, int y, int max, int color, boolean absolute) {
        g.text(font, Component.literal(fit(text, max)), x + (absolute ? leftPos : 0), y + (absolute ? topPos : 0), color, false);
    }
    private void paragraph(GuiGraphicsExtractor g, String text, int x, int y, int max, int color) {
        for (var line : font.split(Component.literal(text), max)) { g.text(font, line, leftPos + x, topPos + y, color, false); y += 12; }
    }
    private void tooltip(GuiGraphicsExtractor g, String text, int mx, int my) { g.setTooltipForNextFrame(font, font.split(Component.literal(text), Math.min(250, Math.max(120, width - 32))), mx, my); }
}
