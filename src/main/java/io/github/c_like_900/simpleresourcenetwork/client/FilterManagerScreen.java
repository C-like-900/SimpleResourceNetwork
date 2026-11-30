package io.github.c_like_900.simpleresourcenetwork.client;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.client.gui.WirelessTerminalTabs;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPackets;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPresets;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterTagLabels;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterWildcard;
import io.github.c_like_900.simpleresourcenetwork.filter.ItemAttribute;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Single-screen filter manager with embedded player inventory, Create-style sample property inspection, one-click
 * presets, and nested boolean groups supporting AND/OR and negation.
 */
public class FilterManagerScreen extends AbstractContainerScreen<FilterManagerMenu> {
    private static final int SAVE_REPLY_TIMEOUT_TICKS = 60;
    private static final int KEY_ESCAPE = 256;
    private static final int CATEGORY_ROW_HEIGHT = 18;
    private static final int TREE_ROW_HEIGHT = 18;
    private static final int SUGGESTION_ROW_HEIGHT = 18;
    private static final int PICKER_ROW_HEIGHT = 17;
    private static final int PRESET_ROW_HEIGHT = 24;

    private static final int WIDTH = 398;
    private static final int HEIGHT = 262;
    private static final int FILTER_ROWS = 6;
    private static final int TREE_ROWS = 5;
    private static final int SUGGESTION_ROWS = 5;
    private static final int PICKER_ROWS = 7;
    private static final int PRESET_ROWS = 6;

    private static final int COLOR_PANEL = 0xFF26262D;
    private static final int COLOR_PANEL_BORDER = 0xFF565662;
    private static final int COLOR_SUBPANEL = 0xFF1B1C22;
    private static final int COLOR_HEADING = 0xFFFFCC66;
    private static final int COLOR_LABEL = 0xFFAAAABB;
    private static final int COLOR_MUTED_TEXT = 0xFF888899;
    private static final int COLOR_TEXT = 0xFFDDDDDD;
    private static final int COLOR_SELECTED_ROW = 0xFF344653;
    private static final int COLOR_SLOT = 0xFF1B1C22;
    private static final int COLOR_SLOT_BORDER = 0xFF454652;

    private enum Page {
        MAIN,
        PRESETS,
        PICKER,
        DELETE,
        CLOSE
    }

    private record Choice(TerminalFilter.RuleType type, String value, String name, String detail, ItemStack icon) {}

    private record Suggestion(TerminalFilter.RuleType type, String value, String title, String detail) {}

    private record TreeRow(
            List<Integer> path,
            int depth,
            boolean isGroup,
            boolean matchAll,
            boolean exclude,
            int childCount,
            TerminalFilter.Rule rule) {}

    private final Map<String, TerminalFilter> drafts = new LinkedHashMap<>();
    private List<TerminalFilter> knownFilters = List.of();
    private TerminalFilter draft;
    private String name = "";
    private String icon = "minecraft:chest";
    private TerminalFilter.FilterGroup rootGroup = new TerminalFilter.FilterGroup(false, false, List.of());
    private List<Integer> targetGroupPath = List.of();
    private int order;

    private int filterOffset;
    private int treeOffset;
    private int suggestionOffset;
    private int pickerOffset;
    private int presetOffset;

    private int observedRevision = -1;
    private int pendingReplyTicks;
    private int pendingEditAction;
    private long observedSnapshotSerial = -1;
    private String observedMessage = "";
    private String localMessage = "";
    private String pendingFilterId = "";
    private TerminalFilter pendingFilter;
    private boolean awaitingReply;

    private ItemStack sampleStack = ItemStack.EMPTY;
    private List<Suggestion> suggestions = List.of();

    private Page page = Page.MAIN;
    private boolean pickingIcon;
    private TerminalFilter.RuleType pickerType = TerminalFilter.RuleType.ATTRIBUTE;
    private boolean pickerExclude;
    private String searchQuery = "";
    private List<Choice> choices = List.of();

    private EditBox nameBox;
    private EditBox searchBox;
    private DarkButton saveButton;
    private DarkButton newButton;
    private DarkButton presetButton;
    private DarkButton moveUpButton;
    private DarkButton moveDownButton;
    private DarkButton deleteButton;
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
        if (draft == null && page != Page.MAIN && page != Page.PRESETS && page != Page.CLOSE) {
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
        presetButton = null;
        moveUpButton = null;
        moveDownButton = null;
        deleteButton = null;

        switch (page) {
            case MAIN -> buildMainWidgets();
            case PRESETS -> buildPresetsWidgets();
            case PICKER -> buildPickerWidgets();
            case DELETE -> buildDeleteWidgets();
            case CLOSE -> buildCloseWidgets();
        }
        updateButtons();
    }

    private DarkButton button(int x, int y, int w, int h, String label, Runnable action) {
        var btn =
                addRenderableWidget(
                        DarkButton.builder(Component.literal(fit(label, w - 6)), ignored -> action.run())
                                .bounds(leftPos + x, topPos + y, w, h)
                                .build());
        if (font.width(label) > w - 6) {
            btn.setTooltip(Tooltip.create(Component.literal(label)));
        }
        return btn;
    }

    private void tip(DarkButton button, String value) {
        button.setTooltip(Tooltip.create(Component.literal(value)));
    }

    private void show(Page next) {
        page = next;
        rebuild();
    }

    private TerminalFilter currentDraft() {
        return TerminalFilter.withExpression(
                draft.id(), name.strip(), icon, Math.clamp(order, 0, TerminalFilter.MAX_FILTERS - 1), rootGroup);
    }

    private TerminalFilter saved(String id) {
        return knownFilters.stream().filter(filter -> filter.id().equals(id)).findFirst().orElse(null);
    }

