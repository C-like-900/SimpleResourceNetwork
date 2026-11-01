package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/** Export Bus block: attaches to external inventory and pushes filtered items from network. */
public class ExportBusBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;

    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        SHAPES.put(
                Direction.DOWN,
                Shapes.or(
                        Block.box(2, 0, 2, 14, 3, 14), Block.box(3, 3, 3, 13, 6, 13), Block.box(4, 6, 4, 12, 16, 12)));
        SHAPES.put(
                Direction.UP,
                Shapes.or(
                        Block.box(2, 13, 2, 14, 16, 14),
                        Block.box(3, 10, 3, 13, 13, 13),
                        Block.box(4, 0, 4, 12, 10, 12)));
        SHAPES.put(
                Direction.NORTH,
                Shapes.or(
                        Block.box(2, 2, 0, 14, 14, 3), Block.box(3, 3, 3, 13, 13, 6), Block.box(4, 4, 6, 12, 12, 16)));
        SHAPES.put(
                Direction.SOUTH,
                Shapes.or(
                        Block.box(2, 2, 13, 14, 14, 16),
                        Block.box(3, 3, 10, 13, 13, 13),
                        Block.box(4, 4, 0, 12, 12, 10)));
        SHAPES.put(
                Direction.WEST,
                Shapes.or(
                        Block.box(0, 2, 2, 3, 14, 14), Block.box(3, 3, 3, 6, 13, 13), Block.box(6, 4, 4, 16, 12, 12)));
        SHAPES.put(
                Direction.EAST,
                Shapes.or(
                        Block.box(13, 2, 2, 16, 14, 14),
                        Block.box(10, 3, 3, 13, 13, 13),
                        Block.box(0, 4, 4, 10, 12, 12)));
    }

    public ExportBusBlock(Properties properties) {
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
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction clickedFace = context.getClickedFace();
        BlockPos clickedBlockPos = pos.relative(clickedFace.getOpposite());

        // 1. If clicked directly on an inventory, face towards it
        if (level.getCapability(
                                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                                clickedBlockPos,
                                clickedFace)
                        != null
                || level.getCapability(
                                net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK, clickedBlockPos, null)
                        != null) {
            return defaultBlockState().setValue(FACING, clickedFace.getOpposite());
        }

        // 2. Check all neighboring directions for an inventory
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            if (level.getCapability(
                                    net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK,
                                    neighborPos,
                                    dir.getOpposite())
                            != null
                    || level.getCapability(
                                    net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK, neighborPos, null)
                            != null) {
                return defaultBlockState().setValue(FACING, dir);
            }
        }

        // 3. Fallback: face opposite to clicked face
        return defaultBlockState().setValue(FACING, clickedFace.getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.getOrDefault(state.getValue(FACING), Shapes.block());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        notifyNeighbors(level, pos);
        NetworkGraph.findControllerAndRebuild(level, pos);
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        notifyNeighbors(level, pos);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }

    private void notifyNeighbors(Level level, BlockPos pos) {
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
            if (be instanceof ExportBusBlockEntity exportBe) {
                serverPlayer.openMenu(exportBe, pos);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExportBusBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) {
            return null;
        }
        return blockEntityType == ModBlockEntities.EXPORT_BUS.get()
                ? (lvl, p, st, be) -> ((ExportBusBlockEntity) be).serverTick()
                : null;
    }
}
