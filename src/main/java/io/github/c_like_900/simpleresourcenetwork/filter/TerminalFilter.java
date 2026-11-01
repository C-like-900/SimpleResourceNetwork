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

import java.util.*;
import java.util.function.Predicate;

/** An immutable display-only category. Exclusions veto inclusions; no inclusion means all items. */
public record TerminalFilter(String id, String name, String icon, int order, List<Rule> rules) {
    public static final int MAX_FILTERS = 32;
    public static final int MAX_RULES = 64;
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
        MOD;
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
            if (stack.isEmpty()) {
                return false;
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
                case ITEM -> value.equals(itemId);
                case MOD -> itemId.startsWith(value + ":");
                case TAG -> tagMembership.test(value);
            };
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
                                                    .forGetter(TerminalFilter::rules))
                                    .apply(instance, TerminalFilter::new));
    public static final Codec<List<TerminalFilter>> LIST_CODEC =
            CODEC.listOf(0, MAX_FILTERS)
                    .validate(
                            filters ->
                                    filters.stream().map(TerminalFilter::id).distinct().count() == filters.size()
                                            ? DataResult.success(List.copyOf(filters))
                                            : DataResult.error(() -> "Duplicate terminal filter UUID"));

    public TerminalFilter {
        Objects.requireNonNull(id);
        Objects.requireNonNull(name);
        Objects.requireNonNull(icon);
        rules = List.copyOf(rules);
    }

    public static TerminalFilter create(int order) {
        return new TerminalFilter(UUID.randomUUID().toString(), "Новый фильтр", "minecraft:chest", order, List.of());
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return matchesIdentifier(
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                tag -> {
                    Identifier id = Identifier.tryParse(tag);
                    return id != null && stack.is(TagKey.create(Registries.ITEM, id));
                });
    }

    /** Pure counterpart used by matching tests and callers with registry/tag snapshots. */
    public boolean matchesIdentifier(String itemId, Predicate<String> tagMembership) {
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
            if (rule.value().isBlank() || rule.value().length() > MAX_IDENTIFIER) {
                return Optional.of("Пустое или слишком длинное условие.");
            }
            if (rule.type() == RuleType.MOD) {
                if (!rule.value().matches("[a-z0-9_.-]{1,64}")) {
                    return Optional.of("Некорректный идентификатор мода.");
                }
                if (BuiltInRegistries.ITEM.keySet().stream().noneMatch(k -> k.getNamespace().equals(rule.value()))) {
                    return Optional.of("У выбранного мода нет зарегистрированных предметов.");
                }
            } else {
                Identifier ruleId = Identifier.tryParse(rule.value());
                if (ruleId == null) {
                    return Optional.of("Некорректный идентификатор предмета или тега.");
                }
                if (rule.type() == RuleType.ITEM && !BuiltInRegistries.ITEM.containsKey(ruleId)) {
                    return Optional.of("Предмет из условия не найден.");
                }
                if (rule.type() == RuleType.TAG
                        && BuiltInRegistries.ITEM
                                        .getTagOrEmpty(TagKey.create(Registries.ITEM, ruleId))
                                        .iterator()
                                        .hasNext()
                                == false) {
                    return Optional.of("Выбранный тег предметов отсутствует или пуст.");
                }
            }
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
