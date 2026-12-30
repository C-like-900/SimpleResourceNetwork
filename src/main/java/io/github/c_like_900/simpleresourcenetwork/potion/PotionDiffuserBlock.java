package io.github.c_like_900.simpleresourcenetwork.potion;

import io.github.c_like_900.simpleresourcenetwork.block.CableBlock;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

/** Alchemical Potion Diffuser block: RMB opens GUI, RMB with a potion bottle directly feeds it into a channel. */
public final class PotionDiffuserBlock extends Block implements EntityBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public PotionDiffuserBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock())) {
            refreshAdjacentCables(level, pos);
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        refreshAdjacentCables(level, pos);
        for (Direction side : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(side));
        }
    }

    private static void refreshAdjacentCables(Level level, BlockPos pos) {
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
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        PotionContents pc = stack.get(DataComponents.POTION_CONTENTS);
        if (pc != null && pc.hasEffects() && level.getBlockEntity(pos) instanceof PotionDiffuserBlockEntity be) {
            if (!level.isClientSide()) {
                if (be.absorbManualBottle(stack)) {
                    if (!player.isCreative()) {
                        stack.shrink(1);
                        ItemStack emptyBottle = new ItemStack(Items.GLASS_BOTTLE);
                        if (!player.getInventory().add(emptyBottle)) {
                            player.drop(emptyBottle, false);
                        }
                    }
                    level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.7f, 1.25f);
                    player.sendOverlayMessage(
                            Component.literal("Зелье загружено в диффузор (×6 длительность)")
                                    .withStyle(ChatFormatting.LIGHT_PURPLE));
                } else {
                    player.sendOverlayMessage(
                            Component.literal("Все 4 канала заняты другими зельями").withStyle(ChatFormatting.YELLOW));
                }
            }
            return InteractionResult.SUCCESS;
        }
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof PotionDiffuserBlockEntity be) {
            sp.openMenu(be, be::writeOpeningData);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PotionDiffuserBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == PotionFeature.BLOCK_ENTITY.get()
                ? (lvl, pos, st, be) -> ((PotionDiffuserBlockEntity) be).serverTick()
                : null;
    }
}
