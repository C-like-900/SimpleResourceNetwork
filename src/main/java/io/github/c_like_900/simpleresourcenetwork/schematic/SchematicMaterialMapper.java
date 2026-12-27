package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Translates schematic {@link BlockState} entries into Survival item requirements, two-pass build ordering (solid
 * supports before attached blocks), safe placement states, and world-diff equivalence checks.
 */
public final class SchematicMaterialMapper {
    private SchematicMaterialMapper() {}

    public static boolean isIgnorable(BlockState state) {
        if (state == null || state.isAir()) {
            return true;
        }
        Block block = state.getBlock();
        if (block == Blocks.STRUCTURE_VOID
                || block == Blocks.STRUCTURE_BLOCK
                || block == Blocks.JIGSAW
                || block == Blocks.BARRIER
                || block == Blocks.LIGHT
                || block == Blocks.BEDROCK
                || block == Blocks.COMMAND_BLOCK
                || block == Blocks.CHAIN_COMMAND_BLOCK
                || block == Blocks.REPEATING_COMMAND_BLOCK
                || block == Blocks.END_PORTAL
                || block == Blocks.END_PORTAL_FRAME
                || block == Blocks.END_GATEWAY
                || block == Blocks.NETHER_PORTAL
                || block == Blocks.SPAWNER
                || block == Blocks.TRIAL_SPAWNER
                || block == Blocks.VAULT
                || block == Blocks.REINFORCED_DEEPSLATE) {
            return true;
        }
        return block instanceof LiquidBlock || block instanceof PistonHeadBlock || block instanceof MovingPistonBlock;
    }

    /** Multi-block upper/head parts are placed automatically when placing their primary lower/foot part. */
    public static boolean isSecondaryMultiPart(BlockState state) {
        if (state == null) {
            return false;
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return true;
        }
        return state.hasProperty(BlockStateProperties.BED_PART)
                && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
    }

    public static boolean isBuildable(BlockState state) {
        return !isIgnorable(state) && !isSecondaryMultiPart(state) && !requiredItemFor(state).isEmpty();
    }

    /**
     * Returns the Survival item cost for placing {@code state}, or {@link ItemStack#EMPTY} if unbuildable/free part.
     */
    public static ItemStack requiredItemFor(BlockState state) {
        if (state == null || isIgnorable(state) || isSecondaryMultiPart(state)) {
            return ItemStack.EMPTY;
        }
        Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        int count = 1;
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
            count = 2;
        } else if (state.hasProperty(BlockStateProperties.CANDLES)) {
            count = Math.max(1, state.getValue(BlockStateProperties.CANDLES));
        } else if (state.hasProperty(BlockStateProperties.PICKLES)) {
            count = Math.max(1, state.getValue(BlockStateProperties.PICKLES));
        } else if (state.hasProperty(BlockStateProperties.LAYERS)) {
            count = Math.max(1, state.getValue(BlockStateProperties.LAYERS));
        } else if (state.hasProperty(BlockStateProperties.FLOWER_AMOUNT)) {
            count = Math.max(1, state.getValue(BlockStateProperties.FLOWER_AMOUNT));
        }
        return new ItemStack(item, count);
    }

    /** Removes free waterlogging when placing blocks in Survival so schematics cannot conjure infinite water. */
    public static BlockState sanitizeForPlacement(BlockState state) {
        if (state == null) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return state;
    }

    /** Pass 0 places structural/supporting blocks; Pass 1 places torches, redstone, doors, rails, carpets, signs. */
    public static int placementPass(BlockState state) {
        if (state == null) {
            return 0;
        }
        Block block = state.getBlock();
        if (!state.blocksMotion()
                || block instanceof DoorBlock
                || block instanceof BedBlock
                || block instanceof BaseRailBlock
                || block instanceof CarpetBlock
                || block instanceof DiodeBlock
                || block instanceof RedStoneWireBlock
                || block instanceof LanternBlock
                || block instanceof LadderBlock
                || block instanceof SignBlock
                || block instanceof AbstractBannerBlock) {
            return 1;
        }
        return 0;
    }

    /** Compares an existing world state against a target blueprint state while ignoring live redstone excitation. */
    public static boolean statesEquivalent(BlockState existing, BlockState target) {
        if (existing == null || target == null) {
            return false;
        }
        if (existing.equals(target)) {
            return true;
        }
        if (existing.getBlock() != target.getBlock()) {
            return false;
        }
        BlockState a = stripTransientProperties(existing);
        BlockState b = stripTransientProperties(target);
        return a.equals(b);
    }

    private static BlockState stripTransientProperties(BlockState state) {
        BlockState out = state;
        if (out.hasProperty(BlockStateProperties.WATERLOGGED)) {
            out = out.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        if (out.hasProperty(BlockStateProperties.POWER)) {
            out = out.setValue(BlockStateProperties.POWER, 0);
        }
        if (out.hasProperty(BlockStateProperties.POWERED)) {
            out = out.setValue(BlockStateProperties.POWERED, false);
        }
        if (out.getBlock() instanceof RedstoneLampBlock && out.hasProperty(BlockStateProperties.LIT)) {
            out = out.setValue(BlockStateProperties.LIT, false);
        }
        return out;
    }
}
