package io.github.c_like_900.simpleresourcenetwork.terminal;

/** Independent upgrades belong to one terminal item, never to its owner or controller. */
public enum TerminalUpgrade {
    CRAFTING("crafting", "Верстак", 1),
    PATTERNS("patterns", "Шаблоны", 1),
    JOBS("jobs", "Автокрафт", 1),
    QUANTUM("quantum", "Квантовая связь", 3);

    private final String key;
    private final String title;
    private final int maxLevel;

    TerminalUpgrade(String key, String title, int maxLevel) {
        this.key = key;
        this.title = title;
        this.maxLevel = maxLevel;
    }

    public String key() {
        return key;
    }

    public String title() {
        return title;
    }

    public int maxLevel() {
        return maxLevel;
    }
}
