package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** A green-only conductor; deliberately does not extend either existing cable class. */
public final class EntangledCableBlock extends Block {
    public static final Map<Direction, BooleanProperty> CONNECTIONS =
            Map.of(
                    Direction.DOWN,
                    PipeBlock.DOWN,
                    Direction.UP,
                    PipeBlock.UP,
                    Direction.NORTH,
                    PipeBlock.NORTH,
                    Direction.SOUTH,
                    PipeBlock.SOUTH,
                    Direction.WEST,
                    PipeBlock.WEST,
                    Direction.EAST,
                    PipeBlock.EAST);
    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS =
            Map.of(
                    Direction.DOWN,
                    Block.box(5, 0, 5, 11, 5, 11),
                    Direction.UP,
                    Block.box(5, 11, 5, 11, 16, 11),
                    Direction.NORTH,
                    Block.box(5, 5, 0, 11, 11, 5),
                    Direction.SOUTH,
                    Block.box(5, 5, 11, 11, 11, 16),
                    Direction.WEST,
                    Block.box(0, 5, 5, 5, 11, 11),
                    Direction.EAST,
                    Block.box(11, 5, 5, 16, 11, 11));

    public EntangledCableBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (BooleanProperty property : CONNECTIONS.values()) {
            state = state.setValue(property, false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PipeBlock.DOWN, PipeBlock.UP, PipeBlock.NORTH, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.EAST);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = CORE;
        for (Direction direction : Direction.values()) {
            if (state.getValue(CONNECTIONS.get(direction))) {
                shape = Shapes.or(shape, ARMS.get(direction));
            }
        }
        return shape;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connections(context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos pos,
            Direction direction,
            BlockPos neighborPos,
            BlockState neighborState,
            RandomSource random) {
        return connections(level, pos);
    }

    private BlockState connections(BlockGetter level, BlockPos pos) {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values()) {
            state =
                    state.setValue(
                            CONNECTIONS.get(direction),
                            connects(level, pos.relative(direction), direction.getOpposite()));
        }
        return state;
    }

    private static boolean connects(BlockGetter level, BlockPos pos, Direction face) {
        if (level instanceof Level world && !world.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof EntangledCableBlock) {
            return true;
        }
        if (state.getBlock() instanceof EntangledProviderBlock) {
            return state.getValue(EntangledProviderBlock.FACING) != face;
        }
        if (state.getBlock() instanceof EntangledPatternStorageBlock) {
            return state.getValue(EntangledPatternStorageBlock.FACING) == face;
        }
        if (level.getBlockEntity(pos) instanceof CrafterBlockEntity) {
            return state.getValue(CrafterBlock.FACING) != face;
        }
        return level.getBlockEntity(pos) instanceof WirelessTransceiverBlockEntity relay
                && relay.getRelayChannel() == RelayChannel.ENTANGLED;
    }
}
