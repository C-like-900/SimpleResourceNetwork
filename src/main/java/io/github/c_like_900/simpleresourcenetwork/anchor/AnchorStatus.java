package io.github.c_like_900.simpleresourcenetwork.anchor;

/** Operational status of a Network Anchor block, synced to its configuration screen. */
public enum AnchorStatus {
    ACTIVE(0, "Активен", 0xFF2BD465),
    NO_NETWORK(1, "Нет подключения к сети", 0xFFE49A90),
    NO_POWER(2, "Недостаточно энергии", 0xFFE49A90),
    DUPLICATE(3, "Дубликат: активен другой якорь", 0xFFFFB74D),
    CONFLICT(4, "Конфликт контроллеров", 0xFFE49A90);

    private final int code;
    private final String label;
    private final int color;

    AnchorStatus(int code, String label, int color) {
        this.code = code;
        this.label = label;
        this.color = color;
    }

    public int code() {
        return code;
    }

    public String label() {
        return label;
    }

    public int color() {
        return color;
    }

    public static AnchorStatus byCode(int code) {
        for (AnchorStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return NO_NETWORK;
    }
}
