package io.github.c_like_900.simpleresourcenetwork.pipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

/** Transfer direction mode configured per (face, channel) on a logistic pipe endpoint. */
public enum PipeFaceMode {
    PASSIVE("passive", "Пассивный (Вход)", 0xFF8FA0B4),
    EXTRACT("extract", "Извлечение", 0xFFF59A3D),
    PULL("pull", "Втягивание", 0xFF42D6F0),
    DISABLED("disabled", "Выкл", 0xFF6B7280);

    public static final Codec<PipeFaceMode> CODEC =
            Codec.STRING.comapFlatMap(
                    value -> {
                        for (PipeFaceMode mode : values()) {
                            if (mode.key.equalsIgnoreCase(value)) {
                                return DataResult.success(mode);
                            }
                        }
                        return DataResult.error(() -> "Unknown pipe face mode: " + value);
                    },
                    PipeFaceMode::key);

    private final String key;
    private final String label;
    private final int color;

    PipeFaceMode(String key, String label, int color) {
        this.key = key;
        this.label = label;
        this.color = color;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public int color() {
        return color;
    }

    public boolean isActiveDriver() {
        return this == EXTRACT || this == PULL;
    }

    public PipeFaceMode next(boolean pullUnlocked) {
        return switch (this) {
            case PASSIVE -> EXTRACT;
            case EXTRACT -> pullUnlocked ? PULL : DISABLED;
            case PULL -> DISABLED;
            case DISABLED -> PASSIVE;
        };
    }

    public static PipeFaceMode byOrdinal(int ordinal) {
        PipeFaceMode[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : PASSIVE;
    }
}
