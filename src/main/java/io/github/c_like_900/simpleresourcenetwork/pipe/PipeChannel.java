package io.github.c_like_900.simpleresourcenetwork.pipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Locale;

/** Resource channel bitmask values shared by specialized pipes and the Universal Pipe. */
public enum PipeChannel {
    ITEM("item", "Предметы", "Пр.", 0xFFE39E4B, true),
    FLUID("fluid", "Жидкости", "Жд.", 0xFF47B2F0, true),
    ENERGY("energy", "Энергия", "FE", 0xFFF2C84B, false),
    GAS("gas", "Газы", "Газ", 0xFF45DFB5, true),
    EXPERIENCE("experience", "Опыт", "XP", 0xFF7BE85D, false),
    SOURCE("source", "Исток", "Ист.", 0xFFD46BFF, false),
    SOUL("soul", "Души", "Душ", 0xFF42E3F0, false);

    public static final int COUNT = values().length;
    public static final int ALL_MASK = (1 << COUNT) - 1;

    public static final Codec<PipeChannel> CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        for (PipeChannel channel : values()) {
                            if (channel.key.equalsIgnoreCase(value)) {
                                return DataResult.success(channel);
                            }
                        }
                        return DataResult.error(() -> "Unknown pipe channel: " + value);
                    },
                    PipeChannel::key);

    private final String key;
    private final String label;
    private final String shortLabel;
    private final int color;
    private final boolean supportsFilter;

    PipeChannel(String key, String label, String shortLabel, int color, boolean supportsFilter) {
        this.key = key;
        this.label = label;
        this.shortLabel = shortLabel;
        this.color = color;
        this.supportsFilter = supportsFilter;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public String shortLabel() {
        return shortLabel;
    }

    public int color() {
        return color;
    }

    public boolean supportsFilter() {
        return supportsFilter;
    }

    public static PipeChannel byOrdinal(int ordinal) {
        PipeChannel[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ITEM;
    }

    public static PipeChannel byKey(String key) {
        if (key != null) {
            String lower = key.toLowerCase(Locale.ROOT);
            for (PipeChannel channel : values()) {
                if (channel.key.equals(lower)) {
                    return channel;
                }
            }
        }
        return ITEM;
    }
}
