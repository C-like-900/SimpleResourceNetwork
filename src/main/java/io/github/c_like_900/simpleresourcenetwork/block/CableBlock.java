package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/** 8x8 chunky industrial resource pipe inspired by Create / Vanilla-Tech aesthetics. */
public class CableBlock extends Block implements EntityBlock {
    public enum CableType implements net.minecraft.util.StringRepresentable {
        STRAIGHT_X("straight_x"),
        STRAIGHT_Y("straight_y"),
        STRAIGHT_Z("straight_z"),
        JUNCTION("junction");

        private final String name;

        CableType(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    public static final BooleanProperty NORTH = PipeBlock.NORTH;
    public static final BooleanProperty EAST = PipeBlock.EAST;
    public static final BooleanProperty SOUTH = PipeBlock.SOUTH;
    public static final BooleanProperty WEST = PipeBlock.WEST;
    public static final BooleanProperty UP = PipeBlock.UP;
    public static final BooleanProperty DOWN = PipeBlock.DOWN;
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<CableType> CORE_TYPE =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("core_type", CableType.class);

    public static final Map<Direction, BooleanProperty> PROPERTY_BY_DIRECTION = new EnumMap<>(Direction.class);

    static {
        PROPERTY_BY_DIRECTION.put(Direction.NORTH, NORTH);
        PROPERTY_BY_DIRECTION.put(Direction.SOUTH, SOUTH);
        PROPERTY_BY_DIRECTION.put(Direction.EAST, EAST);
        PROPERTY_BY_DIRECTION.put(Direction.WEST, WEST);
        PROPERTY_BY_DIRECTION.put(Direction.UP, UP);
        PROPERTY_BY_DIRECTION.put(Direction.DOWN, DOWN);
    }

    // 8x8x8 Center Core (coordinates from 4 to 12)
    private static final VoxelShape CORE_SHAPE = Block.box(4, 4, 4, 12, 12, 12);
    private static final Map<Direction, VoxelShape> ARM_SHAPES = new EnumMap<>(Direction.class);

    static {
        ARM_SHAPES.put(Direction.DOWN, Block.box(4, 0, 4, 12, 4, 12));
        ARM_SHAPES.put(Direction.UP, Block.box(4, 12, 4, 12, 16, 12));
        ARM_SHAPES.put(Direction.NORTH, Block.box(4, 4, 0, 12, 12, 4));
        ARM_SHAPES.put(Direction.SOUTH, Block.box(4, 4, 12, 12, 12, 16));
        ARM_SHAPES.put(Direction.WEST, Block.box(0, 4, 4, 4, 12, 12));
        ARM_SHAPES.put(Direction.EAST, Block.box(12, 4, 4, 16, 12, 12));
    }

    public CableBlock(Properties properties) {
        super(properties);
        registerDefaultState(
                this.stateDefinition
                        .any()
                        .setValue(NORTH, false)
                        .setValue(SOUTH, false)
                        .setValue(EAST, false)
                        .setValue(WEST, false)
                        .setValue(UP, false)
                        .setValue(DOWN, false)
                        .setValue(CORE_TYPE, CableType.JUNCTION));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, CORE_TYPE);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE_SHAPE;
        for (Direction dir : Direction.values()) {
            if (state.getValue(PROPERTY_BY_DIRECTION.get(dir))) {
                shape = Shapes.or(shape, ARM_SHAPES.get(dir));
            }
        }
        return shape;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return makeConnections(context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess tickAccess,
            BlockPos pos,
            Direction direction,
            BlockPos neighborPos,
            BlockState neighborState,
            RandomSource random) {
        return makeConnections(level, pos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock())) {
            BlockState connected = makeConnections(level, pos);
            if (!connected.equals(state)) {
                level.setBlock(pos, connected, 3);
            }
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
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
        BlockState connected = makeConnections(level, pos);
        if (!connected.equals(state)) {
            level.setBlock(pos, connected, 3);
        }
    }

    public BlockState makeConnections(BlockGetter level, BlockPos pos) {
        BlockState state = defaultBlockState();
        int count = 0;
        for (Direction dir : Direction.values()) {
            boolean connects = canConnectTo(level, pos.relative(dir), dir);
            state = state.setValue(PROPERTY_BY_DIRECTION.get(dir), connects);
            if (connects) {
                count++;
            }
        }

        boolean north = state.getValue(NORTH);
        boolean south = state.getValue(SOUTH);
        boolean east = state.getValue(EAST);
        boolean west = state.getValue(WEST);
        boolean up = state.getValue(UP);
        boolean down = state.getValue(DOWN);

        boolean zAxis = north && south;
        boolean xAxis = east && west;
        boolean yAxis = up && down;

        CableType type = CableType.JUNCTION;
        if (zAxis && !xAxis && !yAxis) {
            type = CableType.STRAIGHT_Z;
        } else if (xAxis && !zAxis && !yAxis) {
            type = CableType.STRAIGHT_X;
        } else if (yAxis && !zAxis && !xAxis) {
            type = CableType.STRAIGHT_Y;
        }
        return state.setValue(CORE_TYPE, type);
    }

    private boolean canConnectTo(BlockGetter level, BlockPos neighborPos, Direction direction) {
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof CableBlock) {
            return true;
        }
        if (neighborState.getBlock() instanceof LogisticPipeBlock) {
            return !(level.getBlockEntity(neighborPos) instanceof LogisticPipeBlockEntity pipe)
                    || !pipe.isSideDisconnected(direction.getOpposite());
        }
        BlockEntity be = level.getBlockEntity(neighborPos);
        if (be instanceof INetworkNode node) {
            return node.canConnectOnSide(direction.getOpposite());
        }
        if (neighborState.getBlock() instanceof ImportBusBlock) {
            return neighborState.getValue(ImportBusBlock.FACING).getOpposite() == direction.getOpposite();
        }
        if (neighborState.getBlock() instanceof ExportBusBlock) {
            return neighborState.getValue(ExportBusBlock.FACING).getOpposite() == direction.getOpposite();
        }
        if (neighborState.getBlock() instanceof StorageBusBlock) {
            return neighborState.getValue(StorageBusBlock.FACING).getOpposite() == direction.getOpposite();
        }
        if (neighborState.getBlock() instanceof ControllerBlock
                || neighborState.getBlock() instanceof GridBlock
                || neighborState.getBlock() instanceof CrafterBlock
                || neighborState.getBlock() instanceof PatternStorageBlock
                || neighborState.getBlock() instanceof PatternTerminalBlock
                || neighborState.getBlock() instanceof AutocraftTerminalBlock) {
            return true;
        }
        return false;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CableBlockEntity(pos, state);
    }
}
