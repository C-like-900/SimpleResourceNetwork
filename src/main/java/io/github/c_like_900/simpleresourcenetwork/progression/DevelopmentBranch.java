package io.github.c_like_900.simpleresourcenetwork.progression;

/** Seven display groups; this order is retained only for migration of old branch levels. */
public enum DevelopmentBranch {
    ENERGY("energy", "Энергобуфер"),
    DRAWERS("drawers", "Хранение"),
    IMPORT("import", "Импорт"),
    EXPORT("export", "Экспорт"),
    CRAFTING("crafting", "Автокрафт"),
    INTERFACES("interfaces", "Интерфейсы"),
    WIRELESS("wireless", "Связь");

    public static final int COUNT = 7;
    public static final int LEVEL_LIMIT = 5;
    private final String key;
    private final String label;

    DevelopmentBranch(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }
}
