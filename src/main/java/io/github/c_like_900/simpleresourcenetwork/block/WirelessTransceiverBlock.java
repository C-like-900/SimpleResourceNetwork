package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Wireless Transceiver Block (Tier 1).
 * Transmits resource network connectivity wirelessly within the same dimension.
 */
public class WirelessTransceiverBlock extends Block implements EntityBlock {

    public WirelessTransceiverBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock())) {
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof WirelessTransceiverBlockEntity transceiver) {
            transceiver.unlink();
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (player.isShiftKeyDown() || stack.is(io.github.c_like_900.simpleresourcenetwork.init.ModItems.NETWORK_LINKER.get())) {
            return InteractionResult.PASS;
        }
        return useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (player.isShiftKeyDown()
                || player.getMainHandItem().is(io.github.c_like_900.simpleresourcenetwork.init.ModItems.NETWORK_LINKER.get())
                || player.getOffhandItem().is(io.github.c_like_900.simpleresourcenetwork.init.ModItems.NETWORK_LINKER.get())) {
            return InteractionResult.PASS;
        }

        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof WirelessTransceiverBlockEntity transceiver) {
                serverPlayer.openMenu(transceiver, buf -> {
                    buf.writeBlockPos(pos);
                    boolean hasTarget = !transceiver.getTargets().isEmpty();
                    buf.writeBoolean(hasTarget);
                    if (hasTarget) {
                        WirelessTransceiverBlockEntity.TargetLink link = transceiver.getTargets().get(0);
                        buf.writeBlockPos(link.pos());
                        buf.writeUtf(link.dimension().identifier().toString());
                    }
                });
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WirelessTransceiverBlockEntity(pos, state);
    }
}
