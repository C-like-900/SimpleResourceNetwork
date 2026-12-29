package io.github.c_like_900.simpleresourcenetwork.deconstructor;

/** Live operational status reported by a Quantum Deconstructor to its GUI and Network Topology Map. */
public enum DeconstructorStatus {
    IDLE(0, "Ожидание предметов"),
    WORKING(1, "Идёт деконструкция"),
    PAUSED(2, "На паузе"),
    NO_NETWORK(3, "Нет подключения к сети"),
    NO_ENERGY(4, "Недостаточно энергии FE"),
    OUTPUT_FULL(5, "Буфер выдачи переполнен"),
    UNSUPPORTED(6, "Предмет нельзя разобрать"),
    NEED_MORE_INPUT(7, "Нужно больше предметов для рецепта"),
    NEED_XP_UPGRADE(8, "Нужно улучшение «Извлечение XP»");

    private final int code;
    private final String label;

    DeconstructorStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static DeconstructorStatus byCode(int code) {
        for (DeconstructorStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return IDLE;
    }
}
