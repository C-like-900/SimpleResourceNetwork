package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.block.CableBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ControllerBlock;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Autonomous logistic pipe block (6x6 sleek profile visually distinct from the 8x8 network cable). Supports eight
 * {@link PipeType} variants with automatic channel-aware branching from the Universal Pipe, Wrench-only configuration,
 * and controller progression sync on network-cable contact.
 */
public final class LogisticPipeBlock extends Block implements EntityBlock {
    public static final BooleanProperty NORTH = PipeBlock.NORTH;
    public static final BooleanProperty EAST = PipeBlock.EAST;
    public static final BooleanProperty SOUTH = PipeBlock.SOUTH;
    public static final BooleanProperty WEST = PipeBlock.WEST;
    public static final BooleanProperty UP = PipeBlock.UP;
    public static final BooleanProperty DOWN = PipeBlock.DOWN;

    public static final Map<Direction, BooleanProperty> PROPERTY_BY_DIRECTION = new EnumMap<>(Direction.class);

    static {
        PROPERTY_BY_DIRECTION.put(Direction.NORTH, NORTH);
        PROPERTY_BY_DIRECTION.put(Direction.SOUTH, SOUTH);
        PROPERTY_BY_DIRECTION.put(Direction.EAST, EAST);
        PROPERTY_BY_DIRECTION.put(Direction.WEST, WEST);
        PROPERTY_BY_DIRECTION.put(Direction.UP, UP);
        PROPERTY_BY_DIRECTION.put(Direction.DOWN, DOWN);
    }

    // 6x6x6 core (5..11) — visually sleeker and clearly distinct from 8x8 network cables
    private static final VoxelShape CORE_SHAPE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARM_SHAPES = new EnumMap<>(Direction.class);

    static {
        ARM_SHAPES.put(Direction.DOWN, Block.box(5, 0, 5, 11, 5, 11));
        ARM_SHAPES.put(Direction.UP, Block.box(5, 11, 5, 11, 16, 11));
        ARM_SHAPES.put(Direction.NORTH, Block.box(5, 5, 0, 11, 11, 5));
        ARM_SHAPES.put(Direction.SOUTH, Block.box(5, 5, 11, 11, 11, 16));
        ARM_SHAPES.put(Direction.WEST, Block.box(0, 5, 5, 5, 11, 11));
        ARM_SHAPES.put(Direction.EAST, Block.box(11, 5, 5, 16, 11, 11));
    }

    private final PipeType pipeType;

    public LogisticPipeBlock(PipeType pipeType, Properties properties) {
        super(properties);
        this.pipeType = pipeType;
        registerDefaultState(
                this.stateDefinition
                        .any()
                        .setValue(NORTH, false)
                        .setValue(SOUTH, false)
                        .setValue(EAST, false)
                        .setValue(WEST, false)
                        .setValue(UP, false)
                        .setValue(DOWN, false));
    }

