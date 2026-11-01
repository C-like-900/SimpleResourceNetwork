package io.github.c_like_900.simpleresourcenetwork.menu;

/** Shared coordinates of recipe samples, real template slots and player inventory. */
public final class PatternTerminalLayout {
    private static final int INPUT_SLOT_COUNT = 81;
    private static final int OUTPUT_SLOT_COUNT = 27;
    private static final int GHOST_SLOT_COUNT = INPUT_SLOT_COUNT + OUTPUT_SLOT_COUNT;
    private static final int INPUT_PATTERN_SLOT = GHOST_SLOT_COUNT;
    private static final int OUTPUT_PATTERN_SLOT = INPUT_PATTERN_SLOT + 1;
    private static final int PLAYER_INVENTORY_START = OUTPUT_PATTERN_SLOT + 1;
    private static final int PLAYER_HOTBAR_START = PLAYER_INVENTORY_START + 27;
    private static final int PLAYER_INVENTORY_END = PLAYER_HOTBAR_START + 9;
    private static final int CRAFTING_GRID_WIDTH = 3;
    private static final int CRAFTING_GRID_SLOTS = 9;
    private static final int INPUT_COLUMNS = 9;
    private static final int OUTPUT_COLUMNS = 3;
    private static final int VISIBLE_RECIPE_ROWS = 3;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int SLOT_SPACING = 18;
    private static final int HIDDEN_COORDINATE = -2000;

    public static final int WIDTH = 328;
    public static final int HEIGHT = 236;
    public static final int RECIPE_Y = 68;
    public static final int SCROLL_MAX = 6;

    public record Position(int x, int y) {
        public boolean visible() {
            return x >= 0 && y >= 0;
        }
    }

    private static final Position HIDDEN = new Position(HIDDEN_COORDINATE, HIDDEN_COORDINATE);

    private PatternTerminalLayout() {}

    public static Position position(int slot, boolean processing, int inputScrollRows, int outputScrollRows) {
        if (slot >= 0 && slot < INPUT_SLOT_COUNT) {
            if (!processing) {
                return slot < CRAFTING_GRID_SLOTS
                        ? new Position(
                                52 + (slot % CRAFTING_GRID_WIDTH) * SLOT_SPACING,
                                RECIPE_Y + (slot / CRAFTING_GRID_WIDTH) * SLOT_SPACING)
                        : HIDDEN;
            }
            int row = slot / INPUT_COLUMNS - Math.clamp(inputScrollRows, 0, SCROLL_MAX);
            return row >= 0 && row < VISIBLE_RECIPE_ROWS
                    ? new Position(16 + (slot % INPUT_COLUMNS) * SLOT_SPACING, RECIPE_Y + row * SLOT_SPACING)
                    : HIDDEN;
        }
        if (slot >= INPUT_SLOT_COUNT && slot < GHOST_SLOT_COUNT) {
            if (!processing) {
                return slot == INPUT_SLOT_COUNT ? new Position(158, 86) : HIDDEN;
            }
            int index = slot - INPUT_SLOT_COUNT;
            int row = index / OUTPUT_COLUMNS - Math.clamp(outputScrollRows, 0, SCROLL_MAX);
            return row >= 0 && row < VISIBLE_RECIPE_ROWS
                    ? new Position(252 + (index % OUTPUT_COLUMNS) * SLOT_SPACING, RECIPE_Y + row * SLOT_SPACING)
                    : HIDDEN;
        }
        if (slot == INPUT_PATTERN_SLOT) {
            return new Position(204, 154);
        }
        if (slot == OUTPUT_PATTERN_SLOT) {
            return new Position(262, 154);
        }
        if (slot >= PLAYER_INVENTORY_START && slot < PLAYER_HOTBAR_START) {
            return new Position(
                    8 + (slot - PLAYER_INVENTORY_START) % INVENTORY_COLUMNS * SLOT_SPACING,
                    145 + (slot - PLAYER_INVENTORY_START) / INVENTORY_COLUMNS * SLOT_SPACING);
        }
        if (slot >= PLAYER_HOTBAR_START && slot < PLAYER_INVENTORY_END) {
            return new Position(8 + (slot - PLAYER_HOTBAR_START) * SLOT_SPACING, 205);
        }
        return HIDDEN;
    }
}
