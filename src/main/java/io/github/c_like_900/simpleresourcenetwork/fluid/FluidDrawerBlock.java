package io.github.c_like_900.simpleresourcenetwork.fluid;

import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** Single-fluid tank drawer (Резервуар) with direct bucket/container interaction and a front 2D display. */
public final class FluidDrawerBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

    public FluidDrawerBlock(Properties properties) {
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
        if (!state.is(old.getBlock())) {
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean piston) {
        super.affectNeighborsAfterRemoval(state, level, pos, piston);
        for (Direction side : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(side));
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
        if (!(level.getBlockEntity(pos) instanceof FluidDrawerBlockEntity drawer)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown() && stack.isEmpty()) {
            return toggleLock(level, pos, player, drawer);
        }
        if (!stack.isEmpty() && FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
            return InteractionResult.SUCCESS;
        }
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FluidDrawerBlockEntity drawer)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            return toggleLock(level, pos, player, drawer);
        }
        if (!level.isClientSide()) {
            if (drawer.getStoredFluid().isEmpty()) {
                player.sendOverlayMessage(
                        Component.literal(
                                "§b[Резервуар] §7Пусто (Вместимость: "
                                        + FluidFormat.formatAmount(drawer.getCapacityMb())
                                        + ")"));
            } else {
                String name = drawer.getStoredFluid().getHoverName().getString();
                String lockBadge = drawer.isLocked() ? " §6[🔒]" : "";
                player.sendOverlayMessage(
                        Component.literal(
                                String.format(
                                        Locale.ROOT,
                                        "§b[Резервуар] §f%s%s: §e%,d mB §7/ §e%s",
                                        name,
                                        lockBadge,
                                        drawer.getStoredAmount(),
                                        FluidFormat.formatAmount(drawer.getCapacityMb()))));
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult toggleLock(
            Level level, BlockPos pos, Player player, FluidDrawerBlockEntity drawer) {
        if (!level.isClientSide()) {
            if (drawer.toggleLock()) {
                Component message =
                        drawer.isLocked()
                                ? Component.literal("§b[Резервуар] §aЗаблокировано на: §f")
                                        .append(drawer.getStoredFluid().getHoverName())
                                : Component.literal("§b[Резервуар] §cРазблокировано");
                player.sendOverlayMessage(message);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6f, 1.2f);
            } else {
                player.sendOverlayMessage(Component.literal("§b[Резервуар] §7Нельзя заблокировать пустой резервуар"));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public ItemStack getCloneItemStack(
            LevelReader level, BlockPos pos, BlockState state, boolean includeData, Player player) {
        ItemStack result = new ItemStack(this);
        if (includeData && level.getBlockEntity(pos) instanceof FluidDrawerBlockEntity drawer) {
            FluidDrawerData data = drawer.getDrawerData();
            if (!data.isEmpty()) {
                result.set(FluidFeature.DRAWER_DATA.get(), data);
            }
        }
        return result;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidDrawerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == FluidFeature.DRAWER_BLOCK_ENTITY.get()
                ? (lvl, pos, st, blockEntity) -> ((FluidDrawerBlockEntity) blockEntity).serverTick()
                : null;
    }
}
