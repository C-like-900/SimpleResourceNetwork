package io.github.c_like_900.simpleresourcenetwork.teleport;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Immutable Data Component bound to {@link ReturnTeleporterItem} storing single-pad anchor + FE charge. */
public record ReturnTeleporterData(boolean bound, BlockPos targetPos, String targetDimension, int storedEnergy) {
    public static final ReturnTeleporterData FRESH =
            new ReturnTeleporterData(false, BlockPos.ZERO, "", TeleportMath.RETURN_FACTORY_ENERGY);

    public ReturnTeleporterData {
        targetPos = targetPos == null ? BlockPos.ZERO : targetPos.immutable();
        targetDimension = targetDimension == null ? "" : targetDimension.trim();
        storedEnergy = Math.clamp(storedEnergy, 0, TeleportMath.RETURN_MAX_ENERGY);
        if (!bound || targetDimension.isEmpty()) {
            bound = false;
            targetPos = BlockPos.ZERO;
            targetDimension = "";
        }
    }

    public ReturnTeleporterData withBinding(BlockPos pos, String dimension) {
        return new ReturnTeleporterData(true, pos, dimension, storedEnergy);
    }

    public ReturnTeleporterData withEnergy(int nextEnergy) {
        return new ReturnTeleporterData(bound, targetPos, targetDimension, nextEnergy);
    }

    public ReturnTeleporterData unbound() {
        return new ReturnTeleporterData(false, BlockPos.ZERO, "", storedEnergy);
    }

    public static final Codec<ReturnTeleporterData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.BOOL
                                                    .optionalFieldOf("bound", false)
                                                    .forGetter(ReturnTeleporterData::bound),
                                            BlockPos.CODEC
                                                    .optionalFieldOf("pos", BlockPos.ZERO)
                                                    .forGetter(ReturnTeleporterData::targetPos),
                                            Codec.STRING
                                                    .optionalFieldOf("dim", "")
                                                    .forGetter(ReturnTeleporterData::targetDimension),
                                            Codec.INT
                                                    .optionalFieldOf("energy", 0)
                                                    .forGetter(ReturnTeleporterData::storedEnergy))
                                    .apply(inst, ReturnTeleporterData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnTeleporterData> STREAM_CODEC =
            StreamCodec.of(
                    (buf, d) -> {
                        buf.writeBoolean(d.bound());
                        buf.writeBlockPos(d.targetPos());
                        buf.writeUtf(d.targetDimension(), 128);
                        buf.writeVarInt(d.storedEnergy());
                    },
                    buf ->
                            new ReturnTeleporterData(
                                    buf.readBoolean(), buf.readBlockPos(), buf.readUtf(128), buf.readVarInt()));
}
