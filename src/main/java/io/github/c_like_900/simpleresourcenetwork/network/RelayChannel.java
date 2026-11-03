package io.github.c_like_900.simpleresourcenetwork.network;

/** Data carried by a relay; the resource channel never bridges the two pattern channels. */
public enum RelayChannel implements net.minecraft.util.StringRepresentable {
    NETWORK(0xFF38A5FF, "Ресурсы"),
    CRAFTING(0xFFFF9500, "Шаблоны"),
    ENTANGLED(0xFF38D66B, "Запутанные шаблоны");
    private final int color;
    private final String label;

    RelayChannel(int color, String label) {
        this.color = color;
        this.label = label;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public int color() {
        return color;
    }

    public String label() {
        return label;
    }

    public static RelayChannel fromId(int id) {
        return id >= 0 && id < values().length ? values()[id] : NETWORK;
    }
}
