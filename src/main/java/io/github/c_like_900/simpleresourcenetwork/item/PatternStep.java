package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Locale;
import java.util.Objects;

/** An input's ordered machine action. The target indexes the interface's discovered endpoints. */
public record PatternStep(Mode mode, boolean redstoneAfter, boolean sneaking, int target) {
    public static final int AUTO = -1;
    public static final int MAX_TARGET = 63;
    public static final PatternStep DEFAULT = new PatternStep(Mode.INSERT, false, false, AUTO);

    public enum Mode {
        INSERT,
        RIGHT_CLICK,
        LEFT_CLICK;

        public String label() {
            return switch (this) {
                case INSERT -> "Вставить предметы";
                case RIGHT_CLICK -> "ПКМ предметом";
                case LEFT_CLICK -> "ЛКМ предметом";
            };
        }
    }

    private static final Codec<Mode> MODE_CODEC =
            Codec.STRING.flatXmap(
                    name -> {
                        try {
                            return DataResult.success(Mode.valueOf(name.toUpperCase(Locale.ROOT)));
                        } catch (IllegalArgumentException e) {
                            return DataResult.error(() -> "Unknown pattern action: " + name);
                        }
                    },
                    mode -> DataResult.success(mode.name().toLowerCase(Locale.ROOT)));

    public static final Codec<PatternStep> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            MODE_CODEC
                                                    .optionalFieldOf("mode", Mode.INSERT)
                                                    .forGetter(PatternStep::mode),
                                            Codec.BOOL
                                                    .optionalFieldOf("redstone_after", false)
                                                    .forGetter(PatternStep::redstoneAfter),
                                            Codec.BOOL
                                                    .optionalFieldOf("sneaking", false)
                                                    .forGetter(PatternStep::sneaking),
                                            Codec.intRange(AUTO, MAX_TARGET)
                                                    .optionalFieldOf("target", AUTO)
                                                    .forGetter(PatternStep::target))
                                    .apply(inst, PatternStep::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternStep> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, step) -> {
                        buffer.writeVarInt(step.mode().ordinal());
                        buffer.writeBoolean(step.redstoneAfter());
                        buffer.writeBoolean(step.sneaking());
                        buffer.writeVarInt(step.target());
                    },
                    buffer -> {
                        int mode = buffer.readVarInt();
                        if (mode < 0 || mode >= Mode.values().length) {
                            throw new IllegalArgumentException("Invalid pattern mode: " + mode);
                        }
                        return new PatternStep(
                                Mode.values()[mode], buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt());
                    });

    public PatternStep {
        Objects.requireNonNull(mode, "mode");
        if (target < AUTO || target > MAX_TARGET) {
            throw new IllegalArgumentException("Pattern target outside -1..63: " + target);
        }
    }
}
