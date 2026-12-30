package io.github.c_like_900.simpleresourcenetwork.topology.client;

import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Immutable, pre-resolved 3D block &amp; conduit scene built once whenever the topology snapshot, dimension, filter, or
 * optional height cutoff changes. Avoids all per-frame block-state lookups, allocations, and sorting during rendering.
 */
public final class Topology3DScene {
    private static final AtomicLong GLOBAL_VERSION = new AtomicLong(1L);

    public record RenderBlock(
            NetworkTopologySnapshot.TopologyNode node, BlockState state, int accentColor, boolean dimmed) {}

    public record RenderConduit(BlockPos from, BlockPos to, byte kind) {}

    public static final Topology3DScene EMPTY =
            new Topology3DScene(0L, List.of(), List.of(), Map.of(), 0.5, 0.5, 0.5, 4.0f, 0, 0, 0, 0, 0, 0, 0);

    public static long nextGlobalVersion() {
        return GLOBAL_VERSION.incrementAndGet();
    }

    private final long version;
    private final List<RenderBlock> blocks;
    private final List<RenderConduit> conduits;
    private final Map<Integer, RenderBlock> blocksById;
    private final double centerX;
    private final double centerY;
    private final double centerZ;
    private final float maxRadius;
    private final int minX;
    private final int maxX;
    private final int minY;
    private final int maxY;
    private final int minZ;
    private final int maxZ;
    private final int maxEnergyFe;

    public Topology3DScene(
            long version,
            List<RenderBlock> blocks,
            List<RenderConduit> conduits,
            Map<Integer, RenderBlock> blocksById,
            double centerX,
            double centerY,
            double centerZ,
            float maxRadius,
            int minX,
            int maxX,
            int minY,
            int maxY,
            int minZ,
            int maxZ,
            int maxEnergyFe) {
        this.version = version;
        this.blocks = List.copyOf(blocks);
        this.conduits = List.copyOf(conduits);
        this.blocksById = Map.copyOf(blocksById);
        this.centerX = centerX;
        this.centerY = centerY;
        this.centerZ = centerZ;
        this.maxRadius = Math.max(2.0f, maxRadius);
        this.minX = minX;
        this.maxX = maxX;
        this.minY = minY;
        this.maxY = maxY;
        this.minZ = minZ;
        this.maxZ = maxZ;
        this.maxEnergyFe = Math.max(2, maxEnergyFe);
    }

    public static Topology3DScene build(
            @Nullable NetworkTopologySnapshot snapshot,
            String activeDim,
            int filterMode,
            int maxCutY,
            @Nullable Level clientLevel,
            long version) {
        if (snapshot == null || activeDim == null || activeDim.isEmpty()) {
            return EMPTY;
        }
        boolean sameDimLoaded =
                clientLevel != null && activeDim.equals(clientLevel.dimension().identifier().toString());

        int maxEnergy = 2;
        for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
            if (n.dimension().equals(activeDim) && n.energyPerTick() > maxEnergy) {
                maxEnergy = n.energyPerTick();
            }
        }

        List<RenderBlock> renderBlocks = new ArrayList<>();
        Map<Integer, RenderBlock> byId = new HashMap<>();
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (NetworkTopologySnapshot.TopologyNode n : snapshot.nodes()) {
            if (!n.dimension().equals(activeDim)) {
                continue;
            }
            if (maxCutY != Integer.MAX_VALUE && n.pos().getY() > maxCutY) {
                continue;
            }
            if (!matchesFilter(n, filterMode)) {
                continue;
            }
            BlockState state = resolveBlockState(n, sameDimLoaded ? clientLevel : null);
            int accent =
                    filterMode == NetworkTopologyScreen.FILTER_HEATMAP
                            ? heatColor(n.energyPerTick(), maxEnergy)
                            : filterMode == NetworkTopologyScreen.FILTER_PROBLEMS
                                    ? NetworkTopologySnapshot.statusColor(n.status())
                                    : NetworkTopologySnapshot.categoryColor(n.category());
            RenderBlock rb = new RenderBlock(n, state, accent, false);
            renderBlocks.add(rb);
            byId.put(n.id(), rb);

            BlockPos p = n.pos();
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minY = Math.min(minY, p.getY());
            maxY = Math.max(maxY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
        }

        List<RenderConduit> conduits = new ArrayList<>();
        for (NetworkTopologySnapshot.TopologySegment seg : snapshot.segments()) {
            if (!seg.dimension().equals(activeDim)) {
                continue;
            }
            if (maxCutY != Integer.MAX_VALUE && (seg.from().getY() > maxCutY || seg.to().getY() > maxCutY)) {
                continue;
            }
            conduits.add(new RenderConduit(seg.from(), seg.to(), seg.kind()));
            minX = Math.min(minX, Math.min(seg.from().getX(), seg.to().getX()));
            maxX = Math.max(maxX, Math.max(seg.from().getX(), seg.to().getX()));
            minY = Math.min(minY, Math.min(seg.from().getY(), seg.to().getY()));
            maxY = Math.max(maxY, Math.max(seg.from().getY(), seg.to().getY()));
            minZ = Math.min(minZ, Math.min(seg.from().getZ(), seg.to().getZ()));
            maxZ = Math.max(maxZ, Math.max(seg.from().getZ(), seg.to().getZ()));
        }

        if (minX == Integer.MAX_VALUE) {
            BlockPos cp = snapshot.controllerPos();
            minX = maxX = cp.getX();
            minY = maxY = cp.getY();
            minZ = maxZ = cp.getZ();
        }

        double cx = (minX + maxX + 1) * 0.5;
        double cy = (minY + maxY + 1) * 0.5;
        double cz = (minZ + maxZ + 1) * 0.5;
        double dx = (maxX - minX + 1) * 0.5 + 2.0;
        double dy = (maxY - minY + 1) * 0.5 + 2.0;
        double dz = (maxZ - minZ + 1) * 0.5 + 2.0;
        float radius = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        return new Topology3DScene(
                version,
                renderBlocks,
                conduits,
                byId,
                cx,
                cy,
                cz,
                radius,
                minX,
                maxX,
                minY,
                maxY,
                minZ,
                maxZ,
                maxEnergy);
    }

