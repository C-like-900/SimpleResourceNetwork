package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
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

/**
 * The Master Network Controller block. Features a warm industrial red-to-yellow gradient panel.
 */
public class ControllerBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public ControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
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
    protected net.minecraft.world.InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ControllerBlockEntity controller) {
                int toAdd = 0;
                if (stack.is(net.minecraft.world.item.Items.REDSTONE)) {
                    toAdd = 20000;
                } else if (stack.is(net.minecraft.world.item.Items.REDSTONE_BLOCK)) {
                    toAdd = 180000;
                } else if (stack.is(net.minecraft.world.item.Items.COAL) || stack.is(net.minecraft.world.item.Items.CHARCOAL)) {
                    toAdd = 16000;
                }

                if (toAdd > 0 && controller.getEnergyStorage().getEnergyStored() < controller.getEnergyStorage().getMaxEnergyStored()) {
                    int accepted = controller.getEnergyStorage().receiveEnergy(toAdd, false);
                    if (accepted > 0) {
                        controller.setChanged();
                        if (!player.isCreative()) {
                            stack.shrink(1);
                        }
                        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.BLOCKS, 0.5f, 1.2f);
                        return net.minecraft.world.InteractionResult.SUCCESS;
                    }
                }
            }
        }
        return useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ControllerBlockEntity controllerBe) {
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
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) return null;
        return blockEntityType == ModBlockEntities.CONTROLLER.get()
                ? (lvl, pos, st, be) -> ((ControllerBlockEntity) be).serverTick()
                : null;
    }

    private void dropInventory(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ControllerBlockEntity controllerBe && level instanceof Level lvl) {
            for (int i = 0; i < controllerBe.getUpgradeInventory().getSlots(); i++) {
                net.minecraft.world.item.ItemStack stack = controllerBe.getUpgradeInventory().getStackInSlot(i);
                if (!stack.isEmpty()) {
                    net.minecraft.world.Containers.dropItemStack(lvl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                    controllerBe.getUpgradeInventory().setStackInSlot(i, net.minecraft.world.item.ItemStack.EMPTY);
                }
            }
        }
    }

    @Override
    public void destroy(net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        dropInventory(level, pos);
        super.destroy(level, pos, state);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!player.isCreative()) {
            dropInventory(level, pos);
        } else {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ControllerBlockEntity controllerBe) {
                for (int i = 0; i < controllerBe.getUpgradeInventory().getSlots(); i++) {
                    controllerBe.getUpgradeInventory().setStackInSlot(i, net.minecraft.world.item.ItemStack.EMPTY);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }
}
