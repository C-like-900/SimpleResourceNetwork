package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * Pure, unit-testable math &amp; configuration for both the Spawn Suppressor (Подавитель спавна) and the Pheromone
 * Spawner Modulator (Модулятор спавнера).
 */
public final class SpawnControlMath {
    public static final int MIN_SUPPRESSOR_RADIUS = 16;
    public static final int MAX_SUPPRESSOR_RADIUS = 128;
    public static final int DEFAULT_SUPPRESSOR_RADIUS = 32;

    public static final int FILTER_HOSTILE = 0;
    public static final int FILTER_PHANTOMS = 1;
    public static final int FILTER_ALL = 2;

    public static final int RS_ALWAYS = 0;
    public static final int RS_HIGH = 1;
    public static final int RS_LOW = 2;

    public static final int MAX_SPEED_LEVEL = 3;
    public static final int MAX_EXTRA_MOBS = 4;
    public static final int BASE_MOBS_PER_CYCLE = 2;
    public static final int NO_AI_XP_PER_MOB = 20;

    private SpawnControlMath() {}

    public record SuppressorConfig(int radius, int filterMode, int redstoneMode, boolean showBounds) {
        public static final SuppressorConfig DEFAULT =
                new SuppressorConfig(DEFAULT_SUPPRESSOR_RADIUS, FILTER_HOSTILE, RS_ALWAYS, false);

        public SuppressorConfig {
            radius = Math.clamp(radius, MIN_SUPPRESSOR_RADIUS, MAX_SUPPRESSOR_RADIUS);
            filterMode = Math.clamp(filterMode, FILTER_HOSTILE, FILTER_ALL);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(radius);
            buf.writeVarInt(filterMode);
            buf.writeVarInt(redstoneMode);
            buf.writeBoolean(showBounds);
        }

        public static SuppressorConfig read(RegistryFriendlyByteBuf buf) {
            return new SuppressorConfig(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }
    }

    public record ModulatorConfig(
            int speedLevel,
            int extraMobs,
            boolean ignoreConditions,
            boolean noAi,
            boolean weakened,
            boolean silent,
            int redstoneMode) {
        public static final ModulatorConfig DEFAULT = new ModulatorConfig(0, 0, false, false, false, false, RS_ALWAYS);

        public ModulatorConfig {
            speedLevel = Math.clamp(speedLevel, 0, MAX_SPEED_LEVEL);
            extraMobs = Math.clamp(extraMobs, 0, MAX_EXTRA_MOBS);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(speedLevel);
            buf.writeVarInt(extraMobs);
            buf.writeBoolean(ignoreConditions);
            buf.writeBoolean(noAi);
            buf.writeBoolean(weakened);
            buf.writeBoolean(silent);
            buf.writeVarInt(redstoneMode);
        }

        public static ModulatorConfig read(RegistryFriendlyByteBuf buf) {
            return new ModulatorConfig(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readVarInt());
        }
    }

    public static int suppressorDrainPerTick(int radius) {
        int r = Math.clamp(radius, MIN_SUPPRESSOR_RADIUS, MAX_SUPPRESSOR_RADIUS);
        return 12 + r;
    }

    public static boolean redstoneAllows(int redstoneMode, boolean hasRedstoneSignal) {
        return switch (redstoneMode) {
            case RS_HIGH -> hasRedstoneSignal;
            case RS_LOW -> !hasRedstoneSignal;
            default -> true;
        };
    }

    public static boolean shouldSuppressMob(int filterMode, boolean isHostile, boolean isPhantom) {
        return switch (filterMode) {
            case FILTER_PHANTOMS -> isPhantom;
            case FILTER_ALL -> true;
            default -> isHostile;
        };
    }

    public static boolean insideCubeRadius(
            double sx, double sy, double sz, double mx, double my, double mz, int radius) {
        return Math.abs(mx - sx) <= radius && Math.abs(my - sy) <= radius && Math.abs(mz - sz) <= radius;
    }

    public static int cycleIntervalTicks(int speedLevel) {
        return switch (Math.clamp(speedLevel, 0, MAX_SPEED_LEVEL)) {
            case 1 -> 150;
            case 2 -> 90;
            case 3 -> 45;
            default -> 240;
        };
    }

    public static int totalMobsPerCycle(int extraMobs) {
        return BASE_MOBS_PER_CYCLE + Math.clamp(extraMobs, 0, MAX_EXTRA_MOBS);
    }

    public static int cycleEnergyCost(ModulatorConfig cfg) {
        int base = 40 + cfg.speedLevel() * 20 + cfg.extraMobs() * 15;
        if (cfg.ignoreConditions()) {
            base += 60;
        }
        if (cfg.silent()) {
            base += 40;
        }
        if (cfg.noAi()) {
            base += 80;
        }
        return base;
    }

    public static int sugarCost(ModulatorConfig cfg) {
        return cfg.speedLevel();
    }

    public static int rottenFleshCost(ModulatorConfig cfg) {
        return cfg.extraMobs() * 2;
    }

    public static int redstoneCost(ModulatorConfig cfg) {
        return cfg.ignoreConditions() ? 2 : 0;
    }

    public static int noAiXpCost(ModulatorConfig cfg, int mobCount) {
        return cfg.noAi() ? Math.max(1, mobCount) * NO_AI_XP_PER_MOB : 0;
    }

    public static int spiderEyeCost(ModulatorConfig cfg) {
        return cfg.weakened() ? 1 : 0;
    }

    public static String filterLabel(int filterMode) {
        return switch (filterMode) {
            case FILTER_PHANTOMS -> "Только фантомы";
            case FILTER_ALL -> "Все мобы";
            default -> "Враждебные";
        };
    }

    public static String redstoneLabel(int mode) {
        return switch (mode) {
            case RS_HIGH -> "Вкл при RS";
            case RS_LOW -> "Выкл при RS";
            default -> "Всегда";
        };
    }
}
