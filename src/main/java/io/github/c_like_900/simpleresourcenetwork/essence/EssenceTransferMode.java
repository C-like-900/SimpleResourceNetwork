package io.github.c_like_900.simpleresourcenetwork.essence;

/** Transfer policy for single-essence storage blocks (SourceVessel and SoulPhylactery). */
public enum EssenceTransferMode {
    BUFFER("Буфер", 0xFF9C7AE8),
    PULL("Приём", 0xFF4CA8E0),
    PUSH("Раздача", 0xFFE8A450);

    private final String label;
    private final int color;

    EssenceTransferMode(String label, int color) {
        this.label = label;
        this.color = color;
    }

    public String label() {
        return label;
    }

    public int color() {
        return color;
    }

    public EssenceTransferMode next() {
        EssenceTransferMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static EssenceTransferMode byId(int id) {
        EssenceTransferMode[] values = values();
        return id >= 0 && id < values.length ? values[id] : BUFFER;
    }
}
