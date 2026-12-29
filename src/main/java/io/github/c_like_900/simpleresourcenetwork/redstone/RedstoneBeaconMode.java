package io.github.c_like_900.simpleresourcenetwork.redstone;

/** Output activation mode for a Redstone Beacon controlled from a Monitor or its own GUI. */
public enum RedstoneBeaconMode {
    TOGGLE(0, "toggle", "Переключатель", 0),
    PULSE_1S(1, "pulse_1s", "Импульс (1 с)", 20),
    PULSE_5S(2, "pulse_5s", "Импульс (5 с)", 100);

    private final int id;
    private final String key;
    private final String label;
    private final int pulseTicks;

    RedstoneBeaconMode(int id, String key, String label, int pulseTicks) {
        this.id = id;
        this.key = key;
        this.label = label;
        this.pulseTicks = pulseTicks;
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

    public int pulseTicks() {
        return pulseTicks;
    }

    public boolean isPulse() {
        return pulseTicks > 0;
    }

    public RedstoneBeaconMode next() {
        RedstoneBeaconMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static RedstoneBeaconMode byId(int id) {
        for (RedstoneBeaconMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return TOGGLE;
    }

    public static RedstoneBeaconMode byKey(String key) {
        for (RedstoneBeaconMode mode : values()) {
            if (mode.key.equalsIgnoreCase(key)) {
                return mode;
            }
        }
        return TOGGLE;
    }
}
