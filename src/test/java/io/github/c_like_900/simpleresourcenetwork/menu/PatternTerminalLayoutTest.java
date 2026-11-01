package io.github.c_like_900.simpleresourcenetwork.menu;

import java.util.ArrayList;
import java.util.List;

public final class PatternTerminalLayoutTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        for (boolean processing : new boolean[] {false, true}) {
            for (int offset : new int[] {0, 3, 6}) {
                List<PatternTerminalLayout.Position> cells = new ArrayList<>();
                for (int i = 0; i < 146; i++) {
                    var slotPosition = PatternTerminalLayout.position(i, processing, offset, offset);
                    if (!slotPosition.visible()) {
                        continue;
                    }
                    check(
                            slotPosition.x() >= 0
                                    && slotPosition.x() + 16 < 328
                                    && slotPosition.y() >= 0
                                    && slotPosition.y() + 16 < 236,
                            "slot inside GUI");
                    for (var other : cells) {
                        check(
                                !(slotPosition.x() < other.x() + 16
                                        && slotPosition.x() + 16 > other.x()
                                        && slotPosition.y() < other.y() + 16
                                        && slotPosition.y() + 16 > other.y()),
                                "visible slots never overlap");
                    }
                    cells.add(slotPosition);
                }
                check(cells.size() == (processing ? 74 : 48), "all recipe, template and inventory slots represented");
            }
        }
        check(PatternTerminalLayout.position(80, true, 6, 6).visible(), "last of 81 inputs reachable");
        check(PatternTerminalLayout.position(107, true, 6, 6).visible(), "last of 27 outputs reachable");
        check(!PatternTerminalLayout.position(80, false, 0, 0).visible(), "processing inputs hidden in crafting mode");
        System.out.println("Pattern terminal layout: " + checks + " checks passed");
    }
}
