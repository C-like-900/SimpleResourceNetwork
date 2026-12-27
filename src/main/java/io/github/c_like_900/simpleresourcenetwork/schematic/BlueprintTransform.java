package io.github.c_like_900.simpleresourcenetwork.schematic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pure immutable placement transform and 3-axis pattern tiling specification for a Blueprint. Supports 90-degree
 * rotation, mirroring, independent repetition along all 6 faces (-X/+X/-Y/+Y/-Z/+Z), spacing/overlap gaps (-4..16), and
 * alternating mirror per even/odd copy along X and Z.
 */
public record BlueprintTransform(
        int rotation,
        int mirror,
        int repeatNegX,
        int repeatPosX,
        int repeatNegY,
        int repeatPosY,
        int repeatNegZ,
        int repeatPosZ,
        int gapX,
        int gapY,
        int gapZ,
        boolean alternateMirrorX,
        boolean alternateMirrorZ) {
    public static final BlueprintTransform IDENTITY =
            new BlueprintTransform(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, false);

    public static final int MIRROR_NONE = 0;
    public static final int MIRROR_LEFT_RIGHT = 1;
    public static final int MIRROR_FRONT_BACK = 2;

    public record TiledBounds(
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ,
            int moduleX,
            int moduleY,
            int moduleZ,
            int strideX,
            int strideY,
            int strideZ,
            int tilesX,
            int tilesY,
            int tilesZ) {
        public int totalX() {
            return Math.max(0, maxX - minX + 1);
        }

        public int totalY() {
            return Math.max(0, maxY - minY + 1);
        }

        public int totalZ() {
            return Math.max(0, maxZ - minZ + 1);
        }

        public long totalVolume() {
            return (long) totalX() * (long) totalY() * (long) totalZ();
        }

        public int totalTiles() {
            return tilesX * tilesY * tilesZ;
        }

        public boolean isTiled() {
            return totalTiles() > 1;
        }
    }

    public BlueprintTransform {
        rotation = Math.floorMod(rotation, 4);
        mirror = Math.clamp(mirror, 0, 2);
        repeatNegX = Math.clamp(repeatNegX, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        repeatPosX = Math.clamp(repeatPosX, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        repeatNegY = Math.clamp(repeatNegY, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        repeatPosY = Math.clamp(repeatPosY, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        repeatNegZ = Math.clamp(repeatNegZ, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        repeatPosZ = Math.clamp(repeatPosZ, 0, SchematicLimits.MAX_REPEAT_PER_DIRECTION);
        gapX = Math.clamp(gapX, SchematicLimits.MIN_GAP, SchematicLimits.MAX_GAP);
        gapY = Math.clamp(gapY, SchematicLimits.MIN_GAP, SchematicLimits.MAX_GAP);
        gapZ = Math.clamp(gapZ, SchematicLimits.MIN_GAP, SchematicLimits.MAX_GAP);
    }

    public boolean isTiled() {
        return repeatNegX > 0 || repeatPosX > 0 || repeatNegY > 0 || repeatPosY > 0 || repeatNegZ > 0 || repeatPosZ > 0;
    }

    public int tilesX() {
        return repeatNegX + 1 + repeatPosX;
    }

    public int tilesY() {
        return repeatNegY + 1 + repeatPosY;
    }

    public int tilesZ() {
        return repeatNegZ + 1 + repeatPosZ;
    }

    public int totalTiles() {
        return tilesX() * tilesY() * tilesZ();
    }

    public long totalCopies() {
        return (long) tilesX() * (long) tilesY() * (long) tilesZ();
    }

    public Rotation mcRotation() {
        return switch (rotation) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    public Mirror mcMirror() {
        return switch (mirror) {
            case MIRROR_LEFT_RIGHT -> Mirror.LEFT_RIGHT;
            case MIRROR_FRONT_BACK -> Mirror.FRONT_BACK;
            default -> Mirror.NONE;
        };
    }

    public int moduleSizeX(int rawX, int rawZ) {
        return (rotation % 2 == 1) ? rawZ : rawX;
    }

    public int moduleSizeZ(int rawX, int rawZ) {
        return (rotation % 2 == 1) ? rawX : rawZ;
    }

    public int strideX(int rawX, int rawZ) {
        return Math.max(1, moduleSizeX(rawX, rawZ) + gapX);
    }

    public int strideY(int rawY) {
        return Math.max(1, rawY + gapY);
    }

    public int strideZ(int rawX, int rawZ) {
        return Math.max(1, moduleSizeZ(rawX, rawZ) + gapZ);
    }

    /** Computes exact world-space bounding box covering all tiled copies anchored at {@code anchor}. */
    public TiledBounds computeBounds(BlockPos anchor, int rawX, int rawY, int rawZ) {
        int safeX = Math.max(1, rawX);
        int safeY = Math.max(1, rawY);
        int safeZ = Math.max(1, rawZ);
        int modX = moduleSizeX(safeX, safeZ);
        int modY = safeY;
        int modZ = moduleSizeZ(safeX, safeZ);
        int sx = Math.max(1, modX + gapX);
        int sy = Math.max(1, modY + gapY);
        int sz = Math.max(1, modZ + gapZ);
        int minX = anchor.getX() - repeatNegX * sx;
        int minY = anchor.getY() - repeatNegY * sy;
        int minZ = anchor.getZ() - repeatNegZ * sz;
        int maxX = anchor.getX() + repeatPosX * sx + modX - 1;
        int maxY = anchor.getY() + repeatPosY * sy + modY - 1;
        int maxZ = anchor.getZ() + repeatPosZ * sz + modZ - 1;
        return new TiledBounds(
                minX, minY, minZ, maxX, maxY, maxZ, modX, modY, modZ, sx, sy, sz, tilesX(), tilesY(), tilesZ());
    }

    /** Transforms local schematic coordinates (lx, ly, lz) inside tile (tx, ty, tz) into world coordinates. */
    public BlockPos toWorldPos(
            BlockPos anchor, int rawX, int rawY, int rawZ, int lx, int ly, int lz, int tx, int ty, int tz) {
        // 1. Base mirror inside raw bounds
        int mx = mirror == MIRROR_FRONT_BACK ? (rawX - 1 - lx) : lx;
        int mz = mirror == MIRROR_LEFT_RIGHT ? (rawZ - 1 - lz) : lz;
        // 2. Rotation into normalized [0..modX) x [0..modZ)
        int rx;
        int rz;
        switch (rotation) {
            case 1 -> {
                rx = rawZ - 1 - mz;
                rz = mx;
            }
            case 2 -> {
                rx = rawX - 1 - mx;
                rz = rawZ - 1 - mz;
            }
            case 3 -> {
                rx = mz;
                rz = rawX - 1 - mx;
            }
            default -> {
                rx = mx;
                rz = mz;
            }
        }
        int modX = moduleSizeX(rawX, rawZ);
        int modZ = moduleSizeZ(rawX, rawZ);
        // 3. Optional alternating mirror per odd tile along world X / Z
        if (alternateMirrorX && Math.floorMod(tx, 2) == 1) {
            rx = modX - 1 - rx;
        }
        if (alternateMirrorZ && Math.floorMod(tz, 2) == 1) {
            rz = modZ - 1 - rz;
        }
        int wx = anchor.getX() + tx * Math.max(1, modX + gapX) + rx;
        int wy = anchor.getY() + ty * Math.max(1, rawY + gapY) + ly;
        int wz = anchor.getZ() + tz * Math.max(1, modZ + gapZ) + rz;
        return new BlockPos(wx, wy, wz);
    }

    /** Transforms a palette BlockState consistently with {@link #toWorldPos} for tile (tx, ty, tz). */
    public BlockState transformState(BlockState rawState, int tx, int tz) {
        BlockState state = rawState.mirror(mcMirror()).rotate(mcRotation());
        if (alternateMirrorX && Math.floorMod(tx, 2) == 1) {
            state = state.mirror(Mirror.FRONT_BACK);
        }
        if (alternateMirrorZ && Math.floorMod(tz, 2) == 1) {
            state = state.mirror(Mirror.LEFT_RIGHT);
        }
        return state;
    }

    public BlueprintTransform rotateClockwise() {
        return new BlueprintTransform(
                (rotation + 1) % 4,
                mirror,
                repeatNegX,
                repeatPosX,
                repeatNegY,
                repeatPosY,
                repeatNegZ,
                repeatPosZ,
                gapX,
                gapY,
                gapZ,
                alternateMirrorX,
                alternateMirrorZ);
    }

    public BlueprintTransform cycleMirror() {
        return new BlueprintTransform(
                rotation,
                (mirror + 1) % 3,
                repeatNegX,
                repeatPosX,
                repeatNegY,
                repeatPosY,
                repeatNegZ,
                repeatPosZ,
                gapX,
                gapY,
                gapZ,
                alternateMirrorX,
                alternateMirrorZ);
    }

    public BlueprintTransform adjustRepeat(Direction face, int delta) {
        return switch (face) {
            case WEST ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX + delta,
                            repeatPosX,
                            repeatNegY,
                            repeatPosY,
                            repeatNegZ,
                            repeatPosZ,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
            case EAST ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX,
                            repeatPosX + delta,
                            repeatNegY,
                            repeatPosY,
                            repeatNegZ,
                            repeatPosZ,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
            case DOWN ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX,
                            repeatPosX,
                            repeatNegY + delta,
                            repeatPosY,
                            repeatNegZ,
                            repeatPosZ,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
            case UP ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX,
                            repeatPosX,
                            repeatNegY,
                            repeatPosY + delta,
                            repeatNegZ,
                            repeatPosZ,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
            case NORTH ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX,
                            repeatPosX,
                            repeatNegY,
                            repeatPosY,
                            repeatNegZ + delta,
                            repeatPosZ,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
            case SOUTH ->
                    new BlueprintTransform(
                            rotation,
                            mirror,
                            repeatNegX,
                            repeatPosX,
                            repeatNegY,
                            repeatPosY,
                            repeatNegZ,
                            repeatPosZ + delta,
                            gapX,
                            gapY,
                            gapZ,
                            alternateMirrorX,
                            alternateMirrorZ);
        };
    }

    public BlueprintTransform withGaps(int newGapX, int newGapY, int newGapZ) {
        return new BlueprintTransform(
                rotation,
                mirror,
                repeatNegX,
                repeatPosX,
                repeatNegY,
                repeatPosY,
                repeatNegZ,
                repeatPosZ,
                newGapX,
                newGapY,
                newGapZ,
                alternateMirrorX,
                alternateMirrorZ);
    }

    public BlueprintTransform withAlternateMirrors(boolean altX, boolean altZ) {
        return new BlueprintTransform(
                rotation,
                mirror,
                repeatNegX,
                repeatPosX,
                repeatNegY,
                repeatPosY,
                repeatNegZ,
                repeatPosZ,
                gapX,
                gapY,
                gapZ,
                altX,
                altZ);
    }

    public BlueprintTransform withoutTiling() {
        return new BlueprintTransform(rotation, mirror, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, false);
    }

    public String rotationLabel() {
        return (rotation * 90) + "°";
    }

    public String mirrorLabel() {
        return switch (mirror) {
            case MIRROR_LEFT_RIGHT -> "По Z";
            case MIRROR_FRONT_BACK -> "По X";
            default -> "Нет";
        };
    }

    public static final Codec<BlueprintTransform> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.INT
                                                    .optionalFieldOf("rotation", 0)
                                                    .forGetter(BlueprintTransform::rotation),
                                            Codec.INT
                                                    .optionalFieldOf("mirror", 0)
                                                    .forGetter(BlueprintTransform::mirror),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_neg_x", 0)
                                                    .forGetter(BlueprintTransform::repeatNegX),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_pos_x", 0)
                                                    .forGetter(BlueprintTransform::repeatPosX),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_neg_y", 0)
                                                    .forGetter(BlueprintTransform::repeatNegY),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_pos_y", 0)
                                                    .forGetter(BlueprintTransform::repeatPosY),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_neg_z", 0)
                                                    .forGetter(BlueprintTransform::repeatNegZ),
                                            Codec.INT
                                                    .optionalFieldOf("repeat_pos_z", 0)
                                                    .forGetter(BlueprintTransform::repeatPosZ),
                                            Codec.INT.optionalFieldOf("gap_x", 0).forGetter(BlueprintTransform::gapX),
                                            Codec.INT.optionalFieldOf("gap_y", 0).forGetter(BlueprintTransform::gapY),
                                            Codec.INT.optionalFieldOf("gap_z", 0).forGetter(BlueprintTransform::gapZ),
                                            Codec.BOOL
                                                    .optionalFieldOf("alt_mirror_x", false)
                                                    .forGetter(BlueprintTransform::alternateMirrorX),
                                            Codec.BOOL
                                                    .optionalFieldOf("alt_mirror_z", false)
                                                    .forGetter(BlueprintTransform::alternateMirrorZ))
                                    .apply(inst, BlueprintTransform::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintTransform> STREAM_CODEC =
            StreamCodec.of(
                    (buf, t) -> {
                        buf.writeByte(t.rotation());
                        buf.writeByte(t.mirror());
                        buf.writeVarInt(t.repeatNegX());
                        buf.writeVarInt(t.repeatPosX());
                        buf.writeVarInt(t.repeatNegY());
                        buf.writeVarInt(t.repeatPosY());
                        buf.writeVarInt(t.repeatNegZ());
                        buf.writeVarInt(t.repeatPosZ());
                        buf.writeVarInt(t.gapX());
                        buf.writeVarInt(t.gapY());
                        buf.writeVarInt(t.gapZ());
                        buf.writeBoolean(t.alternateMirrorX());
                        buf.writeBoolean(t.alternateMirrorZ());
                    },
                    buf ->
                            new BlueprintTransform(
                                    buf.readByte(),
                                    buf.readByte(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readBoolean()));
}
