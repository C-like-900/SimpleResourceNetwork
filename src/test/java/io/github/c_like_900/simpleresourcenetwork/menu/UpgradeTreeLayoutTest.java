package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

/**
 * Geometry, connectivity, non-overlap, non-crossing edge, device-hub gating, responsive layout, and icon asset checks
 * for UpgradeTreeLayout and ControllerLayout.
 */
public final class UpgradeTreeLayoutTest {
    private static final double MIN_NODE_DISTANCE = 38.0;
    private static int assertions;

    private record PointNode(String name, int x, int y) {}

    private record Edge(String label, int x1, int y1, int x2, int y2) {}

    public static void main(String[] args) throws IOException {
        allHubsAndAttributesPresentExactlyOnce();
        acyclicAndConnectedToCore();
        nonOverlappingWithinWorldBoundsAndNoEdgeCrossings();
        deviceHubGatingRules();
        coordinateTransformsAndResponsiveLayout();
        iconAssetsExistAndHaveExactDimensions();
        System.out.println("UpgradeTreeLayout: " + assertions + " checks passed");
    }

    private static void allHubsAndAttributesPresentExactlyOnce() {
        List<UpgradeTreeLayout.HubNode> hubs = UpgradeTreeLayout.hubNodes();
        check(hubs.size() == UpgradeDeviceHub.COUNT, "tree contains all " + UpgradeDeviceHub.COUNT + " device hubs");
        Set<UpgradeDeviceHub> seenHubs = EnumSet.noneOf(UpgradeDeviceHub.class);
        for (UpgradeTreeLayout.HubNode hub : hubs) {
            check(seenHubs.add(hub.hub()), "hub appears once: " + hub.hub());
            check(UpgradeTreeLayout.hubOf(hub.hub()) == hub, "hub lookup matches: " + hub.hub());
        }
        for (UpgradeDeviceHub hub : UpgradeDeviceHub.values()) {
            check(seenHubs.contains(hub), "missing hub in tree: " + hub);
        }

        List<UpgradeTreeLayout.Node> nodes = UpgradeTreeLayout.nodes();
        check(
                nodes.size() == DevelopmentAttribute.COUNT,
                "tree contains exact count of all " + DevelopmentAttribute.COUNT + " attributes");
        Set<DevelopmentAttribute> seen = EnumSet.noneOf(DevelopmentAttribute.class);
        for (UpgradeTreeLayout.Node node : nodes) {
            check(seen.add(node.attribute()), "attribute appears once: " + node.attribute());
            check(UpgradeTreeLayout.nodeOf(node.attribute()) == node, "lookup matches node: " + node.attribute());
            check(node.ownerHub() != null, "node has owner hub: " + node.attribute());
            check(
                    (node.parentHub() == null) != (node.parentAttribute() == null),
                    "node has exactly one parent (hub or attribute): " + node.attribute());
            check(node.icon() != null, "node has an icon identifier: " + node.attribute());
        }
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            check(seen.contains(attribute), "missing attribute in tree: " + attribute);
        }
    }

    private static void acyclicAndConnectedToCore() {
        for (UpgradeTreeLayout.HubNode hub : UpgradeTreeLayout.hubNodes()) {
            verifyReachesCore(hub.hub(), null, new HashSet<>());
        }
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            verifyReachesCore(null, node.attribute(), new HashSet<>());
        }
        // Verify XP, Source, and Soul branches are completely independent from each other (direct from Controller)
        check(
                UpgradeTreeLayout.hubOf(UpgradeDeviceHub.XP_OBELISK).parentHub() == UpgradeDeviceHub.CONTROLLER
                        && UpgradeTreeLayout.hubOf(UpgradeDeviceHub.SOURCE_VESSEL).parentHub()
                                == UpgradeDeviceHub.CONTROLLER
                        && UpgradeTreeLayout.hubOf(UpgradeDeviceHub.SOUL_PHYLACTERY).parentHub()
                                == UpgradeDeviceHub.CONTROLLER,
                "XP, Source, and Soul hubs branch independently from Controller Core");
        // Verify Buses trunk splits into Import, Export, Storage buses
        check(
                UpgradeTreeLayout.hubOf(UpgradeDeviceHub.IMPORT_BUS).parentHub() == UpgradeDeviceHub.BUSES
                        && UpgradeTreeLayout.hubOf(UpgradeDeviceHub.EXPORT_BUS).parentHub() == UpgradeDeviceHub.BUSES
                        && UpgradeTreeLayout.hubOf(UpgradeDeviceHub.STORAGE_BUS).parentHub() == UpgradeDeviceHub.BUSES,
                "Buses trunk splits into Import, Export, and Storage bus hubs");
        // Verify Dimensional Transceiver sits at the end of the regular wireless relay branch
        check(
                UpgradeTreeLayout.hubOf(UpgradeDeviceHub.DIMENSIONAL_RELAY).parentAttribute()
                        == DevelopmentAttribute.RELAY_CONNECTIONS,
                "Dimensional Transceiver extends the regular wireless relay branch");
    }

    private static void verifyReachesCore(UpgradeDeviceHub hub, DevelopmentAttribute attribute, Set<String> visited) {
        while (hub != UpgradeDeviceHub.CONTROLLER) {
            if (attribute != null) {
                String key = "A:" + attribute.name();
                check(visited.add(key), "cycle detected at " + key);
                var node = UpgradeTreeLayout.nodeOf(attribute);
                check(node != null, "attribute node exists: " + attribute);
                hub = node.parentHub();
                attribute = node.parentAttribute();
            } else {
                String key = "H:" + hub.name();
                check(visited.add(key), "cycle detected at " + key);
                var hubNode = UpgradeTreeLayout.hubOf(hub);
                check(hubNode != null, "hub node exists: " + hub);
                hub = hubNode.parentHub();
                attribute = hubNode.parentAttribute();
                check(hub != null || attribute != null, "non-core hub has parent: " + key);
            }
        }
    }

    private static void nonOverlappingWithinWorldBoundsAndNoEdgeCrossings() {
        List<PointNode> all = new ArrayList<>();
        for (UpgradeTreeLayout.HubNode h : UpgradeTreeLayout.hubNodes()) {
            all.add(new PointNode("HUB:" + h.hub(), h.x(), h.y()));
        }
        for (UpgradeTreeLayout.Node n : UpgradeTreeLayout.nodes()) {
            all.add(new PointNode("ATTR:" + n.attribute(), n.x(), n.y()));
        }
        for (int i = 0; i < all.size(); i++) {
            PointNode a = all.get(i);
            check(
                    a.x() >= UpgradeTreeLayout.WORLD_MIN_X + 20 && a.x() <= UpgradeTreeLayout.WORLD_MAX_X - 20,
                    "X inside world bounds: " + a.name() + " x=" + a.x());
            check(
                    a.y() >= UpgradeTreeLayout.WORLD_MIN_Y + 20 && a.y() <= UpgradeTreeLayout.WORLD_MAX_Y - 20,
                    "Y inside world bounds: " + a.name() + " y=" + a.y());
            for (int j = i + 1; j < all.size(); j++) {
                PointNode b = all.get(j);
                double dist = Math.hypot(a.x() - b.x(), a.y() - b.y());
                check(dist >= MIN_NODE_DISTANCE, a.name() + " and " + b.name() + " overlap (distance=" + dist + ")");
            }
        }

        // Collect all orthogonal polyline segments and verify strictly H/V + endpoints + no crossings or node cuts
        List<Edge> edges = new ArrayList<>();
        for (UpgradeTreeLayout.HubNode h : UpgradeTreeLayout.hubNodes()) {
            if (h.hub() == UpgradeDeviceHub.CONTROLLER) {
                continue;
            }
            int px =
                    h.parentAttribute() != null
                            ? UpgradeTreeLayout.nodeOf(h.parentAttribute()).x()
                            : UpgradeTreeLayout.hubOf(h.parentHub()).x();
            int py =
                    h.parentAttribute() != null
                            ? UpgradeTreeLayout.nodeOf(h.parentAttribute()).y()
                            : UpgradeTreeLayout.hubOf(h.parentHub()).y();
            verifyPolyline("HUB:" + h.hub(), h.path(), px, py, h.x(), h.y(), all, edges);
        }
        for (UpgradeTreeLayout.Node n : UpgradeTreeLayout.nodes()) {
            int px =
                    n.parentAttribute() != null
                            ? UpgradeTreeLayout.nodeOf(n.parentAttribute()).x()
                            : UpgradeTreeLayout.hubOf(n.parentHub()).x();
            int py =
                    n.parentAttribute() != null
                            ? UpgradeTreeLayout.nodeOf(n.parentAttribute()).y()
                            : UpgradeTreeLayout.hubOf(n.parentHub()).y();
            verifyPolyline("ATTR:" + n.attribute(), n.path(), px, py, n.x(), n.y(), all, edges);
        }
        for (int i = 0; i < edges.size(); i++) {
            Edge a = edges.get(i);
            for (int j = i + 1; j < edges.size(); j++) {
                Edge b = edges.get(j);
                if (sharesEndpoint(a, b)) {
                    continue;
                }
                check(!segmentsCross(a, b), "orthogonal segments cross: " + a.label() + " and " + b.label());
            }
        }
    }

    private static void verifyPolyline(
            String label,
            List<UpgradeTreeLayout.Point> path,
            int startX,
            int startY,
            int endX,
            int endY,
            List<PointNode> allNodes,
            List<Edge> edges) {
        check(path.size() >= 2, label + " has at least 2 waypoints");
        check(path.getFirst().x() == startX && path.getFirst().y() == startY, label + " starts at parent");
        check(path.getLast().x() == endX && path.getLast().y() == endY, label + " ends at target");
        for (int i = 0; i < path.size() - 1; i++) {
            var a = path.get(i);
            var b = path.get(i + 1);
            check(a.x() == b.x() || a.y() == b.y(), label + " segment " + i + " must be orthogonal");
            check(a.x() != b.x() || a.y() != b.y(), label + " segment " + i + " must be non-zero");
            edges.add(new Edge(label + "#" + i, a.x(), a.y(), b.x(), b.y()));
            int minX = Math.min(a.x(), b.x());
            int maxX = Math.max(a.x(), b.x());
            int minY = Math.min(a.y(), b.y());
            int maxY = Math.max(a.y(), b.y());
            for (PointNode pt : allNodes) {
                if ((pt.x() == startX && pt.y() == startY) || (pt.x() == endX && pt.y() == endY)) {
                    continue;
                }
                boolean inside =
                        pt.x() >= minX - 10 && pt.x() <= maxX + 10 && pt.y() >= minY - 10 && pt.y() <= maxY + 10;
                check(!inside, label + " segment " + i + " cuts through unrelated node " + pt.name());
            }
        }
    }

    private static boolean sharesEndpoint(Edge a, Edge b) {
        return (a.x1() == b.x1() && a.y1() == b.y1())
                || (a.x1() == b.x2() && a.y1() == b.y2())
                || (a.x2() == b.x1() && a.y2() == b.y1())
                || (a.x2() == b.x2() && a.y2() == b.y2());
    }

    private static boolean segmentsCross(Edge a, Edge b) {
        long d1 = cross(b.x2() - b.x1(), b.y2() - b.y1(), a.x1() - b.x1(), a.y1() - b.y1());
        long d2 = cross(b.x2() - b.x1(), b.y2() - b.y1(), a.x2() - b.x1(), a.y2() - b.y1());
        long d3 = cross(a.x2() - a.x1(), a.y2() - a.y1(), b.x1() - a.x1(), b.y1() - a.y1());
        long d4 = cross(a.x2() - a.x1(), a.y2() - a.y1(), b.x2() - a.x1(), b.y2() - a.y1());
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
    }

    private static long cross(long ax, long ay, long bx, long by) {
        return ax * by - ay * bx;
    }

    private static void deviceHubGatingRules() {
        List<Integer> zeroCounts = new ArrayList<>(Collections.nCopies(UpgradeDeviceHub.COUNT, 0));
        zeroCounts.set(UpgradeDeviceHub.CONTROLLER.ordinal(), 1);
        check(
                UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.ENERGY_CAPACITY, zeroCounts)
                        && UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.ENERGY_EFFICIENCY, zeroCounts),
                "controller core upgrades stay unlocked with only a controller");
        check(
                !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.SYNTHESIS_SPEED, zeroCounts)
                        && !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.CONDENSER_SPEED, zeroCounts)
                        && !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.XP_STORAGE_CAPACITY, zeroCounts)
                        && !UpgradeDeviceHub.isAttributeUnlocked(
                                DevelopmentAttribute.SOURCE_STORAGE_CAPACITY, zeroCounts)
                        && !UpgradeDeviceHub.isAttributeUnlocked(
                                DevelopmentAttribute.SOUL_STORAGE_CAPACITY, zeroCounts),
                "device upgrades stay locked until their block is connected");

        // XP does NOT unlock Source or Soul
        List<Integer> xpOnly = new ArrayList<>(zeroCounts);
        xpOnly.set(UpgradeDeviceHub.XP_OBELISK.ordinal(), 2);
        check(
                UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.XP_STORAGE_CAPACITY, xpOnly)
                        && UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, xpOnly)
                        && !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.SOURCE_STORAGE_CAPACITY, xpOnly)
                        && !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.SOUL_STORAGE_CAPACITY, xpOnly),
                "XP obelisk unlocks only XP upgrades, not Source or Soul");

        // Bulk storage unlocks shared storage energy discount
        List<Integer> bulkOnly = new ArrayList<>(zeroCounts);
        bulkOnly.set(UpgradeDeviceHub.BULK_STORAGE.ordinal(), 1);
        check(
                UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.STORAGE_SLOTS, bulkOnly)
                        && UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.DRAWER_EFFICIENCY, bulkOnly)
                        && !UpgradeDeviceHub.isAttributeUnlocked(DevelopmentAttribute.DRAWER_CAPACITY, bulkOnly),
                "bulk storage unlocks bulk upgrades and shared storage energy reduction");
    }

    private static void coordinateTransformsAndResponsiveLayout() {
        check(UpgradeTreeLayout.isCoreAtWorld(0, 0), "core hit test succeeds at (0,0)");
        check(!UpgradeTreeLayout.isCoreAtWorld(30, 0), "core hit test misses outside frame");
        for (UpgradeTreeLayout.HubNode hub : UpgradeTreeLayout.hubNodes()) {
            check(UpgradeTreeLayout.hubAtWorld(hub.x(), hub.y()) == hub, "hub hits at center: " + hub.hub());
        }
        for (UpgradeTreeLayout.Node node : UpgradeTreeLayout.nodes()) {
            check(
                    UpgradeTreeLayout.nodeAtWorld(node.x(), node.y()) == node,
                    "node hits at center: " + node.attribute());
            double sx = UpgradeTreeLayout.worldToScreenX(node.x(), 40.0, 0.75f, 10, 500);
            double sy = UpgradeTreeLayout.worldToScreenY(node.y(), -25.0, 0.75f, 48, 300);
            double wx = UpgradeTreeLayout.screenToWorldX(sx, 40.0, 0.75f, 10, 500);
            double wy = UpgradeTreeLayout.screenToWorldY(sy, -25.0, 0.75f, 48, 300);
            check(
                    Math.abs(wx - node.x()) < 1e-6 && Math.abs(wy - node.y()) < 1e-6,
                    "world<->screen transform round-trips for " + node.attribute());
        }
        check(
                UpgradeTreeLayout.clampZoom(0.1f) == UpgradeTreeLayout.MIN_ZOOM
                        && UpgradeTreeLayout.clampZoom(5.0f) == UpgradeTreeLayout.MAX_ZOOM,
                "zoom clamps within bounds");

        // Verify responsive sizing on compact, desktop, and ultrawide screens
        int smallW = ControllerLayout.windowWidth(426, false);
        int smallH = ControllerLayout.windowHeight(240);
        int bigW = ControllerLayout.windowWidth(960, false);
        int bigH = ControllerLayout.windowHeight(540);
        int wirelessW = ControllerLayout.windowWidth(640, true);
        check(smallW == ControllerLayout.MIN_WIDTH && smallH == ControllerLayout.MIN_HEIGHT, "small screen baseline");
        check(
                bigW == ControllerLayout.MAX_WIDTH && bigH == ControllerLayout.MAX_HEIGHT,
                "large screen expands up to max");
        check(wirelessW <= 640 - 46, "wireless screen reserves space for right-side mode tabs");
        for (int h : new int[] {smallH, 360, bigH}) {
            check(
                    ControllerLayout.COST_Y + ControllerLayout.costViewHeight(h) <= ControllerLayout.buttonY(h),
                    "cost list clears purchase button at height " + h);
            int rows = ControllerLayout.visibleCostRows(h);
            check(
                    rows >= ControllerLayout.MAX_COST_ROWS && rows <= ControllerLayout.MAX_RESPONSIVE_COST_ROWS,
                    "visible cost rows within 4..6 at height " + h);
        }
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