    public PipeType getPipeType() {
        return pipeType;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN);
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
                level.setBlock(pos, connected, Block.UPDATE_ALL);
            }
            if (!level.isClientSide()) {
                rebuildNearbyNetworks(level, pos);
            }
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        rebuildNearbyNetworks(level, pos);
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
        refreshConnections(level, pos);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipe) {
            pipe.syncToClient();
        }
    }

    public void refreshConnections(Level level, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        if (!current.is(this)) {
            return;
        }
        BlockState updated = makeConnections(level, pos);
        if (!updated.equals(current)) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
    }

    public BlockState makeConnections(BlockGetter level, BlockPos pos) {
        BlockState state = defaultBlockState();
        LogisticPipeBlockEntity self = level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipe ? pipe : null;
        for (Direction dir : Direction.values()) {
            boolean connects =
                    (self == null || !self.isSideDisconnected(dir)) && canConnectTo(level, pos.relative(dir), dir);
            state = state.setValue(PROPERTY_BY_DIRECTION.get(dir), connects);
        }
        return state;
    }

    public boolean canConnectTo(BlockGetter level, BlockPos neighborPos, Direction directionFromPipe) {
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof LogisticPipeBlock neighborPipeBlock) {
            if (!pipeType.connectsTo(neighborPipeBlock.getPipeType())) {
                return false;
            }
            if (level.getBlockEntity(neighborPos) instanceof LogisticPipeBlockEntity neighborBe
                    && neighborBe.isSideDisconnected(directionFromPipe.getOpposite())) {
                return false;
            }
            return true;
        }
        if (isNetworkSyncNeighbor(neighborState)) {
            return true;
        }
        if (level instanceof Level realLevel) {
            return PipeResourceAdapter.supportsAny(realLevel, neighborPos, directionFromPipe.getOpposite(), pipeType);
        }
        return false;
    }

    public static boolean isNetworkSyncNeighbor(BlockState state) {
        return state.getBlock() instanceof CableBlock || state.getBlock() instanceof ControllerBlock;
    }

    /**
     * Returns true ONLY when {@code face} of the pipe at {@code pos} is actively connected to a compatible functional
     * block (container, machine, tank, energy storage, etc.) — never to air, another logistic pipe, a network cable, or
     * a Wrench-disconnected seam.
     */
    public static boolean isConfigurableEndpoint(Level level, BlockPos pos, Direction face, PipeType pipeType) {
        if (level == null || pos == null || face == null || pipeType == null || !level.isLoaded(pos)) {
            return false;
        }
        if (level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipe && pipe.isSideDisconnected(face)) {
            return false;
        }
        BlockPos neighborPos = pos.relative(face);
        if (!level.isLoaded(neighborPos)) {
            return false;
        }
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.getBlock() instanceof LogisticPipeBlock || neighborState.getBlock() instanceof CableBlock) {
            return false;
        }
        return PipeResourceAdapter.supportsAny(level, neighborPos, face.getOpposite(), pipeType);
    }

    /**
     * Resolves a configurable functional-block face for Ctrl + RMB with the Wrench, or returns {@code null} when the
     * clicked arm / pipe has no attached functional block to configure.
     */
    public static @Nullable Direction resolveConfigurableFace(
            Level level, BlockPos pos, Vec3 hitLocation, Direction clickedFace, PipeType pipeType) {
        double lx = hitLocation.x - pos.getX();
        double ly = hitLocation.y - pos.getY();
        double lz = hitLocation.z - pos.getZ();

        Direction armDir = null;
        if (lx < 5.0 / 16.0 - 1e-3) {
            armDir = Direction.WEST;
        } else if (lx > 11.0 / 16.0 + 1e-3) {
            armDir = Direction.EAST;
        } else if (ly < 5.0 / 16.0 - 1e-3) {
            armDir = Direction.DOWN;
        } else if (ly > 11.0 / 16.0 + 1e-3) {
            armDir = Direction.UP;
        } else if (lz < 5.0 / 16.0 - 1e-3) {
            armDir = Direction.NORTH;
        } else if (lz > 11.0 / 16.0 + 1e-3) {
            armDir = Direction.SOUTH;
        }

        if (armDir != null) {
            return isConfigurableEndpoint(level, pos, armDir, pipeType) ? armDir : null;
        }

        // Clicked on the center core: prefer the clicked face, then a single unambiguous functional-block face, then
        // the opposite face (clicking the front of a pipe backed against a container).
        if (isConfigurableEndpoint(level, pos, clickedFace, pipeType)) {
            return clickedFace;
        }
        Direction singleFace = null;
        int count = 0;
        for (Direction dir : Direction.values()) {
            if (isConfigurableEndpoint(level, pos, dir, pipeType)) {
                singleFace = dir;
                count++;
            }
        }
        if (count == 1) {
            return singleFace;
        }
        if (isConfigurableEndpoint(level, pos, clickedFace.getOpposite(), pipeType)) {
            return clickedFace.getOpposite();
        }
        return null;
    }

    /**
     * Resolves which arm/face of the pipe the player clicked with the Wrench for Shift + RMB seam toggling. Clicking on
     * an extended arm selects that arm's direction; clicking the center core prefers the hit face (or the only
     * connected container face if unambiguous).
     */
    public static Direction resolveTargetedFace(
            Level level, BlockPos pos, Vec3 hitLocation, Direction clickedFace, PipeType pipeType) {
        double lx = hitLocation.x - pos.getX();
        double ly = hitLocation.y - pos.getY();
        double lz = hitLocation.z - pos.getZ();

        if (lx < 5.0 / 16.0 - 1e-3) {
            return Direction.WEST;
        }
        if (lx > 11.0 / 16.0 + 1e-3) {
            return Direction.EAST;
        }
        if (ly < 5.0 / 16.0 - 1e-3) {
            return Direction.DOWN;
        }
        if (ly > 11.0 / 16.0 + 1e-3) {
            return Direction.UP;
        }
        if (lz < 5.0 / 16.0 - 1e-3) {
            return Direction.NORTH;
        }
        if (lz > 11.0 / 16.0 + 1e-3) {
            return Direction.SOUTH;
        }

        // Clicked on the center core: if clickedFace points directly at a container/neighbor, use it; otherwise if
        // there is a single connected container face on this pipe, select it for quick ergonomic setup.
        if (PipeResourceAdapter.supportsAny(level, pos.relative(clickedFace), clickedFace.getOpposite(), pipeType)) {
            return clickedFace;
        }
        Direction singleContainerFace = null;
        int containerFaces = 0;
        for (Direction dir : Direction.values()) {
            if (PipeResourceAdapter.supportsAny(level, pos.relative(dir), dir.getOpposite(), pipeType)) {
                singleContainerFace = dir;
                containerFaces++;
            }
        }
        return containerFaces == 1 ? singleContainerFace : clickedFace;
    }

    public static void rebuildNearbyNetworks(Level level, BlockPos pos) {
        if (level == null || level.isClientSide()) {
            return;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            if (!level.isLoaded(neighbor)) {
                continue;
            }
            BlockState state = level.getBlockState(neighbor);
            if (isNetworkSyncNeighbor(state) || state.getBlock() instanceof LogisticPipeBlock) {
                NetworkGraph.findControllerAndRebuild(level, neighbor);
            }
        }
        // Also walk the local pipe assembly to find any distant cable contact and trigger its controller rebuild.
        var branch = PipeGraph.collectSyncBranch(level, pos, new java.util.HashSet<>());
        for (LogisticPipeBlockEntity pipe : branch.pipes()) {
            for (Direction dir : Direction.values()) {
                if (pipe.isSideDisconnected(dir)) {
                    continue;
                }
                BlockPos adj = pipe.getBlockPos().relative(dir);
                if (level.isLoaded(adj) && isNetworkSyncNeighbor(level.getBlockState(adj))) {
                    NetworkGraph.findControllerAndRebuild(level, adj);
                    return;
                }
            }
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LogisticPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return type == PipeFeature.BLOCK_ENTITY.get()
                ? (lvl, pos, st, be) -> ((LogisticPipeBlockEntity) be).serverTick()
                : null;
    }
}
