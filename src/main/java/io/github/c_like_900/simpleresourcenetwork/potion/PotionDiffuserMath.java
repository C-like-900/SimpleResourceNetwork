package io.github.c_like_900.simpleresourcenetwork.potion;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.Locale;

/** Pure, unit-testable math &amp; configuration rules for Stage VIII — Alchemical Potion Diffuser. */
public final class PotionDiffuserMath {
    public static final int CHANNEL_COUNT = 4;
    public static final int EFFICIENCY_MULTIPLIER = 6;
    public static final int PULSE_INTERVAL_TICKS = 40;
    public static final int APPLIED_EFFECT_DURATION_TICKS = 140;
    public static final int REFILL_THRESHOLD_TICKS = 1_200;
    public static final int MIN_BOTTLE_BASE_TICKS = 600;
    public static final int MAX_CHANNEL_CHARGE_TICKS = 20 * 60 * 60; // 60 min cap per channel
    public static final int FLUID_MB_PER_BOTTLE = 250;

    public static final int MIN_RADIUS = 16;
    public static final int MAX_RADIUS = 48;
    public static final int DEFAULT_RADIUS = 24;

    public static final int TARGET_PLAYERS = 0;
    public static final int TARGET_ALL = 1;
    public static final int TARGET_HOSTILE = 2;

    public static final int RS_ALWAYS = 0;
    public static final int RS_HIGH = 1;
    public static final int RS_LOW = 2;

    private PotionDiffuserMath() {}

    public record DiffuserConfig(int radius, int targetMode, int redstoneMode) {
        public static final DiffuserConfig DEFAULT = new DiffuserConfig(DEFAULT_RADIUS, TARGET_PLAYERS, RS_ALWAYS);

        public DiffuserConfig {
            radius = Math.clamp(radius, MIN_RADIUS, MAX_RADIUS);
            targetMode = Math.clamp(targetMode, TARGET_PLAYERS, TARGET_HOSTILE);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(radius);
            buf.writeVarInt(targetMode);
            buf.writeVarInt(redstoneMode);
        }

        public static DiffuserConfig read(RegistryFriendlyByteBuf buf) {
            return new DiffuserConfig(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }
    }

    /** Converts one consumed potion bottle's base effect duration into ultra-economical aura ticks (×6 efficiency). */
    public static int bottleDurationToChargeTicks(int baseEffectDurationTicks) {
        int safeBase = Math.max(MIN_BOTTLE_BASE_TICKS, baseEffectDurationTicks);
        long expanded = (long) safeBase * EFFICIENCY_MULTIPLIER;
        return (int) Math.min(MAX_CHANNEL_CHARGE_TICKS, expanded);
    }

    public static int pulseEnergyCost(int radius, int activeChannels) {
        if (activeChannels <= 0) {
            return 0;
        }
        int r = Math.clamp(radius, MIN_RADIUS, MAX_RADIUS);
        return 20 + r + activeChannels * 20;
    }

    public static boolean redstoneAllows(int rsMode, boolean hasSignal) {
        return switch (rsMode) {
            case RS_HIGH -> hasSignal;
            case RS_LOW -> !hasSignal;
            default -> true;
        };
    }

    public static boolean targetMatches(int targetMode, boolean isPlayer, boolean isHostile) {
        return switch (targetMode) {
            case TARGET_ALL -> true;
            case TARGET_HOSTILE -> isHostile;
            default -> isPlayer;
        };
    }

    public static String targetLabel(int targetMode) {
        return switch (Math.clamp(targetMode, TARGET_PLAYERS, TARGET_HOSTILE)) {
            case TARGET_ALL -> "Все существа";
            case TARGET_HOSTILE -> "Враждебные мобы";
            default -> "Только игроки";
        };
    }

    public static String redstoneLabel(int rsMode) {
        return switch (Math.clamp(rsMode, RS_ALWAYS, RS_LOW)) {
            case RS_HIGH -> "При сигнале";
            case RS_LOW -> "Без сигнала";
            default -> "Всегда";
        };
    }

    public static String formatDuration(int ticks) {
        int totalSec = Math.max(0, ticks / 20);
        int mins = totalSec / 60;
        int secs = totalSec % 60;
        return String.format(Locale.ROOT, "%02d:%02d", mins, secs);
    }
}
