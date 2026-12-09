package io.github.c_like_900.simpleresourcenetwork.blockentity;

/** Energy supply modes for Pattern Providers when unlocked in the Controller. */
public enum CrafterEnergyMode {
    OFF(0, "off", "FE: Выкл", "Выключено", "Передача энергии отключена."),
    ALWAYS(
            1,
            "always",
            "FE: Всегда",
            "Постоянная передача",
            "Постоянно подаёт энергию из сети в подключённый механизм."),
    WHILE_WORKING(
            2,
            "while_working",
            "FE: При работе",
            "При работе шаблона",
            "Подаёт энергию из сети только пока выполняется шаблон.");

    private final int id;
    private final String key;
    private final String buttonLabel;
    private final String label;
    private final String description;

    CrafterEnergyMode(int id, String key, String buttonLabel, String label, String description) {
        this.id = id;
        this.key = key;
        this.buttonLabel = buttonLabel;
        this.label = label;
        this.description = description;
    }

    public int id() {
        return id;
    }

    public String key() {
        return key;
    }

    public String buttonLabel() {
        return buttonLabel;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public CrafterEnergyMode next() {
        CrafterEnergyMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static String lockedButtonLabel() {
        return "FE: Закрыто";
    }

    public static CrafterEnergyMode byId(int id) {
        for (CrafterEnergyMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return OFF;
    }

    public static CrafterEnergyMode byKey(String key) {
        if (key == null || key.isEmpty()) {
            return OFF;
        }
        for (CrafterEnergyMode mode : values()) {
            if (mode.key.equals(key)) {
                return mode;
            }
        }
        return OFF;
    }
}
