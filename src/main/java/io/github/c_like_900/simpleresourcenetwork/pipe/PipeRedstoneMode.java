package io.github.c_like_900.simpleresourcenetwork.pipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** Redstone activation rule for active pipe endpoints. */
public enum PipeRedstoneMode {
    ALWAYS("always", "Всегда"),
    HIGH("high", "Сигнал ВКЛ"),
    LOW("low", "Сигнал ВЫКЛ");

    public static final Codec<PipeRedstoneMode> CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        for (PipeRedstoneMode mode : values()) {
                            if (mode.key.equalsIgnoreCase(value)) {
                                return DataResult.success(mode);
                            }
                        }
                        return DataResult.error(() -> "Unknown pipe redstone mode: " + value);
                    },
                    PipeRedstoneMode::key);

    private final String key;
    private final String label;

    PipeRedstoneMode(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public boolean allows(boolean powered) {
        return switch (this) {
            case ALWAYS -> true;
            case HIGH -> powered;
            case LOW -> !powered;
        };
    }

    public PipeRedstoneMode next() {
        PipeRedstoneMode[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static PipeRedstoneMode byOrdinal(int ordinal) {
        PipeRedstoneMode[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ALWAYS;
    }
}
