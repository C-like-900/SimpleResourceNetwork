package io.github.c_like_900.simpleresourcenetwork.redstone;

/** Operating logic category of a Logic Beacon. */
public enum LogicBeaconKind {
    MANUAL(0, "manual", "Ручной"),
    RESOURCE(1, "resource", "Ресурс"),
    ENERGY_HYSTERESIS(2, "energy_hysteresis", "FE %"),
    AUTOCRAFT(3, "autocraft", "Крафт"),
    PLAYER_PROXIMITY(4, "player_proximity", "Игрок"),
    RADIO_TRANSMITTER(5, "radio_tx", "Перед."),
    RADIO_RECEIVER(6, "radio_rx", "Приём");

    private final int id;
    private final String key;
    private final String shortLabel;

    LogicBeaconKind(int id, String key, String shortLabel) {
        this.id = id;
        this.key = key;
        this.shortLabel = shortLabel;
    }

    public int id() {
        return id;
    }

    public String key() {
        return key;
    }

    public String shortLabel() {
        return shortLabel;
    }

    public static LogicBeaconKind byId(int id) {
        for (LogicBeaconKind kind : values()) {
            if (kind.id == id) {
                return kind;
            }
        }
        return MANUAL;
    }

    public static LogicBeaconKind byKey(String key) {
        if (key == null) {
            return MANUAL;
        }
        for (LogicBeaconKind kind : values()) {
            if (kind.key.equalsIgnoreCase(key)) {
                return kind;
            }
        }
        return MANUAL;
    }
}
