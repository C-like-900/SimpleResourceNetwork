package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

/**
 * Autocrafter (Автокрафтер) block. Crafted using Minecraft 1.21's vanilla Crafter. Connected to the network to execute
 * automated crafting jobs.
 */
public class CrafterBlock extends Block implements EntityBlock {
    private static final int MAX_REDSTONE_SIGNAL = 15;

    public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;
    public static final BooleanProperty CRAFTING = BooleanProperty.create("crafting");

    public CrafterBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CRAFTING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CRAFTING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getNearestLookingDirection().getOpposite())
                .setValue(CRAFTING, false);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        NetworkGraph.findControllerAndRebuild(level, pos);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getSignal(
            BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, Direction direction) {
        if (level.getBlockEntity(pos) instanceof CrafterBlockEntity be) {
            if (be.isEmittingRedstone()) {
                return MAX_REDSTONE_SIGNAL;
            }
        }
        return 0;
    }

    @Override
    public int getDirectSignal(
            BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Override
    public void destroy(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CrafterBlockEntity crafterBe) {
            crafterBe.dropContents();
        }
        super.destroy(level, pos, state);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CrafterBlockEntity crafterBe) {
            if (!player.isCreative()) {
                crafterBe.dropContents();
            } else {
                crafterBe.cancelCraft();
                for (int i = 0; i < crafterBe.getPatternInventory().getSlots(); i++) {
                    crafterBe.getPatternInventory().setStackInSlot(i, ItemStack.EMPTY);
                }
                for (int i = 0; i < crafterBe.getReturnInventory().getSlots(); i++) {
                    crafterBe.getReturnInventory().setStackInSlot(i, ItemStack.EMPTY);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }

    @Override
    protected InteractionResult useItemOn(
            net.minecraft.world.item.ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            net.minecraft.world.InteractionHand hand,
            BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        return useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof CrafterBlockEntity crafterBe) {
                crafterBe.invalidateCraftingCables();
                serverPlayer.openMenu(
                        crafterBe,
                        buf -> {
                            buf.writeBlockPos(pos);
                            java.util.List<CrafterBlockEntity.ReferencedPatternRecord> refs =
                                    crafterBe.getReferencedPatternRecords();
                            buf.writeVarInt(refs.size());
                            for (CrafterBlockEntity.ReferencedPatternRecord ref : refs) {
                                buf.writeBlockPos(ref.sourcePos());
                                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, ref.patternStack());
                            }
                        });
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            @Nullable net.minecraft.world.level.redstone.Orientation orientation,
            boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, orientation, isMoving);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CrafterBlockEntity crafterBe) {
            crafterBe.invalidateCraftingCables();
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrafterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) {
            return null;
        }
        return blockEntityType == ModBlockEntities.CRAFTER.get()
                ? (lvl, pos, st, be) -> ((CrafterBlockEntity) be).serverTick()
                : null;
    }
}
