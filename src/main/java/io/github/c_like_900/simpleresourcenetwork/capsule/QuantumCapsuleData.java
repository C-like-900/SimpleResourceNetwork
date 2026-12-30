package io.github.c_like_900.simpleresourcenetwork.capsule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

/**
 * Immutable Data Component attached to {@link QuantumCapsuleItem}. Stores lightweight metadata (dimensions, block &amp;
 * BlockEntity counts, energy charge, capture cube size, deploy rotation, top-block summary) alongside a GZIP-compressed
 * NBT payload of all captured blocks and BlockEntities.
 */
public record QuantumCapsuleData(
        boolean filled,
        int captureSize,
        int rotationSteps,
        int storedEnergy,
        int sizeX,
        int sizeY,
        int sizeZ,
        int blockCount,
        int blockEntityCount,
        String summary,
        byte[] compressedPayload) {

    public static final QuantumCapsuleData EMPTY =
            new QuantumCapsuleData(false, QuantumCapsuleMath.DEFAULT_SIZE, 0, 0, 0, 0, 0, 0, 0, "", new byte[0]);

    public static final QuantumCapsuleData FRESH =
            new QuantumCapsuleData(
                    false,
                    QuantumCapsuleMath.DEFAULT_SIZE,
                    0,
                    QuantumCapsuleMath.FACTORY_ENERGY,
                    0,
                    0,
                    0,
                    0,
                    0,
                    "",
                    new byte[0]);

    public QuantumCapsuleData {
        captureSize = QuantumCapsuleMath.sanitizeSize(captureSize);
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
    }

    public boolean hasContent() {
        return filled && compressedPayload.length > 0 && blockCount > 0;
    }

    public int payloadHash() {
        return Arrays.hashCode(compressedPayload);
    }

    public QuantumCapsuleData withCaptureSize(int nextSize) {
        return new QuantumCapsuleData(
                filled,
                nextSize,
                rotationSteps,
                storedEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload);
    }

    public QuantumCapsuleData withRotationSteps(int nextRot) {
        return new QuantumCapsuleData(
                filled,
                captureSize,
                nextRot,
                storedEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload);
    }

    public QuantumCapsuleData withStoredEnergy(int nextEnergy) {
        return new QuantumCapsuleData(
                filled,
                captureSize,
                rotationSteps,
                nextEnergy,
                sizeX,
                sizeY,
                sizeZ,
                blockCount,
                blockEntityCount,
                summary,
                compressedPayload);
    }

    public QuantumCapsuleData cleared() {
        return new QuantumCapsuleData(false, captureSize, 0, storedEnergy, 0, 0, 0, 0, 0, "", new byte[0]);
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
                && captureSize == other.captureSize
                && rotationSteps == other.rotationSteps
                && storedEnergy == other.storedEnergy
                && sizeX == other.sizeX
                && sizeY == other.sizeY
                && sizeZ == other.sizeZ
                && blockCount == other.blockCount
                && blockEntityCount == other.blockEntityCount
                && Objects.equals(summary, other.summary)
                && Arrays.equals(compressedPayload, other.compressedPayload);
    }

    @Override
    public int hashCode() {
        int result =
                Objects.hash(
                        filled,
                        captureSize,
                        rotationSteps,
                        storedEnergy,
                        sizeX,
                        sizeY,
                        sizeZ,
                        blockCount,
                        blockEntityCount,
                        summary);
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
                                                    .optionalFieldOf("capture_size", QuantumCapsuleMath.DEFAULT_SIZE)
                                                    .forGetter(QuantumCapsuleData::captureSize),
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
                                                    .forGetter(QuantumCapsuleData::compressedPayload))
                                    .apply(inst, QuantumCapsuleData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuantumCapsuleData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, d) -> {
                        buf.writeBoolean(d.filled());
                        buf.writeVarInt(d.captureSize());
                        buf.writeVarInt(d.rotationSteps());
                        buf.writeVarInt(d.storedEnergy());
                        buf.writeVarInt(d.sizeX());
                        buf.writeVarInt(d.sizeY());
                        buf.writeVarInt(d.sizeZ());
                        buf.writeVarInt(d.blockCount());
                        buf.writeVarInt(d.blockEntityCount());
                        buf.writeUtf(d.summary(), 256);
                        buf.writeByteArray(d.compressedPayload());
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
                                    buf.readVarInt(),
                                    buf.readUtf(256),
                                    buf.readByteArray(QuantumCapsuleMath.MAX_PAYLOAD_BYTES)));
}
