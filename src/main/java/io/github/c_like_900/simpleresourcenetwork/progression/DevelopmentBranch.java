package io.github.c_like_900.simpleresourcenetwork.progression;

/** The original seven groups retain their ordinals; new machine families are appended. */
public enum DevelopmentBranch {
    ENERGY("energy", "Энергобуфер"),
    DRAWERS("drawers", "Хранение"),
    IMPORT("import", "Импорт"),
    EXPORT("export", "Экспорт"),
    CRAFTING("crafting", "Автокрафт"),
    INTERFACES("interfaces", "Интерфейсы"),
    WIRELESS("wireless", "Связь"),
    SYNTHESIS("synthesis", "Синтезатор"),
    CONDENSATION("condensation", "Конденсатор"),
    FLUIDS("fluids", "Жидкости"),
    ESSENCES("essences", "Эссенции"),
    GASES("gases", "Газы"),
    PIPES("pipes", "Трубы"),
    PROJECTOR("projector", "Проектор"),
    DECONSTRUCTOR("deconstructor", "Деконструктор");

    public static final int COUNT = values().length;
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
