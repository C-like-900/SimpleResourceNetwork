package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Storage Bus attaching to an external inventory (chest, barrel, drawer).
 */
public class StorageBusBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;

    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        SHAPES.put(Direction.DOWN, Shapes.or(Block.box(2, 0, 2, 14, 4, 14), Block.box(4, 4, 4, 12, 12, 12)));
        SHAPES.put(Direction.UP, Shapes.or(Block.box(2, 12, 2, 14, 16, 14), Block.box(4, 4, 4, 12, 12, 12)));
        SHAPES.put(Direction.NORTH, Shapes.or(Block.box(2, 2, 0, 14, 14, 4), Block.box(4, 4, 4, 12, 12, 12)));
        SHAPES.put(Direction.SOUTH, Shapes.or(Block.box(2, 2, 12, 14, 14, 16), Block.box(4, 4, 4, 12, 12, 12)));
        SHAPES.put(Direction.WEST, Shapes.or(Block.box(0, 2, 2, 4, 14, 14), Block.box(4, 4, 4, 12, 12, 12)));
        SHAPES.put(Direction.EAST, Shapes.or(Block.box(12, 2, 2, 16, 14, 14), Block.box(4, 4, 4, 12, 12, 12)));
    }

    public StorageBusBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.getOrDefault(state.getValue(FACING), Shapes.block());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageBusBlockEntity(pos, state);
    }
}
