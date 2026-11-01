package io.github.c_like_900.simpleresourcenetwork.util;

public class DrawerDisplayTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        check(DrawerDisplay.quantity(0).equals("0"), "empty drawer remains labelled");
        check(DrawerDisplay.quantity(64).equals("64"), "one exact stack");
        check(DrawerDisplay.quantity(8192).equals("8 192"), "exact grouped count");
        check(DrawerDisplay.quantity(2097152).equals("2 097 152"), "large count is still exact");
        check(DrawerDisplay.quantity(Integer.MAX_VALUE).equals("2 147 483 647"), "largest supported quantity");
        check(DrawerDisplay.capacity(2048).equals("из 2 048"), "base capacity");
        check(DrawerDisplay.capacity(2097152).equals("из 2,1 млн"), "large capacity with understandable units");
        check(DrawerDisplay.capacity(1000000000).equals("из 1 млрд"), "configurable billion capacity");
        check(DrawerDisplay.fill(1024, 2048) == .5f, "half full");
        check(DrawerDisplay.fill(3000, 2048) == 1f, "over capacity bar bounded");
        check(DrawerDisplay.fill(0, 0) == 0, "invalid/empty limit safe");
        check(DrawerDisplay.quantity(-1).equals("0"), "negative corrupt display bounded");
        System.out.println("Drawer display: " + checks + " checks passed");
    }
}
