package io.github.c_like_900.simpleresourcenetwork.topology;

import net.minecraft.core.BlockPos;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure unit regression suite for {@link NetworkTopologyCompression} corridor collapsing and segment capping. */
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

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            throw new AssertionError("NetworkTopologyCompressionTest: " + msg);
        }
    }
}
