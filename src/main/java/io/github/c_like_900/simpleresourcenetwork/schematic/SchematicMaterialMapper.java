package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;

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

    /** Removes free waterlogging and marks placed leaves persistent so schematic builds never decay or dupe water. */
    public static BlockState sanitizeForPlacement(BlockState state) {
        if (state == null) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        if (state.getBlock() instanceof LeavesBlock && state.hasProperty(BlockStateProperties.PERSISTENT)) {
            state = state.setValue(BlockStateProperties.PERSISTENT, true);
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

    /**
     * Context-aware equivalence check used by the Matter Projector and 3D hologram diff. In addition to {@link
     * #statesEquivalent}, treats {@code minecraft:dirt} under a light-blocking/solid block as equivalent to
     * grass/mycelium/path/farmland so random grass decay under walls never causes progress to count backwards.
     */
    public static boolean statesEquivalentAt(Level level, BlockPos pos, BlockState existing, BlockState target) {
        if (statesEquivalent(existing, target)) {
            return true;
        }
        if (level != null
                && pos != null
                && existing != null
                && target != null
                && existing.is(Blocks.DIRT)
                && decaysToDirtUnderSolid(target)) {
            BlockPos abovePos = pos.above();
            if (level.isLoaded(abovePos)) {
                BlockState above = level.getBlockState(abovePos);
                if (above.isSolidRender()
                        || above.isFaceSturdy(level, abovePos, Direction.DOWN)
                        || above.getBlock() instanceof LiquidBlock) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean decaysToDirtUnderSolid(BlockState state) {
        Block block = state.getBlock();
        return block == Blocks.GRASS_BLOCK
                || block == Blocks.MYCELIUM
                || block == Blocks.DIRT_PATH
                || block == Blocks.FARMLAND;
    }

    /**
     * Compares an existing world state against a target blueprint state while ignoring transient neighbor properties.
     */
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
        if (out.hasProperty(BlockStateProperties.SNOWY)) {
            out = out.setValue(BlockStateProperties.SNOWY, false);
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
        if (out.getBlock() instanceof LeavesBlock) {
            if (out.hasProperty(BlockStateProperties.DISTANCE)) {
                out = out.setValue(BlockStateProperties.DISTANCE, 7);
            }
            if (out.hasProperty(BlockStateProperties.PERSISTENT)) {
                out = out.setValue(BlockStateProperties.PERSISTENT, true);
            }
        }
        if (out.getBlock() instanceof CrossCollisionBlock) {
            if (out.hasProperty(BlockStateProperties.NORTH)) {
                out = out.setValue(BlockStateProperties.NORTH, false);
            }
            if (out.hasProperty(BlockStateProperties.SOUTH)) {
                out = out.setValue(BlockStateProperties.SOUTH, false);
            }
            if (out.hasProperty(BlockStateProperties.EAST)) {
                out = out.setValue(BlockStateProperties.EAST, false);
            }
            if (out.hasProperty(BlockStateProperties.WEST)) {
                out = out.setValue(BlockStateProperties.WEST, false);
            }
        }
        if (out.getBlock() instanceof WallBlock) {
            if (out.hasProperty(BlockStateProperties.NORTH_WALL)) {
                out = out.setValue(BlockStateProperties.NORTH_WALL, WallSide.NONE);
            }
            if (out.hasProperty(BlockStateProperties.SOUTH_WALL)) {
                out = out.setValue(BlockStateProperties.SOUTH_WALL, WallSide.NONE);
            }
            if (out.hasProperty(BlockStateProperties.EAST_WALL)) {
                out = out.setValue(BlockStateProperties.EAST_WALL, WallSide.NONE);
            }
            if (out.hasProperty(BlockStateProperties.WEST_WALL)) {
                out = out.setValue(BlockStateProperties.WEST_WALL, WallSide.NONE);
            }
            if (out.hasProperty(BlockStateProperties.UP)) {
                out = out.setValue(BlockStateProperties.UP, true);
            }
        }
        if (out.getBlock() instanceof StairBlock && out.hasProperty(BlockStateProperties.STAIRS_SHAPE)) {
            out = out.setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.STRAIGHT);
        }
        return out;
    }
}
