package io.github.c_like_900.simpleresourcenetwork.topology;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure graph corridor compressor: collapses arbitrary-length straight runs of network cables into single architectural
 * CAD conduit segments while preserving every bend, T-junction, and direct device-to-device contact. Runs in O(V) with
 * zero Minecraft world dependencies so it is both instant and unit-testable.
 */
public final class NetworkTopologyCompression {
    private static final Direction[] DIRECTIONS = Direction.values();

    public record Segment(BlockPos from, BlockPos to, byte kind) {}

    private NetworkTopologyCompression() {}

    /**
     * Compresses physical conduit voxels on a single dimension into minimal straight segments.
     *
     * @param devicePositions functional network device positions on this dimension
     * @param cablePositions regular network cable positions on this dimension
     * @param craftingCablePositions crafting cable positions on this dimension
     * @param maxSegments upper bound on returned segments
     */
    public static List<Segment> compress(
            Set<BlockPos> devicePositions,
            Set<BlockPos> cablePositions,
            Set<BlockPos> craftingCablePositions,
            int maxSegments) {
        List<Segment> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // 1. Regular network cables + direct device-to-device adjacency
        compressLayer(devicePositions, cablePositions, NetworkTopologySnapshot.EDGE_CABLE, out, seen, maxSegments);

        // 2. Crafting cables (connecting Crafters & Pattern Storages)
        if (!craftingCablePositions.isEmpty() && out.size() < maxSegments) {
            compressLayer(
                    devicePositions,
                    craftingCablePositions,
                    NetworkTopologySnapshot.EDGE_CRAFTING_CABLE,
                    out,
                    seen,
                    maxSegments);
        }

        return List.copyOf(out);
    }

    private static void compressLayer(
            Set<BlockPos> devicePositions,
            Set<BlockPos> cablePositions,
            byte edgeKind,
            List<Segment> out,
            Set<String> seen,
            int maxSegments) {
        // Vertices in this conduit layer = cables + devices (for regular layer, also direct device-to-device edges)
        Set<BlockPos> layerNodes = new LinkedHashSet<>(cablePositions);
        boolean includeDirectDeviceLinks = edgeKind == NetworkTopologySnapshot.EDGE_CABLE;
        if (includeDirectDeviceLinks) {
            layerNodes.addAll(devicePositions);
        } else {
            // Only devices physically touching a crafting cable belong to the crafting-cable layer
            for (BlockPos cable : cablePositions) {
                for (Direction d : DIRECTIONS) {
                    BlockPos neighbor = cable.relative(d);
                    if (devicePositions.contains(neighbor)) {
                        layerNodes.add(neighbor);
                    }
                }
            }
        }

        // Anchor vertices = every device OR any cable that is an endpoint, corner bend, or T/cross junction
        Set<BlockPos> anchors = new HashSet<>();
        for (BlockPos pos : layerNodes) {
            if (devicePositions.contains(pos) || isCableAnchor(pos, layerNodes)) {
                anchors.add(pos);
            }
        }

        // Trace straight axis-aligned corridors starting from every anchor along each outgoing neighbor
        for (BlockPos start : anchors) {
            if (out.size() >= maxSegments) {
                return;
            }
            for (Direction dir : DIRECTIONS) {
                if (out.size() >= maxSegments) {
                    return;
                }
                BlockPos next = start.relative(dir);
                if (!layerNodes.contains(next)) {
                    continue;
                }
                if (!includeDirectDeviceLinks && devicePositions.contains(start) && devicePositions.contains(next)) {
                    continue;
                }
                // Walk straight along 'dir' through collinear degree-2 non-anchor cables until the next anchor
                BlockPos cur = next;
                int guard = 0;
                while (!anchors.contains(cur) && guard++ < 4096) {
                    BlockPos forward = cur.relative(dir);
                    if (!layerNodes.contains(forward)) {
                        break;
                    }
                    cur = forward;
                }
                addUniqueSegment(start, cur, edgeKind, out, seen);
            }
        }
    }

    private static boolean isCableAnchor(BlockPos pos, Set<BlockPos> layerNodes) {
        int degree = 0;
        Direction first = null;
        Direction second = null;
        for (Direction d : DIRECTIONS) {
            if (layerNodes.contains(pos.relative(d))) {
                degree++;
                if (degree == 1) {
                    first = d;
                } else if (degree == 2) {
                    second = d;
                } else {
                    return true; // T-junction or 4..6-way crossing
                }
            }
        }
        if (degree != 2) {
            return true; // Dead-end or isolated cable
        }
        // Corner bend if the 2 neighbors are NOT opposite along the same axis
        return first.getOpposite() != second;
    }

    private static void addUniqueSegment(BlockPos a, BlockPos b, byte kind, List<Segment> out, Set<String> seen) {
        if (a.equals(b)) {
            return;
        }
        BlockPos lo = comparePos(a, b) <= 0 ? a : b;
        BlockPos hi = lo == a ? b : a;
        String key = kind + "|" + lo.asLong() + "|" + hi.asLong();
        if (seen.add(key)) {
            out.add(new Segment(lo.immutable(), hi.immutable(), kind));
        }
    }

    private static int comparePos(BlockPos a, BlockPos b) {
        int c = Integer.compare(a.getX(), b.getX());
        if (c != 0) {
            return c;
        }
        c = Integer.compare(a.getY(), b.getY());
        if (c != 0) {
            return c;
        }
        return Integer.compare(a.getZ(), b.getZ());
    }
}
