package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parsed immutable representation of a `.nbt` schematic (vanilla / Create compatible), including 3D-tiled world build
 * plan expansion with overlap deduplication and two-pass placement ordering.
 */
public final class SchematicContent {
    public enum BuildOrder {
        LAYER_BY_LAYER("layers", "По слоям"),
        TILE_BY_TILE("tiles", "По модулям");

        private final String key;
        private final String label;

        BuildOrder(String key, String label) {
            this.key = key;
            this.label = label;
        }

        public String key() {
            return key;
        }

        public String label() {
            return label;
        }

        public BuildOrder next() {
            return this == LAYER_BY_LAYER ? TILE_BY_TILE : LAYER_BY_LAYER;
        }

        public static BuildOrder byKey(String key) {
            for (BuildOrder v : values()) {
                if (v.key.equalsIgnoreCase(key)) {
                    return v;
                }
            }
            return LAYER_BY_LAYER;
        }
    }

    public record BlockEntry(int x, int y, int z, int paletteIndex, @Nullable CompoundTag safeNbt) {}

    public record PlacedBlock(
            BlockPos worldPos,
            BlockState state,
            @Nullable CompoundTag safeNbt,
            ItemStack requiredItem,
            int pass,
            int tileOrder) {}

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final List<BlockState> palette;
    private final List<BlockEntry> blocks;
    private final byte[] compressedNbt;
    private final String sha256;
    private final int buildableBlockCount;

    public SchematicContent(
            int sizeX,
            int sizeY,
            int sizeZ,
            List<BlockState> palette,
            List<BlockEntry> blocks,
            byte[] compressedNbt,
            String sha256) {
        this.sizeX = Math.max(1, sizeX);
        this.sizeY = Math.max(1, sizeY);
        this.sizeZ = Math.max(1, sizeZ);
        this.palette = List.copyOf(palette);
        this.blocks = List.copyOf(blocks);
        this.compressedNbt = compressedNbt.clone();
        this.sha256 = sha256;
        int buildable = 0;
        for (BlockEntry entry : this.blocks) {
            BlockState state = stateAt(entry.paletteIndex());
            if (SchematicMaterialMapper.isBuildable(state)) {
                buildable++;
            }
        }
        this.buildableBlockCount = buildable;
    }

    public int sizeX() {
        return sizeX;
    }

    public int sizeY() {
        return sizeY;
    }

    public int sizeZ() {
        return sizeZ;
    }

    public List<BlockState> palette() {
        return palette;
    }

    public List<BlockEntry> blocks() {
        return blocks;
    }

    public byte[] compressedNbt() {
        return compressedNbt.clone();
    }

    public String sha256() {
        return sha256;
    }

    public int buildableBlockCount() {
        return buildableBlockCount;
    }

    public BlockState stateAt(int paletteIndex) {
        if (paletteIndex < 0 || paletteIndex >= palette.size()) {
            return Blocks.AIR.defaultBlockState();
        }
        return palette.get(paletteIndex);
    }

    /**
     * Expands this schematic across all configured 3D tiles, deduplicating any overlapping world coordinates (e.g. when
     * gap = -1 shares corner pillars) and sorting in deterministic two-pass build order.
     */
    public List<PlacedBlock> buildPlan(BlockPos anchor, BlueprintTransform transform, BuildOrder order) {
        BlueprintTransform t = transform == null ? BlueprintTransform.IDENTITY : transform;
        Map<BlockPos, PlacedBlock> deduped = new LinkedHashMap<>();
        int tileOrder = 0;
        for (int ty = -t.repeatNegY(); ty <= t.repeatPosY(); ty++) {
            for (int tz = -t.repeatNegZ(); tz <= t.repeatPosZ(); tz++) {
                for (int tx = -t.repeatNegX(); tx <= t.repeatPosX(); tx++) {
                    int currentTile = tileOrder++;
                    for (BlockEntry entry : blocks) {
                        BlockState rawState = stateAt(entry.paletteIndex());
                        if (!SchematicMaterialMapper.isBuildable(rawState)) {
                            continue;
                        }
                        BlockState transformed =
                                SchematicMaterialMapper.sanitizeForPlacement(t.transformState(rawState, tx, tz));
                        ItemStack req = SchematicMaterialMapper.requiredItemFor(transformed);
                        if (req.isEmpty()) {
                            continue;
                        }
                        BlockPos worldPos =
                                t.toWorldPos(anchor, sizeX, sizeY, sizeZ, entry.x(), entry.y(), entry.z(), tx, ty, tz);
                        deduped.putIfAbsent(
                                worldPos,
                                new PlacedBlock(
                                        worldPos,
                                        transformed,
                                        entry.safeNbt() != null ? entry.safeNbt().copy() : null,
                                        req,
                                        SchematicMaterialMapper.placementPass(transformed),
                                        currentTile));
                    }
                }
            }
        }
        List<PlacedBlock> sorted = new ArrayList<>(deduped.values());
        if (order == BuildOrder.TILE_BY_TILE) {
            sorted.sort(
                    Comparator.comparingInt(PlacedBlock::tileOrder)
                            .thenComparingInt(PlacedBlock::pass)
                            .thenComparingInt(p -> p.worldPos().getY())
                            .thenComparingInt(p -> p.worldPos().getZ())
                            .thenComparingInt(p -> p.worldPos().getX()));
        } else {
            sorted.sort(
                    Comparator.comparingInt(PlacedBlock::pass)
                            .thenComparingInt(p -> p.worldPos().getY())
                            .thenComparingInt(p -> p.worldPos().getZ())
                            .thenComparingInt(p -> p.worldPos().getX()));
        }
        return sorted;
    }

    /** Computes deduplicated Survival material counts across all tiled copies. */
    public Map<Item, Integer> requiredMaterials(BlockPos anchor, BlueprintTransform transform) {
        Map<Item, Integer> totals = new LinkedHashMap<>();
        for (PlacedBlock block : buildPlan(anchor, transform, BuildOrder.LAYER_BY_LAYER)) {
            totals.merge(block.requiredItem().getItem(), block.requiredItem().getCount(), Integer::sum);
        }
        return totals;
    }
}
