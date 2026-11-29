package io.github.c_like_900.simpleresourcenetwork.filter;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Semantic item properties inspired by Create's Attribute Filter. */
public enum ItemAttribute {
    BLOCK("block", "Блок", "Размещаемый блок", (stack, level) -> stack.getItem() instanceof BlockItem),
    NON_BLOCK("non_block", "Не блок", "Предмет без блока", (stack, level) -> !(stack.getItem() instanceof BlockItem)),
    TOOL(
            "tool",
            "Инструмент",
            "Кирка, топор, лопата, мотыга или инструмент",
            (stack, level) ->
                    stack.has(DataComponents.TOOL)
                            || stack.is(ItemTags.PICKAXES)
                            || stack.is(ItemTags.AXES)
                            || stack.is(ItemTags.SHOVELS)
                            || stack.is(ItemTags.HOES)),
    WEAPON(
            "weapon",
            "Оружие",
            "Меч, лук, арбалет, трезубец или булава",
            (stack, level) ->
                    stack.has(DataComponents.WEAPON)
                            || stack.is(ItemTags.SWORDS)
                            || stack.is(ItemTags.WEAPON_ENCHANTABLE)),
    SWORD("sword", "Меч", "Любой меч (тег minecraft:swords)", (stack, level) -> stack.is(ItemTags.SWORDS)),
    ARMOR(
            "armor",
            "Броня и экипировка",
            "Шлем, нагрудник, поножи, ботинки или экипировка",
            (stack, level) -> stack.has(DataComponents.EQUIPPABLE) || stack.is(ItemTags.ARMOR_ENCHANTABLE)),
    FOOD("food", "Еда", "Съедобный предмет", (stack, level) -> stack.has(DataComponents.FOOD)),
    FUEL("fuel", "Топливо", "Горит в печи", ItemAttribute::isFuelItem),
    POTION("potion", "Зелье", "Содержит эффекты зелья", (stack, level) -> stack.has(DataComponents.POTION_CONTENTS)),
    ENCHANTED(
            "enchanted",
            "Зачарованный",
            "Имеет чары или хранит чары (книга)",
            (stack, level) -> {
                if (stack.isEnchanted()) {
                    return true;
                }
                var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
                return stored != null && !stored.isEmpty();
            }),
    ENCHANTABLE(
            "enchantable", "Можно зачаровать", "Поддерживает наложение чар", (stack, level) -> stack.isEnchantable()),
    DAMAGEABLE("damageable", "С прочностью", "Имеет шкалу прочности", (stack, level) -> stack.isDamageableItem()),
    DAMAGED("damaged", "Повреждённый", "Прочность ниже максимума", (stack, level) -> stack.isDamaged()),
    REPAIRABLE(
            "repairable",
            "Чинимый",
            "Можно починить на наковальне",
            (stack, level) -> stack.has(DataComponents.REPAIRABLE)),
    STACKABLE("stackable", "Стакается (>1)", "Макс. стопка больше 1", (stack, level) -> stack.getMaxStackSize() > 1),
    UNSTACKABLE(
            "unstackable", "Нестакаемый (1)", "Макс. стопка равна 1", (stack, level) -> stack.getMaxStackSize() == 1),
    RENAMED(
            "renamed",
            "Переименованный",
            "Имеет пользовательское название",
            (stack, level) -> stack.has(DataComponents.CUSTOM_NAME)),
    RARE(
            "rare",
            "Редкий+",
            "Редкость Необычный, Редкий или Эпический",
            (stack, level) -> stack.getRarity() != Rarity.COMMON);

    private static final Map<String, ItemAttribute> BY_ID =
            List.of(values()).stream().collect(Collectors.toUnmodifiableMap(ItemAttribute::id, Function.identity()));

    private final String id;
    private final String label;
    private final String description;
    private final BiPredicate<ItemStack, @Nullable Level> matcher;

    ItemAttribute(String id, String label, String description, BiPredicate<ItemStack, @Nullable Level> matcher) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.matcher = matcher;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public boolean matches(ItemStack stack, @Nullable Level level) {
        return stack != null && !stack.isEmpty() && matcher.test(stack, level);
    }

    public static @Nullable ItemAttribute byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static List<ItemAttribute> matchingAttributes(ItemStack stack, @Nullable Level level) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        List<ItemAttribute> matched = new ArrayList<>();
        for (ItemAttribute attribute : values()) {
            if (attribute.matches(stack, level)) {
                matched.add(attribute);
            }
        }
        return List.copyOf(matched);
    }

    private static boolean isFuelItem(ItemStack stack, @Nullable Level level) {
        if (level != null) {
            return level.fuelValues().isFuel(stack);
        }
        return stack.is(ItemTags.COALS)
                || stack.is(ItemTags.LOGS_THAT_BURN)
                || stack.is(ItemTags.PLANKS)
                || stack.is(ItemTags.BAMBOO_BLOCKS)
                || stack.is(Items.BLAZE_ROD)
                || stack.is(Items.LAVA_BUCKET)
                || stack.is(Items.DRIED_KELP_BLOCK)
                || stack.is(Items.STICK);
    }
}
