package io.github.c_like_900.simpleresourcenetwork.capsule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

/**
 * Immutable Data Component attached to every {@link QuantumCapsuleItem} tier. Stores energy charge, active drag-bound
 * selection corners ({@code selPos1..selPos2}), deploy rotation, dimensions, counts, summary, and GZIP-compressed NBT
 * payload of captured blocks &amp; BlockEntities.
 */
public record QuantumCapsuleData(
        boolean filled,
        int rotationSteps,
        int storedEnergy,
        int sizeX,
        int sizeY,
        int sizeZ,
        int blockCount,
        int blockEntityCount,
        String summary,
        byte[] compressedPayload,
        boolean hasSelection,
        BlockPos selPos1,
        BlockPos selPos2,
        String selDimension) {

    public static final QuantumCapsuleData EMPTY =
            new QuantumCapsuleData(
                    false, 0, 0, 0, 0, 0, 0, 0, "", new byte[0], false, BlockPos.ZERO, BlockPos.ZERO, "");

    public static final QuantumCapsuleData FRESH = fresh(QuantumCapsuleMath.TIER_MEDIUM_FACTORY_ENERGY);

    public static QuantumCapsuleData fresh(int factoryEnergy) {
        return new QuantumCapsuleData(
                false, 0, factoryEnergy, 0, 0, 0, 0, 0, "", new byte[0], false, BlockPos.ZERO, BlockPos.ZERO, "");
    }

    public QuantumCapsuleData {
        rotationSteps = QuantumCapsuleMath.normalizeRotation(rotationSteps);
        storedEnergy = Math.clamp(storedEnergy, 0, QuantumCapsuleMath.MAX_STORED_ENERGY);
        sizeX = Math.clamp(sizeX, 0, QuantumCapsuleMath.MAX_SIZE);
        sizeY = Math.clamp(sizeY, 0, QuantumCapsuleMath.MAX_SIZE);
        sizeZ = Math.clamp(sizeZ, 0, QuantumCapsuleMath.MAX_SIZE);
        blockCount = Math.max(0, blockCount);
        blockEntityCount = Math.max(0, blockEntityCount);
        summary = summary == null ? "" : summary.trim();
        if (summary.length() > 256) {
            summary = summary.substring(0, 256);
        }
        compressedPayload = compressedPayload == null ? new byte[0] : compressedPayload.clone();
        if (compressedPayload.length > QuantumCapsuleMath.MAX_PAYLOAD_BYTES) {
            compressedPayload = new byte[0];
            filled = false;
        }
        if (!filled || compressedPayload.length == 0 || sizeX == 0 || sizeY == 0 || sizeZ == 0 || blockCount == 0) {
            filled = false;
            sizeX = 0;
            sizeY = 0;
            sizeZ = 0;
            blockCount = 0;
            blockEntityCount = 0;
            summary = "";
            compressedPayload = new byte[0];
        }
        selPos1 = selPos1 == null ? BlockPos.ZERO : selPos1.immutable();
        selPos2 = selPos2 == null ? BlockPos.ZERO : selPos2.immutable();
        selDimension = selDimension == null ? "" : selDimension.trim();
        if (filled || !hasSelection || selDimension.isEmpty()) {
            hasSelection = false;
            selPos1 = BlockPos.ZERO;
            selPos2 = BlockPos.ZERO;
            selDimension = "";
        }
    }

    public boolean hasContent() {
        return filled && compressedPayload.length > 0 && blockCount > 0;
    }

    public int payloadHash() {
        return Arrays.hashCode(compressedPayload);
    }

    public BlockPos selMin() {
        return new BlockPos(
                Math.min(selPos1.getX(), selPos2.getX()),
                Math.min(selPos1.getY(), selPos2.getY()),
                Math.min(selPos1.getZ(), selPos2.getZ()));
    }

    public BlockPos selMax() {
        return new BlockPos(
                Math.max(selPos1.getX(), selPos2.getX()),
                Math.max(selPos1.getY(), selPos2.getY()),
                Math.max(selPos1.getZ(), selPos2.getZ()));
    }

    public int selSizeX() {
        return hasSelection ? Math.abs(selPos2.getX() - selPos1.getX()) + 1 : 0;
    }

    public int selSizeY() {
        return hasSelection ? Math.abs(selPos2.getY() - selPos1.getY()) + 1 : 0;
    }

    public int selSizeZ() {
        return hasSelection ? Math.abs(selPos2.getZ() - selPos1.getZ()) + 1 : 0;
    }

    public QuantumCapsuleData withRotationSteps(int nextRot) {
        return new QuantumCapsuleData(
                filled,
                nextRot,
                storedEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload,
                hasSelection,
                selPos1,
                selPos2,
                selDimension);
    }

    public QuantumCapsuleData withStoredEnergy(int nextEnergy) {
        return new QuantumCapsuleData(
                filled,
                rotationSteps,
                nextEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload,
                hasSelection,
                selPos1,
                selPos2,
                selDimension);
    }

    public QuantumCapsuleData withSelection(BlockPos p1, BlockPos p2, String dimension) {
        return new QuantumCapsuleData(false, 0, storedEnergy, 0, 0, 0, 0, 0, "", new byte[0], true, p1, p2, dimension);
    }

    public QuantumCapsuleData withoutSelection() {
        return new QuantumCapsuleData(
                filled,
                rotationSteps,
                storedEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload,
                false,
                BlockPos.ZERO,
                BlockPos.ZERO,
                "");
    }

    public QuantumCapsuleData cleared() {
        return new QuantumCapsuleData(
                false, 0, storedEnergy, 0, 0, 0, 0, 0, "", new byte[0], false, BlockPos.ZERO, BlockPos.ZERO, "");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QuantumCapsuleData other)) {
            return false;
        }
        return filled == other.filled
                && rotationSteps == other.rotationSteps
                && storedEnergy == other.storedEnergy
                && sizeX == other.sizeX
                && sizeY == other.sizeY
                && sizeZ == other.sizeZ
                && blockCount == other.blockCount
                && blockEntityCount == other.blockEntityCount
                && hasSelection == other.hasSelection
                && Objects.equals(summary, other.summary)
                && Arrays.equals(compressedPayload, other.compressedPayload)
                && Objects.equals(selPos1, other.selPos1)
                && Objects.equals(selPos2, other.selPos2)
                && Objects.equals(selDimension, other.selDimension);
    }

    @Override
    public int hashCode() {
        int result =
                Objects.hash(
                        filled,
                        rotationSteps,
                        storedEnergy,
                        sizeX,
                        sizeY,
                        sizeZ,
                        blockCount,
                        blockEntityCount,
                        summary,
                        hasSelection,
                        selPos1,
                        selPos2,
                        selDimension);
        return 31 * result + Arrays.hashCode(compressedPayload);
    }

    private static String encodeBase64(byte[] bytes) {
        return bytes.length == 0 ? "" : Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] decodeBase64(String b64) {
        if (b64 == null || b64.isEmpty()) {
            return new byte[0];
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(b64);
            return decoded.length <= QuantumCapsuleMath.MAX_PAYLOAD_BYTES ? decoded : new byte[0];
        } catch (IllegalArgumentException ignored) {
            return new byte[0];
        }
    }

    public static final Codec<QuantumCapsuleData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.BOOL
                                                    .optionalFieldOf("filled", false)
                                                    .forGetter(QuantumCapsuleData::filled),
                                            Codec.INT
                                                    .optionalFieldOf("rotation", 0)
                                                    .forGetter(QuantumCapsuleData::rotationSteps),
                                            Codec.INT
                                                    .optionalFieldOf("energy", 0)
                                                    .forGetter(QuantumCapsuleData::storedEnergy),
                                            Codec.INT.optionalFieldOf("size_x", 0).forGetter(QuantumCapsuleData::sizeX),
                                            Codec.INT.optionalFieldOf("size_y", 0).forGetter(QuantumCapsuleData::sizeY),
                                            Codec.INT.optionalFieldOf("size_z", 0).forGetter(QuantumCapsuleData::sizeZ),
                                            Codec.INT
                                                    .optionalFieldOf("block_count", 0)
                                                    .forGetter(QuantumCapsuleData::blockCount),
                                            Codec.INT
                                                    .optionalFieldOf("be_count", 0)
                                                    .forGetter(QuantumCapsuleData::blockEntityCount),
                                            Codec.STRING
                                                    .optionalFieldOf("summary", "")
                                                    .forGetter(QuantumCapsuleData::summary),
                                            Codec.STRING
                                                    .optionalFieldOf("payload_b64", "")
                                                    .xmap(
                                                            QuantumCapsuleData::decodeBase64,
                                                            QuantumCapsuleData::encodeBase64)
                                                    .forGetter(QuantumCapsuleData::compressedPayload),
                                            Codec.BOOL
                                                    .optionalFieldOf("has_sel", false)
                                                    .forGetter(QuantumCapsuleData::hasSelection),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("sel_p1", BlockPos.ZERO)
                                                    .forGetter(QuantumCapsuleData::selPos1),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("sel_p2", BlockPos.ZERO)
                                                    .forGetter(QuantumCapsuleData::selPos2),
                                            Codec.STRING
                                                    .optionalFieldOf("sel_dim", "")
                                                    .forGetter(QuantumCapsuleData::selDimension))
                                    .apply(inst, QuantumCapsuleData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuantumCapsuleData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, d) -> {
                        buf.writeBoolean(d.filled());
                        buf.writeVarInt(d.rotationSteps());
                        buf.writeVarInt(d.storedEnergy());
                        buf.writeVarInt(d.sizeX());
                        buf.writeVarInt(d.sizeY());
                        buf.writeVarInt(d.sizeZ());
                        buf.writeVarInt(d.blockCount());
                        buf.writeVarInt(d.blockEntityCount());
                        buf.writeUtf(d.summary(), 256);
                        buf.writeByteArray(d.compressedPayload());
                        buf.writeBoolean(d.hasSelection());
                        buf.writeBlockPos(d.selPos1());
                        buf.writeBlockPos(d.selPos2());
                        buf.writeUtf(d.selDimension(), 128);
                    },
                    buf ->
                            new QuantumCapsuleData(
                                    buf.readBoolean(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readVarInt(),
                                    buf.readUtf(256),
                                    buf.readByteArray(QuantumCapsuleMath.MAX_PAYLOAD_BYTES),
                                    buf.readBoolean(),
                                    buf.readBlockPos(),
                                    buf.readBlockPos(),
                                    buf.readUtf(128)));
}