    private static BlockState resolveBlockState(
            NetworkTopologySnapshot.TopologyNode node, @Nullable Level loadedLevel) {
        Identifier id = Identifier.tryParse(node.blockId());
        Block targetBlock = id != null ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.AIR;
        if (loadedLevel != null && loadedLevel.isLoaded(node.pos())) {
            BlockState live = loadedLevel.getBlockState(node.pos());
            if (!live.isAir() && (targetBlock == Blocks.AIR || live.getBlock() == targetBlock)) {
                return live;
            }
        }
        if (targetBlock == null || targetBlock == Blocks.AIR) {
            return Blocks.IRON_BLOCK.defaultBlockState();
        }
        BlockState state = targetBlock.defaultBlockState();
        int facingIdx = node.facing3DDataValue();
        if (facingIdx < 6) {
            Direction dir = Direction.from3DDataValue(facingIdx);
            if (state.hasProperty(BlockStateProperties.FACING)) {
                state = state.setValue(BlockStateProperties.FACING, dir);
            } else if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && dir.getAxis().isHorizontal()) {
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, dir);
            }
        }
        if (node.isLitVisual()) {
            if (state.hasProperty(BlockStateProperties.LIT)) {
                state = state.setValue(BlockStateProperties.LIT, true);
            }
            if (state.hasProperty(BlockStateProperties.POWERED)) {
                state = state.setValue(BlockStateProperties.POWERED, true);
            }
        }
        return state;
    }

    public static boolean matchesFilter(NetworkTopologySnapshot.TopologyNode n, int filterMode) {
        return switch (filterMode) {
            case NetworkTopologyScreen.FILTER_STORAGE -> n.category() == NetworkTopologySnapshot.CAT_STORAGE;
            case NetworkTopologyScreen.FILTER_CRAFTING -> n.category() == NetworkTopologySnapshot.CAT_CRAFTING;
            case NetworkTopologyScreen.FILTER_BUS -> n.category() == NetworkTopologySnapshot.CAT_BUS;
            case NetworkTopologyScreen.FILTER_MACHINE -> n.category() == NetworkTopologySnapshot.CAT_MACHINE;
            case NetworkTopologyScreen.FILTER_PROBLEMS ->
                    n.status() == NetworkTopologySnapshot.STATUS_WARNING
                            || n.status() == NetworkTopologySnapshot.STATUS_ERROR;
            default -> true;
        };
    }

    public static int heatColor(int fe, int maxFe) {
        float ratio = maxFe <= 0 ? 0f : Math.clamp(fe / (float) maxFe, 0f, 1f);
        if (ratio < 0.35f) {
            return 0xFF56E394;
        }
        if (ratio < 0.70f) {
            return 0xFFF2C84B;
        }
        return 0xFFFF5A52;
    }

    public long version() {
        return version;
    }

    public List<RenderBlock> blocks() {
        return blocks;
    }

    public List<RenderConduit> conduits() {
        return conduits;
    }

    public @Nullable RenderBlock blockById(int id) {
        return blocksById.get(id);
    }

    public double centerX() {
        return centerX;
    }

    public double centerY() {
        return centerY;
    }

    public double centerZ() {
        return centerZ;
    }

    public float maxRadius() {
        return maxRadius;
    }

    public int minX() {
        return minX;
    }

    public int maxX() {
        return maxX;
    }

    public int minY() {
        return minY;
    }

    public int maxY() {
        return maxY;
    }

    public int minZ() {
        return minZ;
    }

    public int maxZ() {
        return maxZ;
    }

    public int maxEnergyFe() {
        return maxEnergyFe;
    }
}
