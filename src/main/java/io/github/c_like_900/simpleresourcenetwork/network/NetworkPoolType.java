package io.github.c_like_900.simpleresourcenetwork.network;

/** Single-resource network pool families aggregated across connected storage nodes for Monitors and Terminals. */
public enum NetworkPoolType {
    ENERGY("energy", "Энергия", "FE"),
    EXPERIENCE("experience", "Опыт", "XP"),
    SOURCE("source", "Исток", "Исток"),
    SOULS("souls", "Души", "Душ");

    private final String key;
    private final String label;
    private final String unit;

    NetworkPoolType(String key, String label, String unit) {
        this.key = key;
        this.label = label;
        this.unit = unit;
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
}
