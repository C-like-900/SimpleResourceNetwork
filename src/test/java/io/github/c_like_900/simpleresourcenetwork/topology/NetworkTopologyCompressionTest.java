package io.github.c_like_900.simpleresourcenetwork.topology;

import io.github.c_like_900.simpleresourcenetwork.topology.client.Topology3DRenderState;
import io.github.c_like_900.simpleresourcenetwork.topology.client.Topology3DRenderer;
import io.github.c_like_900.simpleresourcenetwork.topology.client.Topology3DScene;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure unit regression suite for {@link NetworkTopologyCompression} corridor collapsing, segment capping, and GPU 3D
 * topology projection / Z-depth safety / ray-AABB picking / FBO cache key math.
 */
public final class NetworkTopologyCompressionTest {
    private static int checks;

    private NetworkTopologyCompressionTest() {}

    public static void main(String[] args) {
        testStraightCorridorCollapsesToOneSegment();
        testLBendPreservesCorner();
        testTJunctionPreservesBranchVertex();
        testVerticalElevatorAndDirectAdjacency();
        testCraftingCableSeparateLayer();
        testMaxSegmentsCapEnforced();
        testZSquashKeepsHugeBasesInsideClipRange();
        test3DRayPickAnd2DTopDownStackOrdering();
        testFboRenderKeyCachingEquality();
        System.out.println("NetworkTopologyCompression: " + checks + " checks passed");
    }

