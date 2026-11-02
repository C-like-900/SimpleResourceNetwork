package io.github.c_like_900.simpleresourcenetwork.client.gui;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Screen-space motion, perspective independence and viewport constraints without starting Minecraft. */
public final class HudCardAnchorTest {
    private static int checks;

    private static void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        var center = HudCardAnchor.position(0, 0, 1000, 600, 200, 84);
        check(
                center.x() > 500 && center.y() + 84 < 300,
                "card stays entirely above and right of the projected block center when room permits");
        var left = HudCardAnchor.position(-.25, 0, 1000, 600, 200, 84);
        var right = HudCardAnchor.position(.25, 0, 1000, 600, 200, 84);
        var above = HudCardAnchor.position(0, .25, 1000, 600, 200, 84);
        check(
                center.x() - left.x() == 125 && right.x() - center.x() == 125,
                "card follows horizontal camera-relative screen motion rather than the crosshair");
        check(center.y() - above.y() == 75, "world-up projected movement moves the card up in GUI coordinates");

        var perspective = new Matrix4f().perspective((float) Math.toRadians(70), 1000f / 600, .05f, 1024f);
        var near = perspective.transformProject(new Vector3f(0, 0, -2));
        var far = perspective.transformProject(new Vector3f(0, 0, -20));
        check(
                HudCardAnchor.position(near.x, near.y, 1000, 600, 200, 84)
                        .equals(HudCardAnchor.position(far.x, far.y, 1000, 600, 200, 84)),
                "distance changes perspective depth but do not move or scale a centered HUD card");

        for (int width : new int[] {320, 480, 853}) {
            for (int height : new int[] {180, 256, 480}) {
                for (int cardWidth : new int[] {148, 220, 300}) {
                    for (double x : new double[] {-2, -1, -.6, 0, .6, 1, 2}) {
                        for (double y : new double[] {-2, -1, -.6, 0, .6, 1, 2}) {
                            var position = HudCardAnchor.position(x, y, width, height, cardWidth, 84);
                            check(
                                    position.x() >= 4
                                            && position.y() >= 4
                                            && position.x() + cardWidth <= width - 4
                                            && position.y() + 84 <= height - 4,
                                    "card stays readable at every viewport edge without changing dimensions");
                        }
                    }
                }
            }
        }
        check(
                HudCardAnchor.position(0, 0, 320, 180, 400, 200).equals(new HudCardAnchor.Position(0, 0)),
                "an oversized card never receives negative coordinates or an implicit scale change");
        check(
                HudCardAnchor.position(Double.NaN, 0, 320, 180, 200, 84) == null
                        && HudCardAnchor.position(0, Double.POSITIVE_INFINITY, 320, 180, 200, 84) == null
                        && HudCardAnchor.position(Double.MAX_VALUE, 0, 320, 180, 200, 84) == null,
                "invalid or overflowing projections are hidden instead of producing corrupt GUI coordinates");
        check(
                HudCardAnchor.position(0, 0, 0, 180, 200, 84) == null
                        && HudCardAnchor.position(0, 0, 320, 180, -1, 84) == null,
                "invalid viewport/card sizes are handled without a render exception");
        System.out.println("Transceiver HUD anchor: " + checks + " checks passed");
    }
}
