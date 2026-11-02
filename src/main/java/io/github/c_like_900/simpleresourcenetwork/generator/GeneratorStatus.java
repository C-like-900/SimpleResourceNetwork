package io.github.c_like_900.simpleresourcenetwork.generator;

/** Stable status order shared by the menu and the block renderer. */
public enum GeneratorStatus {
    NO_SAMPLE,
    COLLECTING,
    READY,
    PAUSED,
    NO_ENERGY,
    OUTPUT_FULL;

    public static GeneratorStatus fromId(int id) {
        return id >= 0 && id < values().length ? values()[id] : NO_SAMPLE;
    }
}