    private static void testStraightCorridorCollapsesToOneSegment() {
        Set<BlockPos> devices = Set.of(new BlockPos(0, 64, 0), new BlockPos(21, 64, 0));
        Set<BlockPos> cables = new LinkedHashSet<>();
        for (int x = 1; x <= 20; x++) {
            cables.add(new BlockPos(x, 64, 0));
        }
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, cables, Set.of(), 100);
        check(segs.size() == 1, "20-block straight cable collapses into exactly 1 segment (got " + segs.size() + ")");
        check(
                segs.getFirst().from().equals(new BlockPos(0, 64, 0))
                        && segs.getFirst().to().equals(new BlockPos(21, 64, 0))
                        && segs.getFirst().kind() == NetworkTopologySnapshot.EDGE_CABLE,
                "collapsed straight segment connects both device endpoints");
    }

    private static void testLBendPreservesCorner() {
        Set<BlockPos> devices = Set.of(new BlockPos(0, 64, 0), new BlockPos(5, 64, 5));
        Set<BlockPos> cables = new LinkedHashSet<>();
        for (int x = 1; x <= 5; x++) {
            cables.add(new BlockPos(x, 64, 0));
        }
        for (int z = 1; z <= 4; z++) {
            cables.add(new BlockPos(5, 64, z));
        }
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, cables, Set.of(), 100);
        check(segs.size() == 2, "L-bend cable corridor collapses into exactly 2 segments (got " + segs.size() + ")");
        boolean hasCorner =
                segs.stream()
                        .allMatch(
                                s -> s.from().equals(new BlockPos(5, 64, 0)) || s.to().equals(new BlockPos(5, 64, 0)));
        check(hasCorner, "both segments of L-bend meet at exact corner (5,64,0)");
    }

    private static void testTJunctionPreservesBranchVertex() {
        Set<BlockPos> devices = Set.of(new BlockPos(0, 64, 0), new BlockPos(10, 64, 0), new BlockPos(5, 64, 6));
        Set<BlockPos> cables = new LinkedHashSet<>();
        for (int x = 1; x <= 9; x++) {
            cables.add(new BlockPos(x, 64, 0));
        }
        for (int z = 1; z <= 5; z++) {
            cables.add(new BlockPos(5, 64, z));
        }
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, cables, Set.of(), 100);
        check(segs.size() == 3, "T-junction collapses into exactly 3 segments (got " + segs.size() + ")");
    }

    private static void testVerticalElevatorAndDirectAdjacency() {
        Set<BlockPos> devices = Set.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0), new BlockPos(0, 70, 0));
        Set<BlockPos> cables = new LinkedHashSet<>();
        for (int y = 65; y <= 69; y++) {
            cables.add(new BlockPos(0, y, 0));
        }
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, cables, Set.of(), 100);
        check(
                segs.size() == 2,
                "vertical shaft + direct neighbor produce exactly 2 segments (got " + segs.size() + ")");
    }

    private static void testCraftingCableSeparateLayer() {
        Set<BlockPos> devices = Set.of(new BlockPos(0, 64, 0), new BlockPos(4, 64, 0));
        Set<BlockPos> craftCables = Set.of(new BlockPos(1, 64, 0), new BlockPos(2, 64, 0), new BlockPos(3, 64, 0));
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, Set.of(), craftCables, 100);
        check(segs.size() == 1, "crafting cable corridor collapses cleanly to 1 segment");
        check(
                segs.getFirst().kind() == NetworkTopologySnapshot.EDGE_CRAFTING_CABLE,
                "crafting cable segment preserves EDGE_CRAFTING_CABLE kind");
    }

    private static void testMaxSegmentsCapEnforced() {
        Set<BlockPos> devices = new LinkedHashSet<>();
        for (int x = 0; x < 30; x++) {
            devices.add(new BlockPos(x, 64, 0));
        }
        List<NetworkTopologyCompression.Segment> segs =
                NetworkTopologyCompression.compress(devices, Set.of(), Set.of(), 5);
        check(segs.size() == 5, "maxSegments hard cap is strictly respected");
    }

    private static void testZSquashKeepsHugeBasesInsideClipRange() {
        float smallSquash = Topology3DRenderer.computeZSquash(18.0f, 10.0f);
        check(smallSquash == 1.0f, "small scenes keep full 1.0 Z depth precision (got " + smallSquash + ")");

        float hugeSquash = Topology3DRenderer.computeZSquash(192.0f, 500.0f);
        float maxClipZ = 192.0f * (500.0f + 4.0f) * hugeSquash;
        check(
                hugeSquash > 0.0f && hugeSquash < 1.0f && maxClipZ <= 451.0f,
                "500-block base at 4K zoom stays strictly inside ±450 clip Z (got " + maxClipZ + ")");
    }

    private static void test3DRayPickAnd2DTopDownStackOrdering() {
        var bottomNode =
                new NetworkTopologySnapshot.TopologyNode(
                        1,
                        "minecraft:overworld",
                        new BlockPos(0, 64, 0),
                        "simple_resource_network:controller",
                        "Контроллер",
                        NetworkTopologySnapshot.CAT_CORE,
                        5,
                        NetworkTopologySnapshot.STATUS_OK,
                        "ok",
                        (byte) 7);
        var topNode =
                new NetworkTopologySnapshot.TopologyNode(
                        2,
                        "minecraft:overworld",
                        new BlockPos(0, 66, 0),
                        "simple_resource_network:energy_cell",
                        "Энергоячейка",
                        NetworkTopologySnapshot.CAT_STORAGE,
                        2,
                        NetworkTopologySnapshot.STATUS_OK,
                        "ok",
                        (byte) 7);
        var sideNode =
                new NetworkTopologySnapshot.TopologyNode(
                        3,
                        "minecraft:overworld",
                        new BlockPos(4, 64, 0),
                        "simple_resource_network:crafter",
                        "Поставщик",
                        NetworkTopologySnapshot.CAT_CRAFTING,
                        10,
                        NetworkTopologySnapshot.STATUS_OK,
                        "ok",
                        (byte) 7);

        var rb1 = new Topology3DScene.RenderBlock(bottomNode, null, 0xFF4BE5FF, false);
        var rb2 = new Topology3DScene.RenderBlock(topNode, null, 0xFF56E394, false);
        var rb3 = new Topology3DScene.RenderBlock(sideNode, null, 0xFFF2C84B, false);
        var scene =
                new Topology3DScene(
                        1L,
                        List.of(rb1, rb2, rb3),
                        List.of(),
                        Map.of(1, rb1, 2, rb2, 3, rb3),
                        2.5,
                        65.5,
                        0.5,
                        6.0f,
                        0,
                        4,
                        64,
                        66,
                        0,
                        0,
                        10);

        // 1. 3D isometric pick on sideNode center hits sideNode exactly
        Vec3 proj3D =
                Topology3DRenderer.projectToScreen(
                        new Vec3(4.5, 64.5, 0.5), scene, -38.0f, 30.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        var hit3D =
                Topology3DRenderer.pickBlock(
                        proj3D.x, proj3D.y, scene, -38.0f, 30.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        check(hit3D != null && hit3D.node().id() == 3, "3D isometric ray-pick hits exact target block");

        // 2. 2D Top-Down pick (pitch=90, yaw=0) on stacked column returns topNode (Y=66) BEFORE bottomNode (Y=64)
        Vec3 proj2D =
                Topology3DRenderer.projectToScreen(
                        new Vec3(0.5, 66.5, 0.5), scene, 0.0f, 90.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        var stackHits =
                Topology3DRenderer.pickAllBlocksOnRay(
                        proj2D.x, proj2D.y, scene, 0.0f, 90.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        check(
                stackHits.size() == 2 && stackHits.get(0).node().id() == 2 && stackHits.get(1).node().id() == 1,
                "2D top-down ray-pick orders vertically stacked blocks strictly top-to-bottom");

        // 3. Verify 2D top-down North (-Z) projects ABOVE South (+Z) (standard Minecraft map orientation)
        Vec3 north =
                Topology3DRenderer.projectToScreen(
                        new Vec3(0.5, 64.5, -3.5), scene, 0.0f, 90.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        Vec3 south =
                Topology3DRenderer.projectToScreen(
                        new Vec3(0.5, 64.5, 3.5), scene, 0.0f, 90.0f, 0.0f, 0.0f, 20.0f, 0, 0, 400, 300);
        check(north.y < south.y, "2D top-down view orients North (-Z) upward and South (+Z) downward");
    }

    private static void testFboRenderKeyCachingEquality() {
        var k1 = new Topology3DRenderState.RenderKey(5L, -3800, 3000, 0, 0, 1800, 1, -1, false, false, 400, 300);
        var k2 = new Topology3DRenderState.RenderKey(5L, -3800, 3000, 0, 0, 1800, 1, -1, false, false, 400, 300);
        var k3 = new Topology3DRenderState.RenderKey(6L, -3800, 3000, 0, 0, 1800, 1, -1, false, false, 400, 300);
        check(k1.equals(k2) && k1.hashCode() == k2.hashCode(), "identical RenderKeys match for zero-cost FBO blit");
        check(!k1.equals(k3), "changed sceneVersion invalidates cached FBO texture");
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("NetworkTopologyCompressionTest: " + msg);
        }
    }
}
