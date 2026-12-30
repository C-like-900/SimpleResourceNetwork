package io.github.c_like_900.simpleresourcenetwork.redstone;

import io.github.c_like_900.simpleresourcenetwork.block.CableBlock;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Network-controlled Redstone Beacon (Редстоун-маячок): mounts onto any face, connects to network cables, and emits
 * configurable redstone signals (toggle or timed pulse, strength 1–15) triggered from touch Monitor buttons.
 */
public final class RedstoneBeaconBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        SHAPES.put(Direction.DOWN, Shapes.or(Block.box(3, 0, 3, 13, 3, 13), Block.box(5, 3, 5, 11, 10, 11)));
        SHAPES.put(Direction.UP, Shapes.or(Block.box(3, 13, 3, 13, 16, 13), Block.box(5, 6, 5, 11, 13, 11)));
        SHAPES.put(Direction.NORTH, Shapes.or(Block.box(3, 3, 0, 13, 13, 3), Block.box(5, 5, 3, 11, 11, 10)));
        SHAPES.put(Direction.SOUTH, Shapes.or(Block.box(3, 3, 13, 13, 13, 16), Block.box(5, 5, 6, 11, 11, 13)));
        SHAPES.put(Direction.WEST, Shapes.or(Block.box(0, 3, 3, 3, 13, 13), Block.box(3, 5, 5, 10, 11, 11)));
        SHAPES.put(Direction.EAST, Shapes.or(Block.box(13, 3, 3, 16, 13, 13), Block.box(6, 5, 5, 13, 11, 11)));
    }

    public RedstoneBeaconBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite()).setValue(POWERED, false);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.getOrDefault(state.getValue(FACING), Shapes.block());
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            @Nullable net.minecraft.world.level.redstone.Orientation orientation,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, orientation, movedByPiston);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof RedstoneBeaconBlockEntity beacon) {
            beacon.onNeighborRedstoneChanged();
        }
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (!state.getValue(POWERED)) {
            return 0;
        }
        if (level.getBlockEntity(pos) instanceof RedstoneBeaconBlockEntity beacon) {
            return beacon.getEffectiveSignal();
        }
        return 15;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (!state.getValue(POWERED)) {
            return 0;
        }
        return direction == state.getValue(FACING).getOpposite() ? getSignal(state, level, pos, direction) : 0;
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()
                && placer instanceof Player player
                && level.getBlockEntity(pos) instanceof RedstoneBeaconBlockEntity beacon) {
            beacon.setOwner(player.getUUID());
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock())) {
            refreshAdjacentCables(level, pos);
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (state.getValue(POWERED)) {
            level.updateNeighborsAt(pos, this);
            level.updateNeighborsAt(pos.relative(state.getValue(FACING)), this);
        }
        refreshAdjacentCables(level, pos);
        for (Direction side : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(side));
        }
    }

    private static void refreshAdjacentCables(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            BlockState nState = level.getBlockState(neighbor);
            if (nState.getBlock() instanceof CableBlock cable) {
                level.setBlock(neighbor, cable.makeConnections(level, neighbor), 3);
            }
        }
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof RedstoneBeaconBlockEntity beacon) {
            serverPlayer.openMenu(beacon, beacon::writeOpeningData);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedstoneBeaconBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == RedstoneFeature.BLOCK_ENTITY.get()
                ? (lvl, pos, st, be) -> ((RedstoneBeaconBlockEntity) be).serverTick()
                : null;
    }
}
