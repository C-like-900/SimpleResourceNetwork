package io.github.c_like_900.simpleresourcenetwork.autocraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure, unit-testable 3-tier dependency graph layout for an active autocraft job: Tier 0 (root requested product) -&gt;
 * Tier 1 (intermediate sub-crafts) -&gt; Tier 2 (consumed base resources).
 */
public final class AutocraftTreeLayout {
    public static final int TIER_ROOT = 0;
    public static final int TIER_SUBCRAFT = 1;
    public static final int TIER_RESOURCE = 2;

    public static final int NODE_W = 54;
    public static final int NODE_H = 30;
    private static final int H_GAP = 10;
    private static final int V_GAP = 26;

    public record NodeInput(int id, int tier, int status) {}

    public record PlacedNode(int id, int tier, int status, int x, int y, int w, int h) {
        public int centerX() {
            return x + w / 2;
        }

        public int topY() {
            return y;
        }

        public int bottomY() {
            return y + h;
        }
    }

    public record Edge(int parentIndex, int childIndex) {}

    public record Graph(List<PlacedNode> nodes, List<Edge> edges, int minX, int maxX, int minY, int maxY) {
        public int width() {
            return Math.max(NODE_W, maxX - minX);
        }

        public int height() {
            return Math.max(NODE_H, maxY - minY);
        }
    }

    private AutocraftTreeLayout() {}

    public static Graph compute(List<NodeInput> roots, List<NodeInput> subCrafts, List<NodeInput> resources) {
        List<PlacedNode> placed = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();

        int yCursor = 0;
        int rootStart = placed.size();
        placeTierRow(roots, TIER_ROOT, yCursor, placed);
        int rootCount = placed.size() - rootStart;

        int subStart = placed.size();
        if (!subCrafts.isEmpty()) {
            yCursor += NODE_H + V_GAP;
            placeTierRow(subCrafts, TIER_SUBCRAFT, yCursor, placed);
        }
        int subCount = placed.size() - subStart;

        int resStart = placed.size();
        if (!resources.isEmpty()) {
            yCursor += NODE_H + V_GAP;
            placeTierRow(resources, TIER_RESOURCE, yCursor, placed);
        }
        int resCount = placed.size() - resStart;

        // Connect root(s) -> sub-crafts (or directly to resources if no sub-crafts)
        if (rootCount > 0 && subCount > 0) {
            for (int i = 0; i < subCount; i++) {
                edges.add(new Edge(rootStart, subStart + i));
            }
        }
        if (resCount > 0) {
            if (subCount > 0) {
                for (int i = 0; i < resCount; i++) {
                    int parentIdx = subStart + Math.min(subCount - 1, (i * subCount) / Math.max(1, resCount));
                    edges.add(new Edge(parentIdx, resStart + i));
                }
            } else if (rootCount > 0) {
                for (int i = 0; i < resCount; i++) {
                    edges.add(new Edge(rootStart, resStart + i));
                }
            }
        }

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (PlacedNode n : placed) {
            minX = Math.min(minX, n.x());
            maxX = Math.max(maxX, n.x() + n.w());
            minY = Math.min(minY, n.y());
            maxY = Math.max(maxY, n.y() + n.h());
        }
        if (placed.isEmpty()) {
            minX = 0;
            maxX = NODE_W;
            minY = 0;
            maxY = NODE_H;
        }
        return new Graph(List.copyOf(placed), List.copyOf(edges), minX, maxX, minY, maxY);
    }

    private static void placeTierRow(List<NodeInput> inputs, int tier, int y, List<PlacedNode> out) {
        if (inputs.isEmpty()) {
            return;
        }
        int n = inputs.size();
        int totalW = n * NODE_W + (n - 1) * H_GAP;
        int startX = -totalW / 2;
        for (int i = 0; i < n; i++) {
            NodeInput in = inputs.get(i);
            int nx = startX + i * (NODE_W + H_GAP);
            out.add(new PlacedNode(in.id(), tier, in.status(), nx, y, NODE_W, NODE_H));
        }
    }
}
