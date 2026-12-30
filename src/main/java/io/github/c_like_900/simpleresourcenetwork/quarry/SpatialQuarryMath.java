package io.github.c_like_900.simpleresourcenetwork.quarry;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Set;

/**
 * Pure math, balance curves, trash/ore classification, and configuration record for Stage X — Clean Spatial Quarry
 * ({@code spatial_quarry}). Deliberately balanced slow default cadence (30 ticks/block) with steep FE scaling and
 * field-link tax so survival progression stays fair.
 */
public final class SpatialQuarryMath {
    public static final int MODE_CLEAN_REPLACE = 0;
    public static final int MODE_FULL_EXCAVATE = 1;

    public static final int MIN_RADIUS = 8;
    public static final int MAX_RADIUS = 32;
    public static final int DEFAULT_RADIUS = 12;

    public static final int MIN_SPEED_TIER = 1;
    public static final int MAX_SPEED_TIER = 3;

    public static final int ENCHANT_NORMAL = AutomationMath.ENCHANT_NORMAL;
    public static final int ENCHANT_SILK = AutomationMath.ENCHANT_SILK;
    public static final int ENCHANT_FORTUNE = AutomationMath.ENCHANT_FORTUNE;

    public static final int RS_ALWAYS = AutomationMath.RS_ALWAYS;
    public static final int RS_HIGH = AutomationMath.RS_HIGH;
    public static final int RS_LOW = AutomationMath.RS_LOW;

    private static final Set<String> TRASH_BLOCKS =
            Set.of(
                    "minecraft:stone",
                    "minecraft:deepslate",
                    "minecraft:cobblestone",
                    "minecraft:cobbled_deepslate",
                    "minecraft:dirt",
                    "minecraft:coarse_dirt",
                    "minecraft:grass_block",
                    "minecraft:gravel",
                    "minecraft:sand",
                    "minecraft:red_sand",
                    "minecraft:sandstone",
                    "minecraft:tuff",
                    "minecraft:granite",
                    "minecraft:diorite",
                    "minecraft:andesite",
                    "minecraft:calcite",
                    "minecraft:netherrack",
                    "minecraft:basalt",
                    "minecraft:blackstone",
                    "minecraft:soul_sand",
                    "minecraft:soul_soil",
                    "minecraft:end_stone");

    private static final Set<String> EXTRA_VALUABLES =
            Set.of(
                    "minecraft:ancient_debris",
                    "minecraft:raw_iron_block",
                    "minecraft:raw_copper_block",
                    "minecraft:raw_gold_block",
                    "minecraft:amethyst_cluster",
                    "minecraft:glowstone",
                    "minecraft:gilded_blackstone");

    private SpatialQuarryMath() {}

    public record QuarryConfig(
            int radius,
            int mode,
            int speedTier,
            int enchantMode,
            boolean skipTrash,
            boolean showBounds,
            int redstoneMode) {
        public static final QuarryConfig DEFAULT =
                new QuarryConfig(DEFAULT_RADIUS, MODE_CLEAN_REPLACE, 1, ENCHANT_NORMAL, true, true, RS_ALWAYS);

        public QuarryConfig {
            radius = Math.clamp(radius, MIN_RADIUS, MAX_RADIUS);
            mode = Math.clamp(mode, MODE_CLEAN_REPLACE, MODE_FULL_EXCAVATE);
            speedTier = Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER);
            enchantMode = Math.clamp(enchantMode, ENCHANT_NORMAL, ENCHANT_FORTUNE);
            redstoneMode = Math.clamp(redstoneMode, RS_ALWAYS, RS_LOW);
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(radius);
            buf.writeVarInt(mode);
            buf.writeVarInt(speedTier);
            buf.writeVarInt(enchantMode);
            buf.writeBoolean(skipTrash);
            buf.writeBoolean(showBounds);
            buf.writeVarInt(redstoneMode);
        }

        public static QuarryConfig read(FriendlyByteBuf buf) {
            return new QuarryConfig(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readVarInt());
        }
    }

    /** Ticks between mined blocks: Tier 1 = 30t (slow base), Tier 2 = 15t, Tier 3 = 6t. */
    public static int ticksPerBlock(int speedTier) {
        return switch (Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER)) {
            case 1 -> 30;
            case 2 -> 15;
            default -> 6;
        };
    }

    public static int baseEnergyPerBlock(int speedTier) {
        return switch (Math.clamp(speedTier, MIN_SPEED_TIER, MAX_SPEED_TIER)) {
            case 1 -> 350;
            case 2 -> 700;
            default -> 1_400;
        };
    }

    public static int enchantEnergySurcharge(int enchantMode) {
        return switch (Math.clamp(enchantMode, ENCHANT_NORMAL, ENCHANT_FORTUNE)) {
            case ENCHANT_SILK -> 400;
            case ENCHANT_FORTUNE -> 450;
            default -> 0;
        };
    }

    public static int totalEnergyPerBlock(int speedTier, int enchantMode, int taxMultiplier) {
        int mult = Math.max(1, taxMultiplier);
        return (baseEnergyPerBlock(speedTier) + enchantEnergySurcharge(enchantMode)) * mult;
    }

    public static boolean isTrashBlockId(String blockId) {
        return blockId != null && TRASH_BLOCKS.contains(blockId);
    }

    public static boolean isValuableOreId(String blockId) {
        if (blockId == null || blockId.isEmpty()) {
            return false;
        }
        return blockId.contains("_ore") || blockId.endsWith(":ore") || EXTRA_VALUABLES.contains(blockId);
    }

    public static String modeLabel(int mode) {
        return mode == MODE_FULL_EXCAVATE ? "Полная выработка" : "Чистая добыча (замещение)";
    }

    public static String speedLabel(int speedTier) {
        int t = ticksPerBlock(speedTier);
        return "Темп: 1 бл/" + t + "т";
    }
}
