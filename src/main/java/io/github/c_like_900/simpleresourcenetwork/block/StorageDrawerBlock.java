package io.github.c_like_900.simpleresourcenetwork.block;

import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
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

import org.jetbrains.annotations.Nullable;

/**
 * Deep Storage Drawer (Хранилище ресурсов): High-capacity block for storing massive quantities of a single item type.
 * Front panel displays stored item and count. Scales with network controller upgrades.
 */
public class StorageDrawerBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

    public StorageDrawerBlock(Properties properties) {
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
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof StorageDrawerBlockEntity drawer)) {
            return InteractionResult.PASS;
        }

        // Shift + Right Click with empty hand: toggle lock
        if (player.isShiftKeyDown() && stack.isEmpty()) {
            if (!level.isClientSide()) {
                drawer.toggleLock();
                Component msg =
                        drawer.isLocked()
                                ? Component.literal("§6[Хранилище] §aЗаблокировано на: §f")
                                        .append(drawer.getStoredResource().getHoverName())
                                : Component.literal("§6[Хранилище] §cРазблокировано");
                player.sendOverlayMessage(msg);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6f, 1.2f);
            }
            return InteractionResult.SUCCESS;
        }

        // Holding an item: deposit into drawer
        if (!stack.isEmpty()) {
            if (!level.isClientSide()) {
                long now = level.getGameTime();
                boolean doubleClick = drawer.checkDoubleClick(player.getUUID(), now);

                int deposited = drawer.depositStack(stack);
                if (deposited > 0) {
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.4f);
                }

                if (doubleClick) {
                    drawer.depositAllMatchingFromInventory(player);
                }
            }
            return InteractionResult.SUCCESS;
        }

        return useWithoutItem(state, level, pos, player, hitResult);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof StorageDrawerBlockEntity drawer) {
                if (player.isShiftKeyDown()) {
                    drawer.toggleLock();
                    Component msg =
                            drawer.isLocked()
                                    ? Component.literal("§6[Хранилище] §aЗаблокировано на: §f")
                                            .append(drawer.getStoredResource().getHoverName())
                                    : Component.literal("§6[Хранилище] §cРазблокировано");
                    player.sendOverlayMessage(msg);
                    level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.6f, 1.2f);
                } else {
                    if (drawer.getStoredResource().isEmpty()) {
                        player.sendOverlayMessage(
                                Component.literal(
                                        "§6[Хранилище] §7Пусто (Вместимость: "
                                                + String.format("%,d", drawer.getCapacity())
                                                + ")"));
                    } else {
                        String name = drawer.getStoredResource().getHoverName().getString();
                        int count = drawer.getStoredCount();
                        int cap = drawer.getCapacity();
                        int stacks = count / Math.max(1, drawer.getStoredResource().getMaxStackSize());
                        String lockInfo = drawer.isLocked() ? " §6[🔒]" : "";
                        player.sendOverlayMessage(
                                Component.literal(
                                        "§6[Хранилище] §f"
                                                + name
                                                + lockInfo
                                                + ": §e"
                                                + String.format("%,d", count)
                                                + " §7/ §e"
                                                + String.format("%,d", cap)
                                                + " §7("
                                                + stacks
                                                + " стак.)"));
                    }
                }
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) {
            return;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof StorageDrawerBlockEntity drawer) {
            if (drawer.getStoredCount() > 0) {
                int maxStack = drawer.getStoredResource().getMaxStackSize();
                int toExtract = player.isShiftKeyDown() ? Math.min(maxStack, drawer.getStoredCount()) : 1;
                ItemStack extracted = drawer.extractDirect(toExtract);
                if (!extracted.isEmpty()) {
                    if (!player.getInventory().add(extracted)) {
                        Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), extracted);
                    }
                    level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4f, 1.8f);
                }
            }
        }
    }

    private void dropInventory(LevelAccessor level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof StorageDrawerBlockEntity drawer && level instanceof Level lvl) {
            if (drawer.isDropped()) {
                return;
            }
            drawer.setDropped(true);
            ItemStack dropStack = new ItemStack(ModBlocks.STORAGE_DRAWER.get());
            if (!drawer.getStoredResource().isEmpty() && drawer.getStoredCount() > 0) {
                // Preserve stored contents in item
                drawer.saveToItem(dropStack, lvl.registryAccess());
            }
            Containers.dropItemStack(lvl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, dropStack);
            drawer.clearContents();
        }
    }

    @Override
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        dropInventory(level, pos);
        super.destroy(level, pos, state);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!player.isCreative()) {
            dropInventory(level, pos);
        } else {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof StorageDrawerBlockEntity drawer) {
                drawer.clearContents();
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void setPlacedBy(
            Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof StorageDrawerBlockEntity drawer && !level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide()) {
            NetworkGraph.findControllerAndRebuild(level, pos);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(
            BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        for (Direction dir : Direction.values()) {
            NetworkGraph.findControllerAndRebuild(level, pos.relative(dir));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageDrawerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide() && type == ModBlockEntities.STORAGE_DRAWER.get()
                ? (world, pos, blockState, entity) -> ((StorageDrawerBlockEntity) entity).serverTick()
                : null;
    }
}
