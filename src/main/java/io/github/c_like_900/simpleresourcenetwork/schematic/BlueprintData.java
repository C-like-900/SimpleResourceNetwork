package io.github.c_like_900.simpleresourcenetwork.schematic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * Lightweight item Data Component bound to a Blueprint item (Чертёж). References the actual `.nbt` schematic payload by
 * SHA-256 hash so item packets stay tiny while supporting world anchoring, 3D tiling, and Y-layer hologram slicing.
 */
public record BlueprintData(
        String schematicName,
        String contentHash,
        int sizeX,
        int sizeY,
        int sizeZ,
        int blockCount,
        boolean placed,
        BlockPos anchorPos,
        BlueprintTransform transform,
        int sliceY) {
    public static final BlueprintData EMPTY =
            new BlueprintData("", "", 0, 0, 0, 0, false, BlockPos.ZERO, BlueprintTransform.IDENTITY, -1);

    public BlueprintData {
        schematicName = schematicName == null ? "" : schematicName.trim();
        if (schematicName.length() > 64) {
            schematicName = schematicName.substring(0, 64);
        }
        contentHash = contentHash == null ? "" : contentHash.trim().toLowerCase(java.util.Locale.ROOT);
        sizeX = Math.clamp(sizeX, 0, SchematicLimits.MAX_CAPTURE_SIDE);
        sizeY = Math.clamp(sizeY, 0, SchematicLimits.MAX_CAPTURE_SIDE);
        sizeZ = Math.clamp(sizeZ, 0, SchematicLimits.MAX_CAPTURE_SIDE);
        blockCount = Math.max(0, blockCount);
        anchorPos = anchorPos == null ? BlockPos.ZERO : anchorPos.immutable();
        transform = transform == null ? BlueprintTransform.IDENTITY : transform;
        sliceY = Math.max(-1, sliceY);
    }

    public boolean hasSchematic() {
        return !contentHash.isEmpty() && sizeX > 0 && sizeY > 0 && sizeZ > 0;
    }

    public BlueprintTransform.TiledBounds tiledBounds() {
        return transform.computeBounds(anchorPos, Math.max(1, sizeX), Math.max(1, sizeY), Math.max(1, sizeZ));
    }

    public BlueprintData withPlacement(BlockPos newAnchor, boolean isPlaced) {
        return new BlueprintData(
                schematicName, contentHash, sizeX, sizeY, sizeZ, blockCount, isPlaced, newAnchor, transform, sliceY);
    }

    public BlueprintData withTransform(BlueprintTransform newTransform) {
        return new BlueprintData(
                schematicName, contentHash, sizeX, sizeY, sizeZ, blockCount, placed, anchorPos, newTransform, sliceY);
    }

    public BlueprintData withSliceY(int newSliceY) {
        return new BlueprintData(
                schematicName, contentHash, sizeX, sizeY, sizeZ, blockCount, placed, anchorPos, transform, newSliceY);
    }

    public static final Codec<BlueprintData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.STRING
                                                    .optionalFieldOf("name", "")
                                                    .forGetter(BlueprintData::schematicName),
                                            Codec.STRING
                                                    .optionalFieldOf("hash", "")
                                                    .forGetter(BlueprintData::contentHash),
                                            Codec.INT.optionalFieldOf("size_x", 0).forGetter(BlueprintData::sizeX),
                                            Codec.INT.optionalFieldOf("size_y", 0).forGetter(BlueprintData::sizeY),
                                            Codec.INT.optionalFieldOf("size_z", 0).forGetter(BlueprintData::sizeZ),
                                            Codec.INT
                                                    .optionalFieldOf("block_count", 0)
                                                    .forGetter(BlueprintData::blockCount),
                                            Codec.BOOL
                                                    .optionalFieldOf("placed", false)
                                                    .forGetter(BlueprintData::placed),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("anchor", BlockPos.ZERO)
                                                    .forGetter(BlueprintData::anchorPos),
                                            BlueprintTransform.CODEC
                                                    .optionalFieldOf("transform", BlueprintTransform.IDENTITY)
                                                    .forGetter(BlueprintData::transform),
                                            Codec.INT.optionalFieldOf("slice_y", -1).forGetter(BlueprintData::sliceY))
                                    .apply(inst, BlueprintData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, d) -> {
                        buf.writeUtf(d.schematicName(), 64);
                        buf.writeUtf(d.contentHash(), 64);
                        buf.writeVarInt(d.sizeX());
                        buf.writeVarInt(d.sizeY());
                        buf.writeVarInt(d.sizeZ());
                        buf.writeVarInt(d.blockCount());
                        buf.writeBoolean(d.placed());
                        buf.writeBlockPos(d.anchorPos());
                        BlueprintTransform.STREAM_CODEC.encode(buf, d.transform());
                        buf.writeVarInt(d.sliceY());
                    },
                    buf ->
                            new BlueprintData(
                                    buf.readUtf(64),
                                    buf.readUtf(64),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readBoolean(),
                                    buf.readBlockPos(),
                                    BlueprintTransform.STREAM_CODEC.decode(buf),
                                    buf.readVarInt()));
}
