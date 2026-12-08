package io.github.c_like_900.simpleresourcenetwork.energycell;

/** Transfer direction policy for each face of an EnergyCell. */
public enum EnergySideMode {
    BOTH("Оба", 0xFF42C9A0),
    INPUT("Вход", 0xFF4CA8E0),
    OUTPUT("Выход", 0xFFF0A050),
    DISABLED("Выкл", 0xFF53616B);

    private final String label;
    private final int color;

    EnergySideMode(String label, int color) {
        this.label = label;
        this.color = color;
    }

    public String label() {
        return label;
    }

    public int color() {
        return color;
    }

    public boolean allowsInput() {
        return this == BOTH || this == INPUT;
    }

    public boolean allowsOutput() {
        return this == BOTH || this == OUTPUT;
    }

    public EnergySideMode next() {
        EnergySideMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static EnergySideMode byId(int id) {
        EnergySideMode[] values = values();
        return id >= 0 && id < values.length ? values[id] : BOTH;
    }
}
