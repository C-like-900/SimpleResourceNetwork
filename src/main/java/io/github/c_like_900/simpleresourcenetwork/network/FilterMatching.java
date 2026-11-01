package io.github.c_like_900.simpleresourcenetwork.network;

import net.minecraft.world.item.ItemStack;

/** Filter and Redstone control modes for Import, Export, and Storage buses. */
public class FilterMatching {

    public enum FilterMode {
        EXACT(0, "gui.simple_resource_network.filter.exact", "Точно"),
        FUZZY(1, "gui.simple_resource_network.filter.fuzzy", "Нечетко"),
        TAG(2, "gui.simple_resource_network.filter.tag", "Теги");

        private final int id;
        private final String translationKey;
        private final String shortName;

        FilterMode(int id, String translationKey, String shortName) {
            this.id = id;
            this.translationKey = translationKey;
            this.shortName = shortName;
        }

        public int getId() {
            return id;
        }

        public String getTranslationKey() {
            return translationKey;
        }

        public String getShortName() {
            return shortName;
        }

        public static FilterMode byId(int id) {
            return switch (id) {
                case 1 -> FUZZY;
                case 2 -> TAG;
                default -> EXACT;
            };
        }
    }

    public enum RedstoneMode {
        IGNORE(0, "gui.simple_resource_network.redstone.ignore", "⚡ Игнор"),
        HIGH(1, "gui.simple_resource_network.redstone.high", "⚡ Вкл"),
        LOW(2, "gui.simple_resource_network.redstone.low", "⚡ Выкл");

        private final int id;
        private final String translationKey;
        private final String shortName;

        RedstoneMode(int id, String translationKey, String shortName) {
            this.id = id;
            this.translationKey = translationKey;
            this.shortName = shortName;
        }

        public int getId() {
            return id;
        }

        public String getTranslationKey() {
            return translationKey;
        }

        public String getShortName() {
            return shortName;
        }

        public static RedstoneMode byId(int id) {
            return switch (id) {
                case 1 -> HIGH;
                case 2 -> LOW;
                default -> IGNORE;
            };
        }
    }

    public static boolean matches(ItemStack filter, ItemStack candidate, FilterMode mode) {
        if (filter.isEmpty() || candidate.isEmpty()) {
            return false;
        }
        return switch (mode) {
            case FUZZY -> candidate.is(filter.getItem());
            case TAG -> candidate.is(filter.getItem()) || filter.typeHolder().tags().anyMatch(candidate::is);
            default ->
                    ItemStack.isSameItemSameComponents(filter, candidate)
                            || (filter.isComponentsPatchEmpty() && candidate.is(filter.getItem()));
        };
    }
}
