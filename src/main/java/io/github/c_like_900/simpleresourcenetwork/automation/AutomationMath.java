package io.github.c_like_900.simpleresourcenetwork.automation;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Set;

/**
 * Pure math, configuration records, energy balance, and safety blacklists for Stage IX Automation Trio: Tick
 * Accelerator ({@code tick_accelerator}), Block Placer ({@code block_placer}), and Block Breaker ({@code
 * block_breaker}).
 */
public final class AutomationMath {
    public static final int RS_ALWAYS = 0;
    public static final int RS_HIGH = 1;
    public static final int RS_LOW = 2;

    public static final int MIN_SPEED_TIER = 1;
    public static final int MAX_SPEED_TIER = 3;

    public static final int MIN_INTERVAL_TICKS = 5;
    public static final int MAX_INTERVAL_TICKS = 60;
    public static final int DEFAULT_INTERVAL_TICKS = 20;

    public static final int ENCHANT_NORMAL = 0;
    public static final int ENCHANT_SILK = 1;
    public static final int ENCHANT_FORTUNE = 2;

    public static final int PLACER_ENERGY_PER_OP = 20;

    private static final Set<String> ACCELERATION_BLACKLIST =
            Set.of(
                    "simple_resource_network:tick_accelerator",
                    "simple_resource_network:controller",
                    "simple_resource_network:antimatter_condenser",
                    "simple_resource_network:matter_synthesizer",
                    "simple_resource_network:spatial_quarry",
                    "minecraft:bedrock",
                    "minecraft:barrier",
                    "minecraft:command_block",
                    "minecraft:repeating_command_block",
                    "minecraft:chain_command_block",
                    "minecraft:structure_block",
                    "minecraft:jigsaw");

    private static final Set<String> UNBREAKABLE_BLACKLIST =
            Set.of(
                    "minecraft:bedrock",
                    "minecraft:barrier",
                    "minecraft:end_portal",
                    "minecraft:end_portal_frame",
                    "minecraft:end_gateway",
                    "minecraft:command_block",
                    "minecraft:repeating_command_block",
                    "minecraft:chain_command_block",
                    "minecraft:structure_block",
                    "minecraft:jigsaw",
                    "minecraft:light",
                    "minecraft:reinforced_deepslate");

    private AutomationMath() {}

    public record TickAcceleratorConfig(int speedTier, int redstoneMode) {
        public static final TickAcceleratorConfig DEFAULT = new TickAcceleratorConfig(1, RS_ALWAYS);

        public TickAcceleratorConfig {
            speedTier = Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(speedTier);
            buf.writeVarInt(redstoneMode);
        }

        public static TickAcceleratorConfig read(FriendlyByteBuf buf) {
            return new TickAcceleratorConfig(buf.readVarInt(), buf.readVarInt());
        }
    }

    public record PlacerConfig(int intervalTicks, int redstoneMode) {
        public static final PlacerConfig DEFAULT = new PlacerConfig(DEFAULT_INTERVAL_TICKS, RS_ALWAYS);

        public PlacerConfig {
            intervalTicks = Math.clamp(intervalTicks, MIN_INTERVAL_TICKS, MAX_INTERVAL_TICKS);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(intervalTicks);
            buf.writeVarInt(redstoneMode);
        }

        public static PlacerConfig read(FriendlyByteBuf buf) {
            return new PlacerConfig(buf.readVarInt(), buf.readVarInt());
        }
    }

    public record BreakerConfig(
            int intervalTicks, boolean matureCropsOnly, int enchantMode, boolean whitelist, int redstoneMode) {
        public static final BreakerConfig DEFAULT =
                new BreakerConfig(DEFAULT_INTERVAL_TICKS, false, ENCHANT_NORMAL, true, RS_ALWAYS);

        public BreakerConfig {
            intervalTicks = Math.clamp(intervalTicks, MIN_INTERVAL_TICKS, MAX_INTERVAL_TICKS);
            enchantMode = Math.clamp(enchantMode, ENCHANT_NORMAL, ENCHANT_FORTUNE);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(intervalTicks);
            buf.writeBoolean(matureCropsOnly);
            buf.writeVarInt(enchantMode);
            buf.writeBoolean(whitelist);
            buf.writeVarInt(redstoneMode);
        }

        public static BreakerConfig read(FriendlyByteBuf buf) {
            return new BreakerConfig(
                    buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt());
        }
    }

    /** Extra ticks executed on top of Minecraft's natural 1 tick (1 -> ×2, 3 -> ×4, 7 -> ×8). */
    public static int extraTicksForTier(int speedTier) {
        return switch (Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER)) {
            case 1 -> 1;
            case 2 -> 3;
            default -> 7;
        };
    }

    public static int totalMultiplier(int speedTier) {
        return 1 + extraTicksForTier(speedTier);
    }

    public static String multiplierLabel(int speedTier) {
        return "×" + totalMultiplier(speedTier);
    }

    /** Progressive FE/tick cost while actively accelerating a valid target block. */
    public static int acceleratorEnergyPerTick(int speedTier) {
        return switch (Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER)) {
            case 1 -> 25;
            case 2 -> 80;
            default -> 220;
        };
    }

    /** FE cost per broken block depending on virtual tool enchantment. */
    public static int breakerEnergyPerBreak(int enchantMode) {
        return switch (Math.clamp(enchantMode, ENCHANT_NORMAL, ENCHANT_FORTUNE)) {
            case ENCHANT_SILK -> 160;
            case ENCHANT_FORTUNE -> 200;
            default -> 40;
        };
    }

    public static boolean isAccelerationBlacklisted(String blockId) {
        return blockId == null || blockId.isEmpty() || ACCELERATION_BLACKLIST.contains(blockId);
    }

    public static boolean isUnbreakableBlockId(String blockId) {
        return blockId == null || blockId.isEmpty() || UNBREAKABLE_BLACKLIST.contains(blockId);
    }

    public static boolean redstoneAllows(int redstoneMode, boolean hasSignal) {
        return switch (redstoneMode) {
            case RS_HIGH -> hasSignal;
            case RS_LOW -> !hasSignal;
            default -> true;
        };
    }

    public static String redstoneLabel(int redstoneMode) {
        return switch (redstoneMode) {
            case RS_HIGH -> "При сигнале";
            case RS_LOW -> "Без сигнала";
            default -> "Всегда";
        };
    }

    public static String enchantLabel(int enchantMode) {
        return switch (Math.clamp(enchantMode, ENCHANT_NORMAL, ENCHANT_FORTUNE)) {
            case ENCHANT_SILK -> "Шёлковое касание";
            case ENCHANT_FORTUNE -> "Удача II";
            default -> "Обычный";
        };
    }
}
