package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

public class MonitorBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

    public MonitorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        markPanel(level, pos);
        NetworkGraph.findControllerAndRebuild(level, pos);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean piston) {
        super.affectNeighborsAfterRemoval(state, level, pos, piston);
        markPanel(level, pos);
        for (Direction side : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(side));
        }
    }

    private static void markPanel(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof MonitorBlockEntity monitor) {
            monitor.markGeometryDirty();
        }
        for (Direction side : Direction.values()) {
            BlockPos adjacent = pos.relative(side);
            if (level.isLoaded(adjacent) && level.getBlockEntity(adjacent) instanceof MonitorBlockEntity monitor) {
                monitor.markGeometryDirty();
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
        return player.isShiftKeyDown() ? InteractionResult.PASS : useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof MonitorBlockEntity monitor) {
            if (!player.isShiftKeyDown()
                    && hit.getDirection() == state.getValue(FACING)
                    && monitor.handleTouchClick(serverPlayer, hit)) {
                return InteractionResult.SUCCESS;
            }
            serverPlayer.openMenu(
                    monitor,
                    buf -> {
                        buf.writeBlockPos(pos);
                        MonitorBlockEntity anchor = monitor.resolveAnchor();
                        buf.writeBlockPos(anchor.getBlockPos());
                        buf.writeVarInt(anchor.getSettingsRevision());
                        anchor.getSettings().write(buf);
                    });
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MonitorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == MonitorFeature.BLOCK_ENTITY.get()
                ? (lvl, pos, st, be) -> ((MonitorBlockEntity) be).serverTick()
                : null;
    }
}
