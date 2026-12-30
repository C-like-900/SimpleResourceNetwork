package io.github.c_like_900.simpleresourcenetwork.redstone;

/** All 7 Simple Resource Network resource domains supported by the Logic Beacon's resource condition. */
public enum LogicBeaconResourceType {
    ITEM(0, "item", "Предмет", "шт", true),
    FLUID(1, "fluid", "Жидкость", "mB", true),
    GAS(2, "gas", "Газ", "mB", true),
    ENERGY(3, "energy", "Энергия", "FE", false),
    XP(4, "xp", "Опыт", "XP", false),
    SOURCE(5, "source", "Исток", "Ист", false),
    SOUL(6, "soul", "Души", "Душ", false);

    private final int id;
    private final String key;
    private final String label;
    private final String unit;
    private final boolean needsTargetId;

    LogicBeaconResourceType(int id, String key, String label, String unit, boolean needsTargetId) {
        this.id = id;
        this.key = key;
        this.label = label;
        this.unit = unit;
        this.needsTargetId = needsTargetId;
    }

    public int id() {
        return id;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public String unit() {
        return unit;
    }

    public boolean needsTargetId() {
        return needsTargetId;
    }

    public LogicBeaconResourceType next() {
        LogicBeaconResourceType[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static LogicBeaconResourceType byId(int id) {
        for (LogicBeaconResourceType type : values()) {
            if (type.id == id) {
                return type;
            }
        }
        return ITEM;
    }

    public static LogicBeaconResourceType byKey(String key) {
        if (key == null) {
            return ITEM;
        }
        for (LogicBeaconResourceType type : values()) {
            if (type.key.equalsIgnoreCase(key)) {
                return type;
            }
        }
        return ITEM;
    }
}