    private boolean isDirty() {
        if (draft == null) {
            return false;
        }
        TerminalFilter savedFilter = saved(draft.id());
        if (savedFilter == null) {
            return true;
        }
        TerminalFilter current = currentDraft();
        return !current.name().equals(savedFilter.name())
                || !current.icon().equals(savedFilter.icon())
                || current.order() != savedFilter.order()
                || !current.effectiveExpression().equals(savedFilter.effectiveExpression());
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
        treeOffset = 0;
        targetGroupPath = List.of();
        if (filter == null) {
            name = "";
            icon = "minecraft:chest";
            rootGroup = new TerminalFilter.FilterGroup(false, false, List.of());
            order = 0;
            return;
        }
        name = filter.name();
        icon = filter.icon();
        order = filter.order();
        rootGroup = filter.effectiveExpression();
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
                TerminalFilter.withExpression(
                        UUID.randomUUID().toString(),
                        "Категория " + number,
                        "minecraft:chest",
                        list.size(),
                        new TerminalFilter.FilterGroup(false, false, List.of())));
        changed();
        page = Page.MAIN;
        filterOffset = Math.max(0, displayedFilters().size() - FILTER_ROWS);
        rebuild();
    }

    private void applyPreset(FilterPresets.Preset preset) {
        changed();
        List<TerminalFilter> list = displayedFilters();
        if (list.size() >= TerminalFilter.MAX_FILTERS) {
            return;
        }
        load(preset.create(list.size()));
        changed();
        page = Page.MAIN;
        filterOffset = Math.max(0, displayedFilters().size() - FILTER_ROWS);
        rebuild();
    }

    private void moveDraft(int direction) {
        if (draft == null) {
            return;
        }
        order = Math.clamp(order + direction, 0, Math.max(0, displayedFilters().size() - 1));
        changed();
    }

    private void setSample(ItemStack stack) {
        sampleStack = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        suggestionOffset = 0;
        rebuildSuggestions();
    }

    private void rebuildSuggestions() {
        if (sampleStack.isEmpty()) {
            suggestions = List.of();
            return;
        }
        List<Suggestion> list = new ArrayList<>();
        Identifier itemId = BuiltInRegistries.ITEM.getKey(sampleStack.getItem());
        list.add(
                new Suggestion(
                        TerminalFilter.RuleType.ITEM,
                        itemId.toString(),
                        sampleStack.getHoverName().getString(),
                        "Точный предмет (" + itemId + ")"));
        var level = minecraft != null ? minecraft.level : null;
        for (ItemAttribute attr : ItemAttribute.matchingAttributes(sampleStack, level)) {
            list.add(
                    new Suggestion(
                            TerminalFilter.RuleType.ATTRIBUTE,
                            attr.id(),
                            attr.label(),
                            "Свойство: " + attr.description()));
        }
        sampleStack
                .typeHolder()
                .tags()
                .map(tag -> tag.location().toString())
                .sorted()
                .forEach(
                        tagId ->
                                list.add(
                                        new Suggestion(
                                                TerminalFilter.RuleType.TAG,
                                                tagId,
                                                FilterTagLabels.tagLabel(tagId),
                                                "Тег #" + tagId)));
        String ns = itemId.getNamespace();
        list.add(
                new Suggestion(
                        TerminalFilter.RuleType.MOD,
                        ns,
                        "Мод: " + FilterTagLabels.modDisplayName(ns),
                        "Все предметы мода " + ns));
        suggestions = List.copyOf(list);
    }

    private void addRuleToTarget(TerminalFilter.Rule rule) {
        if (draft == null) {
            return;
        }
        if (rootGroup.totalNodes() + 1 > TerminalFilter.MAX_RULES) {
            localMessage = "Достигнут лимит условий: " + TerminalFilter.MAX_RULES + ".";
            return;
        }
        TerminalFilter.FilterGroup target = groupAtPath(rootGroup, targetGroupPath);
        if (target == null) {
            targetGroupPath = List.of();
        }
        TerminalFilter.FilterNode newNode = new TerminalFilter.FilterNode.Condition(rule);
        rootGroup =
                transformGroup(
                        rootGroup,
                        targetGroupPath,
                        group -> {
                            if (group.children().contains(newNode)) {
                                return group;
                            }
                            List<TerminalFilter.FilterNode> next = new ArrayList<>(group.children());
                            next.add(newNode);
                            return new TerminalFilter.FilterGroup(group.matchAll(), group.exclude(), next);
                        });
        changed();
    }

    private void addNestedGroup() {
        if (draft == null) {
            return;
        }
        if (rootGroup.totalNodes() + 1 > TerminalFilter.MAX_RULES) {
            localMessage = "Достигнут лимит условий: " + TerminalFilter.MAX_RULES + ".";
            return;
        }
        if (targetGroupPath.size() + 1 >= TerminalFilter.MAX_GROUP_DEPTH) {
            localMessage = "Максимальная вложенность групп — " + TerminalFilter.MAX_GROUP_DEPTH + ".";
            return;
        }
        List<Integer> createdPath = new ArrayList<>(targetGroupPath);
        rootGroup =
                transformGroup(
                        rootGroup,
                        targetGroupPath,
                        group -> {
                            List<TerminalFilter.FilterNode> next = new ArrayList<>(group.children());
                            createdPath.add(next.size());
                            next.add(
                                    new TerminalFilter.FilterNode.Group(
                                            new TerminalFilter.FilterGroup(true, false, List.of())));
                            return new TerminalFilter.FilterGroup(group.matchAll(), group.exclude(), next);
                        });
        targetGroupPath = List.copyOf(createdPath);
        changed();
    }

    private void toggleRootMatchAll() {
        rootGroup = new TerminalFilter.FilterGroup(!rootGroup.matchAll(), rootGroup.exclude(), rootGroup.children());
        changed();
    }

    private void toggleRootExclude() {
        rootGroup = new TerminalFilter.FilterGroup(rootGroup.matchAll(), !rootGroup.exclude(), rootGroup.children());
        changed();
    }

    private void toggleGroupMatchAll(List<Integer> path) {
        rootGroup =
                transformGroup(
                        rootGroup,
                        path,
                        group -> new TerminalFilter.FilterGroup(!group.matchAll(), group.exclude(), group.children()));
        changed();
    }

    private void toggleGroupExclude(List<Integer> path) {
        rootGroup =
                transformGroup(
                        rootGroup,
                        path,
                        group -> new TerminalFilter.FilterGroup(group.matchAll(), !group.exclude(), group.children()));
        changed();
    }

    private void toggleConditionExclude(List<Integer> path) {
        rootGroup =
                transformNode(
                        rootGroup,
                        path,
                        node -> {
                            if (node instanceof TerminalFilter.FilterNode.Condition c) {
                                return new TerminalFilter.FilterNode.Condition(
                                        new TerminalFilter.Rule(
                                                c.rule().type(), c.rule().value(), !c.rule().exclude()));
                            }
                            return node;
                        });
        changed();
    }

    private void removeNodeAt(List<Integer> path) {
        if (path.isEmpty()) {
            return;
        }
        List<Integer> parentPath = path.subList(0, path.size() - 1);
        int childIndex = path.getLast();
        rootGroup =
                transformGroup(
                        rootGroup,
                        parentPath,
                        group -> {
                            if (childIndex < 0 || childIndex >= group.children().size()) {
                                return group;
                            }
                            List<TerminalFilter.FilterNode> next = new ArrayList<>(group.children());
                            next.remove(childIndex);
                            return new TerminalFilter.FilterGroup(group.matchAll(), group.exclude(), next);
                        });
        if (pathStartsWith(targetGroupPath, path)) {
            targetGroupPath = List.copyOf(parentPath);
        } else if (targetGroupPath.size() > parentPath.size() && pathStartsWith(targetGroupPath, parentPath)) {
            int idx = targetGroupPath.get(parentPath.size());
            if (idx > childIndex) {
                List<Integer> adjusted = new ArrayList<>(targetGroupPath);
                adjusted.set(parentPath.size(), idx - 1);
                targetGroupPath = List.copyOf(adjusted);
            }
        }
        changed();
    }

    private static boolean pathStartsWith(List<Integer> path, List<Integer> prefix) {
        if (prefix.size() > path.size()) {
            return false;
        }
        for (int i = 0; i < prefix.size(); i++) {
            if (!Objects.equals(path.get(i), prefix.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static TerminalFilter.FilterGroup groupAtPath(TerminalFilter.FilterGroup root, List<Integer> path) {
        TerminalFilter.FilterGroup current = root;
        for (int idx : path) {
            if (idx < 0 || idx >= current.children().size()) {
                return null;
            }
            if (current.children().get(idx) instanceof TerminalFilter.FilterNode.Group g) {
                current = g.group();
            } else {
                return null;
            }
        }
        return current;
    }

    private static TerminalFilter.FilterGroup transformGroup(
            TerminalFilter.FilterGroup group,
            List<Integer> path,
            java.util.function.UnaryOperator<TerminalFilter.FilterGroup> mapper) {
        if (path.isEmpty()) {
            return mapper.apply(group);
        }
        int head = path.getFirst();
        if (head < 0 || head >= group.children().size()) {
            return group;
        }
        List<TerminalFilter.FilterNode> next = new ArrayList<>(group.children());
        if (next.get(head) instanceof TerminalFilter.FilterNode.Group sub) {
            next.set(
                    head,
                    new TerminalFilter.FilterNode.Group(
                            transformGroup(sub.group(), path.subList(1, path.size()), mapper)));
        }
        return new TerminalFilter.FilterGroup(group.matchAll(), group.exclude(), next);
    }

    private static TerminalFilter.FilterGroup transformNode(
            TerminalFilter.FilterGroup group,
            List<Integer> path,
            java.util.function.UnaryOperator<TerminalFilter.FilterNode> mapper) {
        if (path.isEmpty()) {
            return group;
        }
        int head = path.getFirst();
        if (head < 0 || head >= group.children().size()) {
            return group;
        }
        List<TerminalFilter.FilterNode> next = new ArrayList<>(group.children());
        if (path.size() == 1) {
            next.set(head, mapper.apply(next.get(head)));
        } else if (next.get(head) instanceof TerminalFilter.FilterNode.Group sub) {
            next.set(
                    head,
                    new TerminalFilter.FilterNode.Group(
                            transformNode(sub.group(), path.subList(1, path.size()), mapper)));
        }
        return new TerminalFilter.FilterGroup(group.matchAll(), group.exclude(), next);
    }

    private List<TreeRow> flattenTree() {
        List<TreeRow> rows = new ArrayList<>();
        appendTreeRows(rows, rootGroup, List.of(), 0);
        return rows;
    }

    private static void appendTreeRows(
            List<TreeRow> rows, TerminalFilter.FilterGroup group, List<Integer> prefix, int depth) {
        for (int i = 0; i < group.children().size(); i++) {
            List<Integer> childPath = new ArrayList<>(prefix);
            childPath.add(i);
            List<Integer> immutablePath = List.copyOf(childPath);
            TerminalFilter.FilterNode node = group.children().get(i);
            switch (node) {
                case TerminalFilter.FilterNode.Condition c ->
                        rows.add(new TreeRow(immutablePath, depth, false, false, c.rule().exclude(), 0, c.rule()));
                case TerminalFilter.FilterNode.Group g -> {
                    rows.add(
                            new TreeRow(
                                    immutablePath,
                                    depth,
                                    true,
                                    g.group().matchAll(),
                                    g.group().exclude(),
                                    g.group().children().size(),
                                    null));
                    appendTreeRows(rows, g.group(), immutablePath, depth + 1);
                }
            }
        }
    }

    private void openPicker(boolean forIcon, TerminalFilter.RuleType type) {
        pickingIcon = forIcon;
        pickerType = type;
        pickerExclude = false;
        pickerOffset = 0;
        searchQuery = "";
        rebuildPickerChoices();
        show(Page.PICKER);
    }

    private void rebuildPickerChoices() {
        List<Choice> list = new ArrayList<>();
        if (pickingIcon || pickerType == TerminalFilter.RuleType.ITEM) {
            BuiltInRegistries.ITEM.forEach(
                    item -> {
                        if (item != Items.AIR) {
                            ItemStack stack = new ItemStack(item);
                            String id = BuiltInRegistries.ITEM.getKey(item).toString();
                            list.add(
                                    new Choice(
                                            TerminalFilter.RuleType.ITEM,
                                            id,
                                            stack.getHoverName().getString(),
                                            id,
                                            stack));
                        }
                    });
        } else if (pickerType == TerminalFilter.RuleType.ATTRIBUTE) {
            for (ItemAttribute attr : ItemAttribute.values()) {
                list.add(
                        new Choice(
                                TerminalFilter.RuleType.ATTRIBUTE,
                                attr.id(),
                                attr.label(),
                                attr.description(),
                                new ItemStack(Items.NAME_TAG)));
            }
        } else if (pickerType == TerminalFilter.RuleType.TAG) {
            BuiltInRegistries.ITEM
                    .getTags()
                    .forEach(
                            tag -> {
                                String id = tag.key().location().toString();
                                if (tag.size() > 0) {
                                    list.add(
                                            new Choice(
                                                    TerminalFilter.RuleType.TAG,
                                                    id,
                                                    FilterTagLabels.tagLabel(id),
                                                    "#" + id,
                                                    new ItemStack(tag.get(0).value())));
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
                                list.add(
                                        new Choice(
                                                TerminalFilter.RuleType.MOD,
                                                namespace,
                                                FilterTagLabels.modDisplayName(namespace),
                                                namespace,
                                                sample));
                            });
        }
        list.sort(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::value));
        choices = List.copyOf(list);
    }

    private List<Choice> matchingChoices() {
        String rawQuery = searchQuery.strip().toLowerCase(Locale.ROOT);
        String query = stripRulePrefix(rawQuery);
        List<Choice> matched =
                query.isEmpty()
                        ? choices
                        : choices.stream()
                                .filter(
                                        choice ->
                                                FilterWildcard.matchesSearch(query, choice.value())
                                                        || FilterWildcard.matchesSearch(query, choice.name())
                                                        || FilterWildcard.matchesSearch(query, choice.detail()))
                                .toList();
        if (!pickingIcon && pickerType != TerminalFilter.RuleType.ATTRIBUTE && FilterWildcard.hasWildcard(query)) {
            boolean allowColon = pickerType != TerminalFilter.RuleType.MOD;
            if (FilterWildcard.isValidRulePattern(query, allowColon)) {
                int exactMatches = countExactWildcardMatches(query);
                ItemStack iconStack = matched.isEmpty() ? new ItemStack(Items.NAME_TAG) : matched.getFirst().icon();
                String prefix =
                        pickerType == TerminalFilter.RuleType.TAG
                                ? "#"
                                : pickerType == TerminalFilter.RuleType.MOD ? "@" : "";
                Choice wildcardChoice =
                        new Choice(
                                pickerType,
                                query,
                                "+ Шаблон: " + prefix + query + " (совпад.: " + exactMatches + ")",
                                "Добавить правило-шаблон " + prefix + query + " (точное совпадение по маске *)",
                                iconStack);
                List<Choice> combined = new ArrayList<>(matched.size() + 1);
                combined.add(wildcardChoice);
                combined.addAll(matched);
                return combined;
            }
        }
        return matched;
    }

    private String stripRulePrefix(String query) {
        if (!pickingIcon && pickerType == TerminalFilter.RuleType.TAG && query.startsWith("#")) {
            return query.substring(1);
        }
        if (!pickingIcon && pickerType == TerminalFilter.RuleType.MOD && query.startsWith("@")) {
            return query.substring(1);
        }
        return query;
    }

    private int countExactWildcardMatches(String pattern) {
        int count = 0;
        for (Choice choice : choices) {
            boolean matches =
                    pickerType == TerminalFilter.RuleType.MOD
                            ? FilterWildcard.matchesGlob(pattern, choice.value())
                            : FilterWildcard.matchesIdentifierOrPath(pattern, choice.value());
            if (matches) {
                count++;
            }
        }
        return count;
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
                && first.effectiveExpression().equals(second.effectiveExpression());
    }

    private boolean receiveState() {
        var state = menu.terminalFilterState();
        if (state.revision() < 0 || observedSnapshotSerial == state.snapshotSerial()) {
            return false;
        }
        observedSnapshotSerial = state.snapshotSerial();
        boolean revisionChanged = observedRevision != state.revision();
        boolean messageChanged = !observedMessage.equals(state.message());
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
            localMessage =
                    !state.message().isEmpty()
                            ? state.message()
                            : applied ? "Сохранено." : "Сеть обновилась. Проверьте изменения.";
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
        if (draft == null && page == Page.DELETE) {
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
        boolean canCreate = ready && displayedFilters().size() < TerminalFilter.MAX_FILTERS && !awaitingReply;
        if (saveButton != null) {
            saveButton.active = ready && isDirty() && !awaitingReply;
        }
        if (newButton != null) {
            newButton.active = canCreate;
        }
        if (presetButton != null) {
            presetButton.active = canCreate;
        }
        if (moveUpButton != null) {
            moveUpButton.active = draft != null && order > 0;
        }
        if (moveDownButton != null) {
            moveDownButton.active = draft != null && order < displayedFilters().size() - 1;
        }
        if (deleteButton != null) {
            deleteButton.active = draft != null && !awaitingReply;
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
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, COLOR_PANEL);
        graphics.outline(x, y, WIDTH, HEIGHT, COLOR_PANEL_BORDER);
        graphics.fill(x + 4, y + 4, x + WIDTH - 4, y + 18, 0xFF1C1D23);
        graphics.fill(x + 120, y + 20, x + 121, y + 178, 0xFF454650);
        graphics.fill(x + 6, y + 178, x + WIDTH - 6, y + 179, 0xFF454650);

        drawPlayerInventoryBackdrop(graphics);
        drawCategories(graphics, mouseX, mouseY);
        switch (page) {
            case MAIN -> drawMain(graphics, mouseX, mouseY);
            case PRESETS -> drawPresets(graphics, mouseX, mouseY);
            case PICKER -> drawPicker(graphics, mouseX, mouseY);
            case DELETE -> {
                label(graphics, "Удалить категорию?", 126, 24, 260, COLOR_HEADING);
                paragraph(
                        graphics,
                        name + "\n\nОна исчезнет из закладок терминала. Предметы в сети останутся на месте.",
                        126,
                        48,
                        260,
                        COLOR_TEXT);
            }
            case CLOSE -> {
                label(graphics, "Есть несохранённые изменения", 126, 24, 260, COLOR_HEADING);
                paragraph(
                        graphics,
                        "Вернитесь в редактор и нажмите «Сохранить».\n\nПри закрытии несохранённые правки отменятся.",
                        126,
                        48,
                        260,
                        COLOR_TEXT);
            }
        }
        String status = statusMessage();
        label(graphics, status, 178, 223, 214, awaitingReply || isDirty() ? 0xFFE0BB77 : 0xFF8DBDAB);
        if (inside(mouseX, mouseY, 178, 221, 214, 11)) {
            tooltip(graphics, status, mouseX, mouseY);
        }
    }

    private void drawPlayerInventoryBackdrop(GuiGraphicsExtractor graphics) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int sx = leftPos + 8 + col * 18 - 1;
                int sy = topPos + 182 + row * 18 - 1;
                graphics.fill(sx, sy, sx + 18, sy + 18, COLOR_SLOT);
                graphics.outline(sx, sy, 18, 18, COLOR_SLOT_BORDER);
            }
        }
        for (int col = 0; col < 9; col++) {
            int sx = leftPos + 8 + col * 18 - 1;
            int sy = topPos + 239 - 1;
            graphics.fill(sx, sy, sx + 18, sy + 18, COLOR_SLOT);
            graphics.outline(sx, sy, 18, 18, COLOR_SLOT_BORDER);
        }
    }

    private void drawCategories(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        List<TerminalFilter> list = displayedFilters();
        label(graphics, "Категории: " + list.size() + "/32", 8, 22, 110, 0xFFBBBBCC);
        filterOffset = Math.clamp(filterOffset, 0, Math.max(0, list.size() - FILTER_ROWS));
        for (int row = 0; row < FILTER_ROWS && row + filterOffset < list.size(); row++) {
            TerminalFilter filter = list.get(row + filterOffset);
            int rowY = 33 + row * CATEGORY_ROW_HEIGHT;
            boolean selected = draft != null && filter.id().equals(draft.id());
            graphics.fill(
                    leftPos + 6,
                    topPos + rowY,
                    leftPos + 116,
                    topPos + rowY + 17,
                    selected ? COLOR_SELECTED_ROW : 0xFF1D1E25);
            if (selected) {
                graphics.outline(leftPos + 6, topPos + rowY, 110, 17, 0xFF66CCD9);
            }
            graphics.item(filter.iconStack(), leftPos + 7, topPos + rowY);
            String suffix = drafts.containsKey(filter.id()) ? " *" : "";
            label(graphics, filter.name() + suffix, 26, rowY + 4, 86, selected ? 0xFFFFFFFF : COLOR_LABEL);
            if (inside(mouseX, mouseY, 6, rowY, 110, 17)) {
                tooltip(
                        graphics,
                        filter.name() + (suffix.isEmpty() ? "\nСохранена" : "\n* Есть несохранённые правки"),
                        mouseX,
                        mouseY);
            }
        }
        if (list.isEmpty()) {
            paragraph(
                    graphics,
                    menu.terminalFilterState().revision() < 0
                            ? "Загрузка…"
                            : "Нет категорий.\nНажмите «+ Новая»\nили «Шаблон».",
                    8,
                    40,
                    108,
                    COLOR_MUTED_TEXT);
        }
    }

    private void drawMain(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (draft == null) {
            label(graphics, "Быстрые фильтры для закладок терминала", 126, 24, 264, COLOR_HEADING);
            paragraph(
                    graphics,
                    "Создайте категорию с нуля или выберите готовый шаблон.\n\n"
                            + "Совет: положите любой предмет в «Образец» (или Shift+клик по инвентарю), чтобы в 1 клик"
                            + " добавлять его свойства, теги и отрицания.",
                    126,
                    46,
                    264,
                    COLOR_LABEL);
            drawFormulaSummary(graphics, "Категория не выбрана");
            return;
        }

        // Category icon ghost slot (x=280, y=24)
        boolean hoverIcon = inside(mouseX, mouseY, 280, 24, 18, 18);
        graphics.fill(leftPos + 280, topPos + 24, leftPos + 298, topPos + 42, COLOR_SLOT);
        graphics.outline(leftPos + 280, topPos + 24, 18, 18, hoverIcon ? 0xFF66CCD9 : COLOR_SLOT_BORDER);
        graphics.item(currentDraft().iconStack(), leftPos + 281, topPos + 25);
        if (hoverIcon) {
            tooltip(graphics, "Иконка закладки\nКлик предметом с курсора заменит иконку", mouseX, mouseY);
        }

        drawRuleTree(graphics, mouseX, mouseY);
        drawSampleInspector(graphics, mouseX, mouseY);
        drawFormulaSummary(graphics, "Правила: " + describeGroup(rootGroup));
    }

    private void drawRuleTree(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean rootSelected = targetGroupPath.isEmpty();
        graphics.fill(leftPos + 124, topPos + 48, leftPos + 254, topPos + 63, COLOR_SUBPANEL);
        graphics.outline(leftPos + 124, topPos + 48, 130, 15, rootSelected ? 0xFF66CCD9 : 0xFF3E404C);

        // Root mode button (x=125..204) and root NOT toggle (x=206..230)
        boolean hoverMode = inside(mouseX, mouseY, 125, 49, 80, 13);
        graphics.fill(leftPos + 125, topPos + 49, leftPos + 205, topPos + 62, hoverMode ? 0xFF2E3A46 : 0xFF232731);
        label(graphics, rootGroup.matchAll() ? "Все (И)" : "Любое (ИЛИ)", 128, 51, 76, 0xFF91DFBF);
        if (hoverMode) {
            tooltip(
                    graphics,
                    rootGroup.matchAll()
                            ? "Режим И: должны совпасть все пункты ниже\nКлик — переключить на ИЛИ"
                            : "Режим ИЛИ: подходит любой пункт ниже\nКлик — переключить на И",
                    mouseX,
                    mouseY);
        }

        boolean hoverNot = inside(mouseX, mouseY, 207, 49, 24, 13);
        graphics.fill(
                leftPos + 207,
                topPos + 49,
                leftPos + 231,
                topPos + 62,
                rootGroup.exclude() ? 0xFF6B2D32 : (hoverNot ? 0xFF32343E : 0xFF23252C));
        label(graphics, "НЕ", 213, 51, 16, rootGroup.exclude() ? 0xFFFFB5B5 : COLOR_MUTED_TEXT);
        if (hoverNot) {
            tooltip(graphics, "Отрицание всей корневой группы: НЕ (...)", mouseX, mouseY);
        }

        graphics.fill(leftPos + 124, topPos + 64, leftPos + 254, topPos + 157, COLOR_SUBPANEL);
        graphics.outline(leftPos + 124, topPos + 64, 130, 93, 0xFF353742);

        List<TreeRow> rows = flattenTree();
        treeOffset = Math.clamp(treeOffset, 0, Math.max(0, rows.size() - TREE_ROWS));
        for (int row = 0; row < TREE_ROWS && row + treeOffset < rows.size(); row++) {
            TreeRow item = rows.get(row + treeOffset);
            int rowY = 66 + row * TREE_ROW_HEIGHT;
            int indent = Math.min(24, item.depth() * 8);
            int rowX = 126 + indent;
            int rowW = 126 - indent;
            boolean hovered = inside(mouseX, mouseY, rowX, rowY, rowW, 17);
            boolean selectedGroup = item.isGroup() && item.path().equals(targetGroupPath);

            int bg =
                    selectedGroup
                            ? COLOR_SELECTED_ROW
                            : (hovered ? 0xFF2D313C : (item.isGroup() ? 0xFF22252F : 0xFF1E2028));
            graphics.fill(leftPos + rowX, topPos + rowY, leftPos + rowX + rowW, topPos + rowY + 17, bg);
            if (selectedGroup) {
                graphics.outline(leftPos + rowX, topPos + rowY, rowW, 17, 0xFF66CCD9);
            }

            // Delete [x] at right end (rowX + rowW - 14 .. rowX + rowW)
            int delX = rowX + rowW - 14;
            boolean hoverDel = inside(mouseX, mouseY, delX, rowY + 1, 13, 15);
            graphics.fill(
                    leftPos + delX,
                    topPos + rowY + 1,
                    leftPos + delX + 13,
                    topPos + rowY + 16,
                    hoverDel ? 0xFF7B3034 : 0xFF2B2D36);
            label(graphics, "×", delX + 4, rowY + 4, 10, hoverDel ? 0xFFFFFFFF : 0xFFCC8888);

            if (item.isGroup()) {
                int notW = 18;
                boolean hoverGNot = inside(mouseX, mouseY, rowX + 1, rowY + 1, notW, 15);
                graphics.fill(
                        leftPos + rowX + 1,
                        topPos + rowY + 1,
                        leftPos + rowX + 1 + notW,
                        topPos + rowY + 16,
                        item.exclude() ? 0xFF6B2D32 : (hoverGNot ? 0xFF353844 : 0xFF282B34));
                label(graphics, "НЕ", rowX + 3, rowY + 4, 16, item.exclude() ? 0xFFFFB5B5 : COLOR_MUTED_TEXT);

                String opText = (item.matchAll() ? "И" : "ИЛИ") + " (" + item.childCount() + ")";
                label(graphics, opText, rowX + 22, rowY + 4, delX - (rowX + 24), 0xFF9CD8E2);
                if (hovered && !hoverDel) {
                    tooltip(
                            graphics,
                            (item.exclude() ? "НЕ (" : "(")
                                    + (item.matchAll() ? "Все из" : "Любое из")
                                    + " · "
                                    + item.childCount()
                                    + ")\n"
                                    + "Клик по «НЕ» — инверсия группы\n"
                                    + "Клик по строке — добавлять правила сюда\n"
                                    + "Двойной клик по названию — И/ИЛИ",
                            mouseX,
                            mouseY);
                }
            } else {
                TerminalFilter.Rule r = item.rule();
                graphics.fill(
                        leftPos + rowX,
                        topPos + rowY,
                        leftPos + rowX + 2,
                        topPos + rowY + 17,
                        r.exclude() ? 0xFFBC7373 : 0xFF71AF91);
                String prefix = r.exclude() ? "НЕ " : "";
                label(
                        graphics,
                        prefix + ruleDisplayName(r),
                        rowX + 5,
                        rowY + 4,
                        delX - (rowX + 7),
                        r.exclude() ? 0xFFE8A4A4 : COLOR_TEXT);
                if (hovered && !hoverDel) {
                    tooltip(
                            graphics,
                            (r.exclude() ? "Отрицание (НЕ): " : "Включение: ")
                                    + ruleDisplayName(r)
                                    + "\n"
                                    + r.value()
                                    + "\nКлик по строке переключает «НЕ»",
                            mouseX,
                            mouseY);
                }
            }
        }
        if (rows.isEmpty()) {
            paragraph(
                    graphics,
                    rootGroup.exclude()
                            ? "Пустая группа с НЕ:\nскрывает всё."
                            : "Пока без условий:\nвидны все предметы.",
                    130,
                    76,
                    118,
                    COLOR_MUTED_TEXT);
        }
    }

    private void drawSampleInspector(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Sample Ghost Slot (x=258, y=48)
        boolean hoverSample = inside(mouseX, mouseY, 258, 48, 18, 18);
        graphics.fill(leftPos + 258, topPos + 48, leftPos + 276, topPos + 66, COLOR_SLOT);
        graphics.outline(leftPos + 258, topPos + 48, 18, 18, hoverSample ? 0xFF66CCD9 : COLOR_SLOT_BORDER);
        if (!sampleStack.isEmpty()) {
            graphics.item(sampleStack, leftPos + 259, topPos + 49);
            label(graphics, sampleStack.getHoverName().getString(), 280, 52, 96, COLOR_HEADING);
            boolean hoverClear = inside(mouseX, mouseY, 378, 50, 14, 14);
            graphics.fill(leftPos + 378, topPos + 50, leftPos + 392, topPos + 64, hoverClear ? 0xFF7B3034 : 0xFF282A33);
            label(graphics, "×", 382, 53, 10, COLOR_TEXT);
        } else {
            label(graphics, "Образец (клик)", 280, 52, 112, COLOR_MUTED_TEXT);
        }
        if (hoverSample) {
            tooltip(
                    graphics,
                    "Слот образца\n"
                        + "Клик предметом с курсора или Shift+ЛКМ по предмету в инвентаре покажет его свойства и теги",
                    mouseX,
                    mouseY);
        }

        graphics.fill(leftPos + 258, topPos + 68, leftPos + 392, topPos + 157, COLOR_SUBPANEL);
        graphics.outline(leftPos + 258, topPos + 68, 134, 89, 0xFF353742);

        if (sampleStack.isEmpty()) {
            paragraph(
                    graphics,
                    "Положите предмет в\n"
                            + "слот выше — появятся\n"
                            + "его свойства, теги и мод.\n\n"
                            + "[+] добавить\n"
                            + "[−] добавить с НЕ",
                    264,
                    75,
                    122,
                    COLOR_MUTED_TEXT);
            return;
        }

        suggestionOffset = Math.clamp(suggestionOffset, 0, Math.max(0, suggestions.size() - SUGGESTION_ROWS));
        for (int row = 0; row < SUGGESTION_ROWS && row + suggestionOffset < suggestions.size(); row++) {
            Suggestion s = suggestions.get(row + suggestionOffset);
            int rowY = 70 + row * SUGGESTION_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, 260, rowY, 130, 17);
            graphics.fill(
                    leftPos + 260, topPos + rowY, leftPos + 390, topPos + rowY + 17, hovered ? 0xFF2D313C : 0xFF1F2129);
            label(graphics, s.title(), 263, rowY + 4, 93, COLOR_TEXT);

            // [+] at x=359..373, [-] at x=375..389
            boolean hoverPlus = inside(mouseX, mouseY, 359, rowY + 1, 14, 15);
            boolean hoverMinus = inside(mouseX, mouseY, 375, rowY + 1, 14, 15);
            graphics.fill(
                    leftPos + 359,
                    topPos + rowY + 1,
                    leftPos + 373,
                    topPos + rowY + 16,
                    hoverPlus ? 0xFF2E7D32 : 0xFF204824);
            label(graphics, "+", 363, rowY + 4, 10, 0xFFCCFFCC);
            graphics.fill(
                    leftPos + 375,
                    topPos + rowY + 1,
                    leftPos + 389,
                    topPos + rowY + 16,
                    hoverMinus ? 0xFF8A2B2B : 0xFF4D2225);
            label(graphics, "−", 379, rowY + 4, 10, 0xFFFFCCCC);

            if (hovered && !hoverPlus && !hoverMinus) {
                tooltip(graphics, s.title() + "\n" + s.detail() + "\n[+] показать · [−] НЕ", mouseX, mouseY);
            } else if (hoverPlus) {
                tooltip(graphics, "Добавить: " + s.title(), mouseX, mouseY);
            } else if (hoverMinus) {
                tooltip(graphics, "Добавить отрицание: НЕ " + s.title(), mouseX, mouseY);
            }
        }
    }

    private void drawPresets(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(graphics, "Готовые шаблоны категорий (1 клик)", 126, 24, 264, COLOR_HEADING);
        List<FilterPresets.Preset> presets = FilterPresets.all();
        presetOffset = Math.clamp(presetOffset, 0, Math.max(0, presets.size() - PRESET_ROWS));
        for (int row = 0; row < PRESET_ROWS && row + presetOffset < presets.size(); row++) {
            FilterPresets.Preset preset = presets.get(row + presetOffset);
            int rowY = 42 + row * PRESET_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, 126, rowY, 264, 22);
            graphics.fill(
                    leftPos + 126,
                    topPos + rowY,
                    leftPos + 390,
                    topPos + rowY + 22,
                    hovered ? COLOR_SELECTED_ROW : COLOR_SUBPANEL);
            graphics.outline(leftPos + 126, topPos + rowY, 264, 22, hovered ? 0xFF66CCD9 : 0xFF3A3C48);
            TerminalFilter temp = preset.create(0);
            graphics.item(temp.iconStack(), leftPos + 129, topPos + rowY + 3);
            label(graphics, preset.name(), 149, rowY + 3, 232, COLOR_TEXT);
            label(graphics, describeGroup(preset.group()), 149, rowY + 12, 232, COLOR_MUTED_TEXT);
            if (hovered) {
                tooltip(graphics, preset.name() + "\n" + describeGroup(preset.group()), mouseX, mouseY);
            }
        }
        drawFormulaSummary(graphics, "Выберите шаблон — его можно будет сразу доработать");
    }

    private void drawPicker(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(
                graphics,
                pickingIcon ? "Выберите иконку" : "Выбор: " + pickerTypeName(pickerType),
                126,
                22,
                200,
                COLOR_HEADING);
        if (!pickingIcon) {
            label(
                    graphics,
                    pickerExclude ? "Режим: НЕ" : "Режим: Показывать",
                    126,
                    56,
                    120,
                    pickerExclude ? 0xFFE6A0A0 : 0xFF9AD3B5);
        }
        List<Choice> list = matchingChoices();
        pickerOffset = Math.clamp(pickerOffset, 0, Math.max(0, list.size() - PICKER_ROWS));
        for (int row = 0; row < PICKER_ROWS && row + pickerOffset < list.size(); row++) {
            Choice choice = list.get(row + pickerOffset);
            int rowY = 74 + row * PICKER_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, 126, rowY, 264, 16);
            graphics.fill(
                    leftPos + 126,
                    topPos + rowY,
                    leftPos + 390,
                    topPos + rowY + 16,
                    hovered ? COLOR_SELECTED_ROW : COLOR_SUBPANEL);
            graphics.item(choice.icon(), leftPos + 127, topPos + rowY);
            label(graphics, choice.name(), 146, rowY + 4, 240, COLOR_TEXT);
            if (hovered) {
                tooltip(graphics, choice.name() + "\n" + choice.detail(), mouseX, mouseY);
            }
        }
        drawFormulaSummary(graphics, "Клик по строке сразу выберет значение");
    }

    private void drawFormulaSummary(GuiGraphicsExtractor graphics, String text) {
        graphics.fill(leftPos + 178, topPos + 182, leftPos + 392, topPos + 219, COLOR_SUBPANEL);
        graphics.outline(leftPos + 178, topPos + 182, 214, 37, 0xFF353742);
        int y = 185;
        int lineCount = 0;
        for (var line : font.split(Component.literal(text), 206)) {
            if (lineCount++ >= 3) {
                break;
            }
            graphics.text(font, line, leftPos + 182, topPos + y, COLOR_LABEL, false);
            y += 11;
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        label(graphics, "Фильтры сети", 8, 7, 380, COLOR_HEADING, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            // Left category list click
            if (inside(event.x(), event.y(), 6, 33, 110, FILTER_ROWS * CATEGORY_ROW_HEIGHT)) {
                int index = filterOffset + (int) (event.y() - topPos - 33) / CATEGORY_ROW_HEIGHT;
                List<TerminalFilter> list = displayedFilters();
                if (index < list.size()) {
                    changed();
                    load(list.get(index));
                    localMessage = "";
                    page = Page.MAIN;
                    rebuild();
                }
                return true;
            }

            // Shift+click any player inventory slot -> copy item straight into Sample without picking it up
            if (event.hasShiftDown() && page == Page.MAIN) {
                for (int i = 0; i < menu.slots.size(); i++) {
                    var slot = menu.slots.get(i);
                    if (inside(event.x(), event.y(), slot.x, slot.y, 16, 16)) {
                        if (slot.hasItem()) {
                            setSample(slot.getItem());
                        }
                        return true;
                    }
                }
            }

            if (page == Page.MAIN && draft != null) {
                // Click icon slot with carried item -> assign icon directly; empty cursor -> open picker
                if (inside(event.x(), event.y(), 280, 24, 18, 18)) {
                    ItemStack carried = menu.getCarried();
                    if (!carried.isEmpty()) {
                        icon = BuiltInRegistries.ITEM.getKey(carried.getItem()).toString();
                        changed();
                    } else {
                        openPicker(true, TerminalFilter.RuleType.ITEM);
                    }
                    return true;
                }
                // Click Sample ghost slot
                if (inside(event.x(), event.y(), 258, 48, 18, 18)) {
                    if (!menu.getCarried().isEmpty()) {
                        setSample(menu.getCarried());
                    }
                    return true;
                }
                if (!sampleStack.isEmpty() && inside(event.x(), event.y(), 378, 50, 14, 14)) {
                    setSample(ItemStack.EMPTY);
                    return true;
                }
                // Root group mode / NOT / select root
                if (inside(event.x(), event.y(), 125, 49, 80, 13)) {
                    toggleRootMatchAll();
                    return true;
                }
                if (inside(event.x(), event.y(), 207, 49, 24, 13)) {
                    toggleRootExclude();
                    return true;
                }
                if (inside(event.x(), event.y(), 124, 48, 130, 15)) {
                    targetGroupPath = List.of();
                    return true;
                }
                // Rule tree rows
                if (inside(event.x(), event.y(), 124, 66, 130, TREE_ROWS * TREE_ROW_HEIGHT)) {
                    int row = (int) (event.y() - topPos - 66) / TREE_ROW_HEIGHT;
                    List<TreeRow> rows = flattenTree();
                    int index = treeOffset + row;
                    if (index < rows.size()) {
                        TreeRow item = rows.get(index);
                        int indent = Math.min(24, item.depth() * 8);
                        int rowX = 126 + indent;
                        int rowW = 126 - indent;
                        int delX = rowX + rowW - 14;
                        if (inside(event.x(), event.y(), delX, 66 + row * TREE_ROW_HEIGHT + 1, 13, 15)) {
                            removeNodeAt(item.path());
                            return true;
                        }
                        if (item.isGroup()) {
                            if (inside(event.x(), event.y(), rowX + 1, 66 + row * TREE_ROW_HEIGHT + 1, 18, 15)) {
                                toggleGroupExclude(item.path());
                            } else if (doubleClick || item.path().equals(targetGroupPath)) {
                                toggleGroupMatchAll(item.path());
                            } else {
                                targetGroupPath = item.path();
                            }
                        } else {
                            toggleConditionExclude(item.path());
                        }
                    }
                    return true;
                }
                // Suggestions [+] / [-] buttons
                if (!sampleStack.isEmpty()
                        && inside(event.x(), event.y(), 260, 70, 130, SUGGESTION_ROWS * SUGGESTION_ROW_HEIGHT)) {
                    int row = (int) (event.y() - topPos - 70) / SUGGESTION_ROW_HEIGHT;
                    int index = suggestionOffset + row;
                    if (index < suggestions.size()) {
                        Suggestion s = suggestions.get(index);
                        int rowY = 70 + row * SUGGESTION_ROW_HEIGHT;
                        if (inside(event.x(), event.y(), 359, rowY + 1, 14, 15)) {
                            addRuleToTarget(new TerminalFilter.Rule(s.type(), s.value(), false));
                            return true;
                        }
                        if (inside(event.x(), event.y(), 375, rowY + 1, 14, 15)) {
                            addRuleToTarget(new TerminalFilter.Rule(s.type(), s.value(), true));
                            return true;
                        }
                    }
                    return true;
                }
            } else if (page == Page.PRESETS
                    && inside(event.x(), event.y(), 126, 42, 264, PRESET_ROWS * PRESET_ROW_HEIGHT)) {
                int index = presetOffset + (int) (event.y() - topPos - 42) / PRESET_ROW_HEIGHT;
                List<FilterPresets.Preset> presets = FilterPresets.all();
                if (index < presets.size()) {
                    applyPreset(presets.get(index));
                }
                return true;
            } else if (page == Page.PICKER
                    && inside(event.x(), event.y(), 126, 74, 264, PICKER_ROWS * PICKER_ROW_HEIGHT)) {
                int index = pickerOffset + (int) (event.y() - topPos - 74) / PICKER_ROW_HEIGHT;
                List<Choice> list = matchingChoices();
                if (index < list.size()) {
                    Choice c = list.get(index);
                    if (pickingIcon) {
                        icon = c.value();
                        changed();
                    } else {
                        addRuleToTarget(new TerminalFilter.Rule(c.type(), c.value(), pickerExclude));
                    }
                    show(Page.MAIN);
                }
                return true;
            }
        } else if (event.button() == 1 && page == Page.MAIN && inside(event.x(), event.y(), 258, 48, 18, 18)) {
            setSample(ItemStack.EMPTY);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int delta = scrollY < 0 ? 1 : -1;
        if (inside(mouseX, mouseY, 6, 33, 110, FILTER_ROWS * CATEGORY_ROW_HEIGHT)) {
            filterOffset = Math.clamp(filterOffset + delta, 0, Math.max(0, displayedFilters().size() - FILTER_ROWS));
        } else if (page == Page.MAIN && inside(mouseX, mouseY, 124, 64, 130, 93)) {
            treeOffset = Math.clamp(treeOffset + delta, 0, Math.max(0, flattenTree().size() - TREE_ROWS));
        } else if (page == Page.MAIN && inside(mouseX, mouseY, 258, 68, 134, 89)) {
            suggestionOffset =
                    Math.clamp(suggestionOffset + delta, 0, Math.max(0, suggestions.size() - SUGGESTION_ROWS));
        } else if (page == Page.PRESETS && inside(mouseX, mouseY, 126, 42, 264, PRESET_ROWS * PRESET_ROW_HEIGHT)) {
            presetOffset = Math.clamp(presetOffset + delta, 0, Math.max(0, FilterPresets.all().size() - PRESET_ROWS));
        } else if (page == Page.PICKER && inside(mouseX, mouseY, 126, 74, 264, PICKER_ROWS * PICKER_ROW_HEIGHT)) {
            pickerOffset = Math.clamp(pickerOffset + delta, 0, Math.max(0, matchingChoices().size() - PICKER_ROWS));
        } else {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        EditBox focused =
                nameBox != null && nameBox.isFocused()
                        ? nameBox
                        : (searchBox != null && searchBox.isFocused() ? searchBox : null);
        if (focused != null) {
            if (event.key() == KEY_ESCAPE) {
                focused.setFocused(false);
            } else {
                focused.keyPressed(event);
            }
            return true;
        }
        if (event.key() == KEY_ESCAPE && page != Page.MAIN) {
            show(Page.MAIN);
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
            super.onClose();
        }
    }

    private String statusMessage() {
        if (!localMessage.isEmpty()) {
            return localMessage;
        }
        if (awaitingReply) {
            return "Сохранение…";
        }
        if (draft != null && isDirty()) {
            return "Есть несохранённые правки (*)";
        }
        return menu.terminalFilterState().revision() < 0 ? "Загрузка…" : "Готово";
    }

    private String ruleDisplayName(TerminalFilter.Rule rule) {
        return switch (rule.type()) {
            case ATTRIBUTE -> {
                ItemAttribute attr = ItemAttribute.byId(rule.value());
                yield attr != null ? attr.label() : rule.value();
            }
            case TAG ->
                    FilterWildcard.hasWildcard(rule.value())
                            ? "Шаблон тега: #" + rule.value()
                            : FilterTagLabels.tagLabel(rule.value());
            case MOD ->
                    FilterWildcard.hasWildcard(rule.value())
                            ? "Шаблон мода: @" + rule.value()
                            : "Мод: " + FilterTagLabels.modDisplayName(rule.value());
            case ITEM -> {
                if (FilterWildcard.hasWildcard(rule.value())) {
                    yield "Шаблон ID: " + rule.value();
                }
                Identifier id = Identifier.tryParse(rule.value());
                yield id == null || !BuiltInRegistries.ITEM.containsKey(id)
                        ? rule.value()
                        : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
            }
        };
    }

    private String describeGroup(TerminalFilter.FilterGroup group) {
        if (group.children().isEmpty()) {
            return group.exclude() ? "Ничего (НЕ всё)" : "Все предметы";
        }
        List<String> parts = new ArrayList<>();
        for (TerminalFilter.FilterNode node : group.children()) {
            switch (node) {
                case TerminalFilter.FilterNode.Condition c ->
                        parts.add((c.rule().exclude() ? "НЕ " : "") + ruleDisplayName(c.rule()));
                case TerminalFilter.FilterNode.Group g -> parts.add(describeGroup(g.group()));
            }
        }
        String joined = String.join(group.matchAll() ? " И " : " ИЛИ ", parts);
        return group.exclude() ? "НЕ (" + joined + ")" : "(" + joined + ")";
    }

    private static String pickerTypeName(TerminalFilter.RuleType type) {
        return switch (type) {
            case ATTRIBUTE -> "Свойство";
            case TAG -> "Тег";
            case MOD -> "Мод";
            case ITEM -> "Предмет";
        };
    }

    private void buildMainWidgets() {
        newButton = button(6, 142, 54, 17, "+ Новая", this::newFilter);
        presetButton = button(62, 142, 54, 17, "Шаблон", () -> show(Page.PRESETS));
        moveUpButton = button(6, 161, 25, 16, "▲", () -> moveDraft(-1));
        moveDownButton = button(33, 161, 25, 16, "▼", () -> moveDraft(1));
        deleteButton = button(60, 161, 56, 16, "Удалить", () -> show(Page.DELETE));

        if (draft != null) {
            nameBox = new EditBox(font, leftPos + 124, topPos + 24, 152, 18, Component.literal("Название"));
            nameBox.setMaxLength(TerminalFilter.MAX_NAME);
            nameBox.setValue(name);
            nameBox.setResponder(
                    value -> {
                        name = value;
                        changed();
                    });
            addRenderableWidget(nameBox);
            tip(
                    button(302, 24, 90, 18, "Иконка…", () -> openPicker(true, TerminalFilter.RuleType.ITEM)),
                    "Выбрать любую иконку из списка");
            button(124, 160, 130, 16, "+ Группа (...)", this::addNestedGroup);
            tip(
                    button(258, 160, 134, 16, "+ Вручную…", () -> openPicker(false, TerminalFilter.RuleType.ATTRIBUTE)),
                    "Выбрать свойство, тег, мод или предмет из общего списка");
            saveButton = button(178, 238, 104, 18, "Сохранить", this::saveCurrent);
        } else {
            saveButton = button(178, 238, 104, 18, "Сохранить", this::saveCurrent);
        }
        button(288, 238, 104, 18, "Закрыть", this::onClose);
    }

    private void buildPresetsWidgets() {
        newButton = button(6, 142, 54, 17, "+ Новая", this::newFilter);
        presetButton = button(62, 142, 54, 17, "Шаблон", () -> show(Page.PRESETS));
        moveUpButton = button(6, 161, 25, 16, "▲", () -> moveDraft(-1));
        moveDownButton = button(33, 161, 25, 16, "▼", () -> moveDraft(1));
        deleteButton = button(60, 161, 56, 16, "Удалить", () -> show(Page.DELETE));
        button(288, 238, 104, 18, "Назад", () -> show(Page.MAIN));
    }

    private void buildPickerWidgets() {
        if (!pickingIcon) {
            TerminalFilter.RuleType[] types = {
                TerminalFilter.RuleType.ATTRIBUTE,
                TerminalFilter.RuleType.TAG,
                TerminalFilter.RuleType.MOD,
                TerminalFilter.RuleType.ITEM
            };
            for (int i = 0; i < types.length; i++) {
                var type = types[i];
                button(
                        126 + i * 66,
                        34,
                        64,
                        16,
                        pickerTypeName(type),
                        () -> {
                            pickerType = type;
                            pickerOffset = 0;
                            rebuildPickerChoices();
                            rebuild();
                        });
            }
            button(
                    290,
                    53,
                    100,
                    16,
                    pickerExclude ? "НЕ (Скрывать)" : "Показывать",
                    () -> {
                        pickerExclude = !pickerExclude;
                        rebuild();
                    });
        }
        searchBox =
                new EditBox(
                        font,
                        leftPos + 126,
                        topPos + (pickingIcon ? 38 : 53),
                        pickingIcon ? 264 : 158,
                        16,
                        Component.literal("Поиск"));
        searchBox.setMaxLength(64);
        searchBox.setValue(searchQuery);
        searchBox.setHint(Component.literal("Поиск…"));
        searchBox.setResponder(
                value -> {
                    searchQuery = value;
                    pickerOffset = 0;
                });
        addRenderableWidget(searchBox);
        button(288, 238, 104, 18, "Отмена", () -> show(Page.MAIN));
    }

    private void buildDeleteWidgets() {
        button(178, 238, 104, 18, "Удалить", this::deleteCurrent);
        button(288, 238, 104, 18, "Отмена", () -> show(Page.MAIN));
    }

    private void buildCloseWidgets() {
        button(178, 238, 104, 18, "Вернуться", () -> show(Page.MAIN));
        button(288, 238, 104, 18, "Выйти без сохранения", super::onClose);
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + w && mouseY >= topPos + y && mouseY < topPos + y + h;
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
}
