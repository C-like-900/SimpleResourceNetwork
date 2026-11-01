package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import org.jetbrains.annotations.Nullable;

/** The Master Network Controller block. Features a warm industrial red-to-yellow gradient panel. */
public class ControllerBlock extends Block implements EntityBlock {
    private static final int REDSTONE_ENERGY = 20_000;
    private static final int REDSTONE_BLOCK_ENERGY = 180_000;
    private static final int COAL_ENERGY = 16_000;

    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public ControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(LIT, false);
    }

    @Override
    protected net.minecraft.world.InteractionResult useItemOn(
            net.minecraft.world.item.ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof ControllerBlockEntity controller) {
                int fuelEnergy = 0;
                if (stack.is(net.minecraft.world.item.Items.REDSTONE)) {
                    fuelEnergy = REDSTONE_ENERGY;
                } else if (stack.is(net.minecraft.world.item.Items.REDSTONE_BLOCK)) {
                    fuelEnergy = REDSTONE_BLOCK_ENERGY;
                } else if (stack.is(net.minecraft.world.item.Items.COAL)
                        || stack.is(net.minecraft.world.item.Items.CHARCOAL)) {
                    fuelEnergy = COAL_ENERGY;
                }

                if (fuelEnergy > 0
                        && controller.getEnergyStorage().getEnergyStored()
                                < controller.getEnergyStorage().getMaxEnergyStored()) {
                    int accepted = controller.getEnergyStorage().receiveEnergy(fuelEnergy, false);
                    if (accepted > 0) {
                        controller.setChanged();
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        level.playSound(
                                null,
                                pos,
                                net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                                net.minecraft.sounds.SoundSource.BLOCKS,
                                0.5f,
                                1.2f);
                        return net.minecraft.world.InteractionResult.SUCCESS;
                    }
                }
            }
        }
        return useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.phys.BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof ControllerBlockEntity controllerBe) {
                serverPlayer.openMenu(controllerBe, pos);
            }
        }
        return net.minecraft.world.InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) {
            return null;
        }
        return blockEntityType == ModBlockEntities.CONTROLLER.get()
                ? (lvl, pos, st, blockEntity) -> ((ControllerBlockEntity) blockEntity).serverTick()
                : null;
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }
}
