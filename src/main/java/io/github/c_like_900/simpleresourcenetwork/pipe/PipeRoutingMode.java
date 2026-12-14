package io.github.c_like_900.simpleresourcenetwork.pipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** Target ordering policy for EXTRACT (push) and PULL (suction) pipe endpoints. */
public enum PipeRoutingMode {
    NEAREST("nearest", "Ближайший"),
    FURTHEST("furthest", "Дальний"),
    ROUND_ROBIN("round_robin", "По кругу"),
    RANDOM("random", "Случайный");

    public static final Codec<PipeRoutingMode> CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        for (PipeRoutingMode mode : values()) {
                            if (mode.key.equalsIgnoreCase(value)) {
                                return DataResult.success(mode);
                            }
                        }
                        return DataResult.error(() -> "Unknown pipe routing mode: " + value);
                    },
                    PipeRoutingMode::key);

    private final String key;
    private final String label;

    PipeRoutingMode(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public PipeRoutingMode next() {
        PipeRoutingMode[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static PipeRoutingMode byOrdinal(int ordinal) {
        PipeRoutingMode[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NEAREST;
    }
}
