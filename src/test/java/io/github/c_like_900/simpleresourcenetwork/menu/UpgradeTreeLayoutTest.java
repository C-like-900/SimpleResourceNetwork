package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

/** Geometry, connectivity, non-overlap, coordinate transform, and icon asset checks for UpgradeTreeLayout. */
public final class UpgradeTreeLayoutTest {
    private static final double MIN_NODE_DISTANCE = 48.0;
    private static int assertions;

    public static void main(String[] args) throws IOException {
        allAttributesPresentExactlyOnce();
        acyclicAndConnectedToCore();
        nonOverlappingAndWithinWorldBounds();
        coordinateTransformsAndHitTesting();
        iconAssetsExistAndHaveExactDimensions();
        System.out.println("UpgradeTreeLayout: " + assertions + " checks passed");
    }

    private static void allAttributesPresentExactlyOnce() {
        List<UpgradeTreeLayout.Node> nodes = UpgradeTreeLayout.nodes();
        check(
                nodes.size() == DevelopmentAttribute.COUNT,
                "tree contains exact count of all " + DevelopmentAttribute.COUNT + " attributes");
        Set<DevelopmentAttribute> seen = EnumSet.noneOf(DevelopmentAttribute.class);
        for (UpgradeTreeLayout.Node node : nodes) {
            check(seen.add(node.attribute()), "attribute appears once: " + node.attribute());
            check(UpgradeTreeLayout.nodeOf(node.attribute()) == node, "lookup matches node: " + node.attribute());
            check(node.section() != null, "node has a sector: " + node.attribute());
            check(node.icon() != null, "node has an icon identifier: " + node.attribute());
        }
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            check(seen.contains(attribute), "missing attribute in tree: " + attribute);
        }
    }

    private static void acyclicAndConnectedToCore() {
        int directCoreSpokes = 0;
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            if (node.parent() == null) {
                directCoreSpokes++;
            }
            Set<DevelopmentAttribute> visited = new HashSet<>();
            DevelopmentAttribute current = node.attribute();
            while (current != null) {
                check(visited.add(current), "cycle detected involving " + current);
                UpgradeTreeLayout.Node currentNode = UpgradeTreeLayout.nodeOf(current);
                check(currentNode != null, "parent node exists for " + current);
                current = currentNode.parent();
            }
        }
        check(directCoreSpokes >= 10, "multiple independent branches radiate directly from the central core");
    }

    private static void nonOverlappingAndWithinWorldBounds() {
        List<UpgradeTreeLayout.Node> nodes = UpgradeTreeLayout.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            UpgradeTreeLayout.Node a = nodes.get(i);
            check(
                    a.x() >= UpgradeTreeLayout.WORLD_MIN_X + 20 && a.x() <= UpgradeTreeLayout.WORLD_MAX_X - 20,
                    "node X inside world bounds: " + a.attribute());
            check(
                    a.y() >= UpgradeTreeLayout.WORLD_MIN_Y + 20 && a.y() <= UpgradeTreeLayout.WORLD_MAX_Y - 20,
                    "node Y inside world bounds: " + a.attribute());
            double distCore = Math.hypot(a.x() - UpgradeTreeLayout.CORE_X, a.y() - UpgradeTreeLayout.CORE_Y);
            check(distCore >= 60.0, "node " + a.attribute() + " clears central core (distance=" + distCore + ")");
            for (int j = i + 1; j < nodes.size(); j++) {
                UpgradeTreeLayout.Node b = nodes.get(j);
                double dist = Math.hypot(a.x() - b.x(), a.y() - b.y());
                check(
                        dist >= MIN_NODE_DISTANCE,
                        "nodes " + a.attribute() + " and " + b.attribute() + " overlap (distance=" + dist + ")");
            }
        }
    }

    private static void coordinateTransformsAndHitTesting() {
        check(UpgradeTreeLayout.isCoreAtWorld(0, 0), "core hit test succeeds at (0,0)");
        check(!UpgradeTreeLayout.isCoreAtWorld(30, 0), "core hit test misses outside frame");
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            check(
                    UpgradeTreeLayout.nodeAtWorld(node.x(), node.y()) == node,
                    "node hits at center: " + node.attribute());
            double sx = UpgradeTreeLayout.worldToScreenX(node.x(), 40.0, 0.75f, 10, 398);
            double sy = UpgradeTreeLayout.worldToScreenY(node.y(), -25.0, 0.75f, 48, 182);
            double wx = UpgradeTreeLayout.screenToWorldX(sx, 40.0, 0.75f, 10, 398);
            double wy = UpgradeTreeLayout.screenToWorldY(sy, -25.0, 0.75f, 48, 182);
            check(
                    Math.abs(wx - node.x()) < 1e-6 && Math.abs(wy - node.y()) < 1e-6,
                    "world<->screen transform round-trips for " + node.attribute());
        }
        check(
                UpgradeTreeLayout.clampZoom(0.1f) == UpgradeTreeLayout.MIN_ZOOM
                        && UpgradeTreeLayout.clampZoom(5.0f) == UpgradeTreeLayout.MAX_ZOOM,
                "zoom clamps within bounds");
        check(
                ControllerLayout.COST_Y + ControllerLayout.COST_VIEW_HEIGHT <= ControllerLayout.BUTTON_Y,
                "inspector cost list clears purchase button");
    }

    private static void iconAssetsExistAndHaveExactDimensions() throws IOException {
        Path base = Path.of("src/main/resources/assets/simple_resource_network/textures/gui/upgrade");
        checkPng(base.resolve("controller_core.png"), 16, 16);
        checkPng(base.resolve("tree_background.png"), 32, 32);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            checkPng(base.resolve(attribute.key() + ".png"), 16, 16);
        }
    }

    private static void checkPng(Path path, int expectedW, int expectedH) throws IOException {
        check(Files.isRegularFile(path), "missing upgrade texture: " + path);
        BufferedImage img = ImageIO.read(path.toFile());
        check(
                img != null && img.getWidth() == expectedW && img.getHeight() == expectedH,
                "texture " + path.getFileName() + " must be " + expectedW + "x" + expectedH);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError("UpgradeTreeLayoutTest: " + message);
        }
    }
}
