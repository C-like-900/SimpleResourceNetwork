package io.github.c_like_900.simpleresourcenetwork.schematic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Data Component holding the active 3D capture selection on a Blueprint Scanner (Сканер чертежей). */
public record ScannerSelectionData(
        boolean hasPos1, BlockPos pos1, boolean hasPos2, BlockPos pos2, String dimension, boolean captureFluids) {
    public static final ScannerSelectionData EMPTY =
            new ScannerSelectionData(false, BlockPos.ZERO, false, BlockPos.ZERO, "", false);

    public ScannerSelectionData {
        pos1 = pos1 == null ? BlockPos.ZERO : pos1.immutable();
        pos2 = pos2 == null ? BlockPos.ZERO : pos2.immutable();
        dimension = dimension == null ? "" : dimension;
    }

    public boolean isComplete() {
        return hasPos1 && hasPos2;
    }

    public BlockPos minPos() {
        if (!hasPos1 && !hasPos2) {
            return BlockPos.ZERO;
        }
        if (!hasPos2) {
            return pos1;
        }
        if (!hasPos1) {
            return pos2;
        }
        return new BlockPos(
                Math.min(pos1.getX(), pos2.getX()),
                Math.min(pos1.getY(), pos2.getY()),
                Math.min(pos1.getZ(), pos2.getZ()));
    }

    public BlockPos maxPos() {
        if (!hasPos1 && !hasPos2) {
            return BlockPos.ZERO;
        }
        if (!hasPos2) {
            return pos1;
        }
        if (!hasPos1) {
            return pos2;
        }
        return new BlockPos(
                Math.max(pos1.getX(), pos2.getX()),
                Math.max(pos1.getY(), pos2.getY()),
                Math.max(pos1.getZ(), pos2.getZ()));
    }

    public int sizeX() {
        return isComplete() ? maxPos().getX() - minPos().getX() + 1 : 0;
    }

    public int sizeY() {
        return isComplete() ? maxPos().getY() - minPos().getY() + 1 : 0;
    }

    public int sizeZ() {
        return isComplete() ? maxPos().getZ() - minPos().getZ() + 1 : 0;
    }

    public long volume() {
        return (long) sizeX() * (long) sizeY() * (long) sizeZ();
    }

    public boolean fitsCaptureLimits() {
        return isComplete()
                && sizeX() <= SchematicLimits.MAX_CAPTURE_SIDE
                && sizeY() <= SchematicLimits.MAX_CAPTURE_SIDE
                && sizeZ() <= SchematicLimits.MAX_CAPTURE_SIDE
                && volume() <= SchematicLimits.MAX_CAPTURE_VOLUME;
    }

    /** Pushes or pulls one face of the selection box by {@code delta} blocks, always preserving min <= max. */
    public ScannerSelectionData nudgeFace(Direction face, int delta) {
        if (!isComplete() || delta == 0) {
            return this;
        }
        BlockPos min = minPos();
        BlockPos max = maxPos();
        int minX = min.getX();
        int minY = min.getY();
        int minZ = min.getZ();
        int maxX = max.getX();
        int maxY = max.getY();
        int maxZ = max.getZ();
        switch (face) {
            case WEST -> minX = Math.min(maxX, minX - delta);
            case EAST -> maxX = Math.max(minX, maxX + delta);
            case DOWN -> minY = Math.min(maxY, minY - delta);
            case UP -> maxY = Math.max(minY, maxY + delta);
            case NORTH -> minZ = Math.min(maxZ, minZ - delta);
            case SOUTH -> maxZ = Math.max(minZ, maxZ + delta);
        }
        return new ScannerSelectionData(
                true, new BlockPos(minX, minY, minZ), true, new BlockPos(maxX, maxY, maxZ), dimension, captureFluids);
    }

    public static final Codec<ScannerSelectionData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.BOOL
                                                    .optionalFieldOf("has_pos1", false)
                                                    .forGetter(ScannerSelectionData::hasPos1),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("pos1", BlockPos.ZERO)
                                                    .forGetter(ScannerSelectionData::pos1),
                                            Codec.BOOL
                                                    .optionalFieldOf("has_pos2", false)
                                                    .forGetter(ScannerSelectionData::hasPos2),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("pos2", BlockPos.ZERO)
                                                    .forGetter(ScannerSelectionData::pos2),
                                            Codec.STRING
                                                    .optionalFieldOf("dimension", "")
                                                    .forGetter(ScannerSelectionData::dimension),
                                            Codec.BOOL
                                                    .optionalFieldOf("capture_fluids", false)
                                                    .forGetter(ScannerSelectionData::captureFluids))
                                    .apply(inst, ScannerSelectionData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ScannerSelectionData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, d) -> {
                        buf.writeBoolean(d.hasPos1());
                        buf.writeBlockPos(d.pos1());
                        buf.writeBoolean(d.hasPos2());
                        buf.writeBlockPos(d.pos2());
                        buf.writeUtf(d.dimension(), 128);
                        buf.writeBoolean(d.captureFluids());
                    },
                    buf ->
                            new ScannerSelectionData(
                                    buf.readBoolean(),
                                    buf.readBlockPos(),
                                    buf.readBoolean(),
                                    buf.readBlockPos(),
                                    buf.readUtf(128),
                                    buf.readBoolean()));
}
