package io.github.c_like_900.simpleresourcenetwork.filter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Predicate;

/**
 * An immutable display-only category. Supports either legacy flat rules or nested boolean expressions with AND/OR and
 * negation on both individual conditions and sub-groups.
 */
public record TerminalFilter(
        String id, String name, String icon, int order, List<Rule> rules, Optional<FilterGroup> expression) {
    public static final int MAX_FILTERS = 32;
    public static final int MAX_RULES = 64;
    public static final int MAX_GROUP_DEPTH = 4;
    public static final int MAX_NAME = 48;
    public static final int MAX_IDENTIFIER = 128;

    private static final Codec<String> NAME_CODEC =
            Codec.STRING.validate(
                    s ->
                            !s.isBlank() && s.length() <= MAX_NAME && s.codePoints().noneMatch(Character::isISOControl)
                                    ? DataResult.success(s)
                                    : DataResult.error(() -> "Invalid terminal filter name"));
    private static final Codec<String> ID_CODEC =
            Codec.STRING.validate(
                    s -> {
                        try {
                            UUID.fromString(s);
                            return DataResult.success(s);
                        } catch (IllegalArgumentException e) {
                            return DataResult.error(() -> "Invalid terminal filter UUID");
                        }
                    });
    private static final Codec<String> IDENTIFIER_CODEC =
            Codec.STRING.validate(
                    s ->
                            s.length() <= MAX_IDENTIFIER && Identifier.tryParse(s) != null
                                    ? DataResult.success(s)
                                    : DataResult.error(() -> "Invalid filter identifier"));

    public enum RuleType {
        ITEM,
        TAG,
        MOD,
        ATTRIBUTE;

        public static final Codec<RuleType> CODEC =
                Codec.STRING.comapFlatMap(
                        s -> {
                            try {
                                return DataResult.success(valueOf(s.toUpperCase(Locale.ROOT)));
                            } catch (IllegalArgumentException e) {
                                return DataResult.error(() -> "Unknown filter rule type");
                            }
                        },
                        type -> type.name().toLowerCase(Locale.ROOT));
    }

    public record Rule(RuleType type, String value, boolean exclude) {
        public static final Codec<Rule> CODEC =
                RecordCodecBuilder.create(
                        instance ->
                                instance.group(
                                                RuleType.CODEC.fieldOf("type").forGetter(Rule::type),
                                                Codec.STRING
                                                        .validate(
                                                                s ->
                                                                        !s.isBlank() && s.length() <= MAX_IDENTIFIER
                                                                                ? DataResult.success(s)
                                                                                : DataResult.error(
                                                                                        () ->
                                                                                                "Invalid filter rule"
                                                                                                        + " value"))
                                                        .fieldOf("value")
                                                        .forGetter(Rule::value),
                                                Codec.BOOL.optionalFieldOf("exclude", false).forGetter(Rule::exclude))
                                        .apply(instance, Rule::new));

        public boolean matches(ItemStack stack) {
            return matches(stack, null);
        }

        public boolean matches(ItemStack stack, @Nullable Level level) {
            if (stack.isEmpty()) {
                return false;
            }
            if (type == RuleType.ATTRIBUTE) {
                ItemAttribute attribute = ItemAttribute.byId(value);
                return attribute != null && attribute.matches(stack, level);
            }
            if (type == RuleType.TAG && FilterWildcard.hasWildcard(value)) {
                return stack.typeHolder()
                        .tags()
                        .anyMatch(tag -> FilterWildcard.matchesIdentifierOrPath(value, tag.location().toString()));
            }
            return matchesIdentifier(
                    BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    tag -> {
                        Identifier id = Identifier.tryParse(tag);
                        return id != null && stack.is(TagKey.create(Registries.ITEM, id));
                    });
        }

        public boolean matchesIdentifier(String itemId, Predicate<String> tagMembership) {
            return switch (type) {
                case ITEM ->
                        FilterWildcard.hasWildcard(value)
                                ? FilterWildcard.matchesIdentifierOrPath(value, itemId)
                                : value.equals(itemId);
                case MOD ->
                        FilterWildcard.hasWildcard(value)
                                ? FilterWildcard.matchesGlob(value, FilterWildcard.namespaceOf(itemId))
                                : itemId.startsWith(value + ":");
                case TAG -> tagMembership.test(value);
                case ATTRIBUTE -> false;
            };
        }

        public boolean matchesSnapshot(String itemId, Collection<String> itemTags) {
            if (type == RuleType.TAG && FilterWildcard.hasWildcard(value)) {
                return itemTags.stream().anyMatch(tag -> FilterWildcard.matchesIdentifierOrPath(value, tag));
            }
            return matchesIdentifier(itemId, itemTags::contains);
        }
    }

    public sealed interface FilterNode permits FilterNode.Condition, FilterNode.Group {
        record Condition(Rule rule) implements FilterNode {
            public Condition {
                Objects.requireNonNull(rule);
            }
        }

        record Group(FilterGroup group) implements FilterNode {
            public Group {
                Objects.requireNonNull(group);
            }
        }

        default int nodeCount() {
            return switch (this) {
                case Condition ignored -> 1;
                case Group g -> g.group().totalNodes();
            };
        }

        default int maxDepth() {
            return switch (this) {
                case Condition ignored -> 0;
                case Group g -> g.group().depth();
            };
        }

        default boolean evaluate(Predicate<Rule> leafEvaluator) {
            return switch (this) {
                case Condition c -> {
                    boolean matched = leafEvaluator.test(c.rule());
                    yield c.rule().exclude() ? !matched : matched;
                }
                case Group g -> g.group().matches(leafEvaluator, false);
            };
        }
    }

    public record FilterGroup(boolean matchAll, boolean exclude, List<FilterNode> children) {
        public static final Codec<FilterGroup> CODEC =
                Codec.recursive(
                        "FilterGroup",
                        self -> {
                            Codec<FilterNode> nodeCodec =
                                    RecordCodecBuilder.<FilterNode>create(
                                                    instance ->
                                                            instance.group(
                                                                            Rule.CODEC
                                                                                    .optionalFieldOf("rule")
                                                                                    .forGetter(
                                                                                            n ->
                                                                                                    n
                                                                                                                    instanceof
                                                                                                                    FilterNode
                                                                                                                                    .Condition
                                                                                                                            c
                                                                                                            ? Optional
                                                                                                                    .of(
                                                                                                                            c
                                                                                                                                    .rule())
                                                                                                            : Optional
                                                                                                                    .empty()),
                                                                            self.optionalFieldOf("group")
                                                                                    .forGetter(
                                                                                            n ->
                                                                                                    n
                                                                                                                    instanceof
                                                                                                                    FilterNode
                                                                                                                                    .Group
                                                                                                                            g
                                                                                                            ? Optional
                                                                                                                    .of(
                                                                                                                            g
                                                                                                                                    .group())
                                                                                                            : Optional
                                                                                                                    .empty()))
                                                                    .apply(
                                                                            instance,
                                                                            (ruleOpt, groupOpt) ->
                                                                                    ruleOpt.<FilterNode>map(
                                                                                                    FilterNode.Condition
                                                                                                            ::new)
                                                                                            .orElseGet(
                                                                                                    () ->
                                                                                                            new FilterNode
                                                                                                                    .Group(
                                                                                                                    groupOpt
                                                                                                                            .orElseThrow()))))
                                            .validate(
                                                    node -> {
                                                        if (node instanceof FilterNode.Group g
                                                                && g.group().depth() > MAX_GROUP_DEPTH) {
                                                            return DataResult.error(
                                                                    () -> "Filter group nesting too deep");
                                                        }
                                                        return DataResult.success(node);
                                                    });
                            return RecordCodecBuilder.<FilterGroup>create(
                                            instance ->
                                                    instance.group(
                                                                    Codec.BOOL
                                                                            .optionalFieldOf("match_all", false)
                                                                            .forGetter(FilterGroup::matchAll),
                                                                    Codec.BOOL
                                                                            .optionalFieldOf("exclude", false)
                                                                            .forGetter(FilterGroup::exclude),
                                                                    nodeCodec
                                                                            .listOf(0, MAX_RULES)
                                                                            .optionalFieldOf("children", List.of())
                                                                            .forGetter(FilterGroup::children))
                                                            .apply(instance, FilterGroup::new))
                                    .validate(
                                            group -> {
                                                if (group.depth() > MAX_GROUP_DEPTH) {
                                                    return DataResult.error(() -> "Filter group nesting too deep");
                                                }
                                                if (group.totalNodes() > MAX_RULES) {
                                                    return DataResult.error(() -> "Too many filter rules");
                                                }
                                                return DataResult.success(group);
                                            });
                        });

        public FilterGroup {
            children = List.copyOf(children);
        }

        public int totalNodes() {
            int count = 1;
            for (FilterNode child : children) {
                count += child.nodeCount();
            }
            return count;
        }

        public int depth() {
            int max = 1;
            for (FilterNode child : children) {
                max = Math.max(max, 1 + child.maxDepth());
            }
            return max;
        }

        public boolean matches(Predicate<Rule> leafEvaluator, boolean isRoot) {
            if (children.isEmpty()) {
                return isRoot && !exclude;
            }
            boolean result;
            if (matchAll) {
                result = true;
                for (FilterNode child : children) {
                    if (!child.evaluate(leafEvaluator)) {
                        result = false;
                        break;
                    }
                }
            } else {
                result = false;
                for (FilterNode child : children) {
                    if (child.evaluate(leafEvaluator)) {
                        result = true;
                        break;
                    }
                }
            }
            return exclude ? !result : result;
        }
    }

    public static final Codec<TerminalFilter> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            ID_CODEC.fieldOf("id").forGetter(TerminalFilter::id),
                                            NAME_CODEC.fieldOf("name").forGetter(TerminalFilter::name),
                                            IDENTIFIER_CODEC.fieldOf("icon").forGetter(TerminalFilter::icon),
                                            Codec.intRange(0, MAX_FILTERS - 1)
                                                    .optionalFieldOf("order", 0)
                                                    .forGetter(TerminalFilter::order),
                                            Rule.CODEC
                                                    .listOf(0, MAX_RULES)
                                                    .optionalFieldOf("rules", List.of())
                                                    .forGetter(TerminalFilter::rules),
                                            FilterGroup.CODEC
                                                    .optionalFieldOf("expression")
                                                    .forGetter(TerminalFilter::expression))
                                    .apply(instance, TerminalFilter::new));
    public static final Codec<List<TerminalFilter>> LIST_CODEC =
            CODEC.listOf(0, MAX_FILTERS)
                    .validate(
                            filters ->
                                    filters.stream().map(TerminalFilter::id).distinct().count() == filters.size()
                                            ? DataResult.success(List.copyOf(filters))
                                            : DataResult.error(() -> "Duplicate terminal filter UUID"));

    public TerminalFilter(String id, String name, String icon, int order, List<Rule> rules) {
        this(id, name, icon, order, rules, Optional.empty());
    }

    public TerminalFilter {
        Objects.requireNonNull(id);
        Objects.requireNonNull(name);
        Objects.requireNonNull(icon);
        rules = List.copyOf(rules);
        expression = expression == null ? Optional.empty() : expression;
    }

    public static TerminalFilter create(int order) {
        return new TerminalFilter(UUID.randomUUID().toString(), "Новый фильтр", "minecraft:chest", order, List.of());
    }

    public static TerminalFilter withExpression(String id, String name, String icon, int order, FilterGroup group) {
        return new TerminalFilter(id, name, icon, order, List.of(), Optional.of(group));
    }

    public FilterGroup effectiveExpression() {
        if (expression.isPresent()) {
            return expression.get();
        }
        if (rules.isEmpty()) {
            return new FilterGroup(false, false, List.of());
        }
        List<FilterNode> inclusions = new ArrayList<>();
        List<FilterNode> exclusions = new ArrayList<>();
        for (Rule rule : rules) {
            if (rule.exclude()) {
                exclusions.add(new FilterNode.Condition(new Rule(rule.type(), rule.value(), false)));
            } else {
                inclusions.add(new FilterNode.Condition(rule));
            }
        }
        if (exclusions.isEmpty()) {
            return new FilterGroup(false, false, inclusions);
        }
        if (inclusions.isEmpty()) {
            return new FilterGroup(false, true, exclusions);
        }
        FilterNode incNode =
                inclusions.size() == 1
                        ? inclusions.getFirst()
                        : new FilterNode.Group(new FilterGroup(false, false, inclusions));
        FilterNode excNode = new FilterNode.Group(new FilterGroup(false, true, exclusions));
        return new FilterGroup(true, false, List.of(incNode, excNode));
    }

    public boolean matches(ItemStack stack) {
        return matches(stack, null);
    }

    public boolean matches(ItemStack stack, @Nullable Level level) {
        if (stack.isEmpty()) {
            return false;
        }
        if (expression.isPresent()) {
            return expression.get().matches(rule -> rule.matches(stack, level), true);
        }
        boolean hasInclusion = false;
        boolean included = false;
        for (Rule rule : rules) {
            if (rule.exclude()) {
                if (rule.matches(stack, level)) {
                    return false;
                }
            } else {
                hasInclusion = true;
                included |= rule.matches(stack, level);
            }
        }
        return !hasInclusion || included;
    }

    /** Pure counterpart used by matching tests and callers with registry/tag snapshots. */
    public boolean matchesIdentifier(String itemId, Predicate<String> tagMembership) {
        if (expression.isPresent()) {
            return expression.get().matches(rule -> rule.matchesIdentifier(itemId, tagMembership), true);
        }
        boolean hasInclusion = false;
        boolean included = false;
        for (Rule rule : rules) {
            if (rule.exclude()) {
                if (rule.matchesIdentifier(itemId, tagMembership)) {
                    return false;
                }
            } else {
                hasInclusion = true;
                included |= rule.matchesIdentifier(itemId, tagMembership);
            }
        }
        return !hasInclusion || included;
    }

    /** Pure snapshot variant supporting wildcard tag patterns across a concrete tag collection. */
    public boolean matchesSnapshot(String itemId, Collection<String> itemTags) {
        if (expression.isPresent()) {
            return expression.get().matches(rule -> rule.matchesSnapshot(itemId, itemTags), true);
        }
        boolean hasInclusion = false;
        boolean included = false;
        for (Rule rule : rules) {
            if (rule.exclude()) {
                if (rule.matchesSnapshot(itemId, itemTags)) {
                    return false;
                }
            } else {
                hasInclusion = true;
                included |= rule.matchesSnapshot(itemId, itemTags);
            }
        }
        return !hasInclusion || included;
    }

    public int totalConditionCount() {
        return expression.map(FilterGroup::totalNodes).orElse(rules.size());
    }

    public ItemStack iconStack() {
        Identifier iconId = Identifier.tryParse(icon);
        return iconId != null
                ? BuiltInRegistries.ITEM
                        .getOptional(iconId)
                        .filter(item -> item != Items.AIR)
                        .map(ItemStack::new)
                        .orElseGet(() -> new ItemStack(Items.BARRIER))
                : new ItemStack(Items.BARRIER);
    }

    /** Runtime validation only for edits; saved missing-mod categories remain readable. */
    public Optional<String> validateForServer() {
        if (name.isBlank() || name.length() > MAX_NAME || name.codePoints().anyMatch(Character::isISOControl)) {
            return Optional.of("Название должно содержать от 1 до " + MAX_NAME + " символов.");
        }
        try {
            UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return Optional.of("Некорректный идентификатор фильтра.");
        }
        if (order < 0 || order >= MAX_FILTERS || rules.size() > MAX_RULES) {
            return Optional.of("Превышен лимит фильтров или условий.");
        }
        Identifier iconId = Identifier.tryParse(icon);
        if (icon.length() > MAX_IDENTIFIER
                || iconId == null
                || !BuiltInRegistries.ITEM.containsKey(iconId)
                || iconId.equals(Identifier.withDefaultNamespace("air"))) {
            return Optional.of("Выберите существующий предмет для иконки.");
        }
        for (Rule rule : rules) {
            Optional<String> error = validateRule(rule);
            if (error.isPresent()) {
                return error;
            }
        }
        if (expression.isPresent()) {
            FilterGroup group = expression.get();
            if (group.depth() > MAX_GROUP_DEPTH) {
                return Optional.of("Превышена допустимая вложенность групп (" + MAX_GROUP_DEPTH + ").");
            }
            if (group.totalNodes() > MAX_RULES) {
                return Optional.of("Превышен лимит условий и групп: " + MAX_RULES + ".");
            }
            Optional<String> error = validateGroup(group);
            if (error.isPresent()) {
                return error;
            }
        }
        return Optional.empty();
    }

    private static Optional<String> validateGroup(FilterGroup group) {
        for (FilterNode child : group.children()) {
            Optional<String> error =
                    switch (child) {
                        case FilterNode.Condition c -> validateRule(c.rule());
                        case FilterNode.Group g -> validateGroup(g.group());
                    };
            if (error.isPresent()) {
                return error;
            }
        }
        return Optional.empty();
    }

    private static Optional<String> validateRule(Rule rule) {
        if (rule.value().isBlank() || rule.value().length() > MAX_IDENTIFIER) {
            return Optional.of("Пустое или слишком длинное условие.");
        }
        if (rule.type() == RuleType.ATTRIBUTE) {
            if (ItemAttribute.byId(rule.value()) == null) {
                return Optional.of("Неизвестное свойство предмета.");
            }
            return Optional.empty();
        }
        if (rule.type() == RuleType.MOD) {
            if (FilterWildcard.hasWildcard(rule.value())) {
                return FilterWildcard.isValidRulePattern(rule.value(), false)
                        ? Optional.empty()
                        : Optional.of("Некорректный шаблон мода (допустимы a-z, 0-9, _, -, ., *).");
            }
            if (!rule.value().matches("[a-z0-9_.-]{1,64}")) {
                return Optional.of("Некорректный идентификатор мода.");
            }
            if (BuiltInRegistries.ITEM.keySet().stream().noneMatch(k -> k.getNamespace().equals(rule.value()))) {
                return Optional.of("У выбранного мода нет зарегистрированных предметов.");
            }
            return Optional.empty();
        }
        if (FilterWildcard.hasWildcard(rule.value())) {
            return FilterWildcard.isValidRulePattern(rule.value(), true)
                    ? Optional.empty()
                    : Optional.of("Некорректный шаблон с * (допустимы a-z, 0-9, :, /, _, -, ., *).");
        }
        Identifier ruleId = Identifier.tryParse(rule.value());
        if (ruleId == null) {
            return Optional.of("Некорректный идентификатор предмета или тега.");
        }
        if (rule.type() == RuleType.ITEM && !BuiltInRegistries.ITEM.containsKey(ruleId)) {
            return Optional.of("Предмет из условия не найден.");
        }
        if (rule.type() == RuleType.TAG
                && !BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, ruleId)).iterator().hasNext()) {
            return Optional.of("Выбранный тег предметов отсутствует или пуст.");
        }
        return Optional.empty();
    }

    public static Optional<String> validateAll(List<TerminalFilter> filters) {
        if (filters.size() > MAX_FILTERS) {
            return Optional.of("Можно создать не более " + MAX_FILTERS + " фильтров.");
        }
        Set<String> ids = new HashSet<>();
        for (TerminalFilter filter : filters) {
            if (!ids.add(filter.id())) {
                return Optional.of("Идентификаторы фильтров должны быть уникальными.");
            }
            Optional<String> error = filter.validateForServer();
            if (error.isPresent()) {
                return error;
            }
        }
        return Optional.empty();
    }

    public static List<TerminalFilter> ordered(List<TerminalFilter> filters) {
        return filters.stream()
                .sorted(Comparator.comparingInt(TerminalFilter::order).thenComparing(TerminalFilter::id))
                .toList();
    }
}
