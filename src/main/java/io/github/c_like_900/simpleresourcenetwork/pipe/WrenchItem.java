package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.function.Consumer;

/**
 * SRN Wrench (Гаечный ключ): exclusive configuration tool for logistic pipes (RMB on a connected functional-block face
 * opens endpoint settings; Ctrl+RMB toggles face/seam disconnection between pipes or blocks; Shift+RMB cleanly
 * dismantles) plus rotation and lossless dismantling of SRN blocks.
 */
public final class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        BlockState state = level.getBlockState(pos);
        if (player == null) {
            return InteractionResult.PASS;
        }

        // 1. Logistic Pipe interaction: RMB opens settings on a connected functional-block face; Shift+RMB falls
        // through to lossless SRN dismantle; Ctrl+RMB seam toggling is handled via PipeToggleSeamPayload.
        if (state.getBlock() instanceof LogisticPipeBlock pipeBlock && !player.isShiftKeyDown()) {
            Direction targetFace =
                    LogisticPipeBlock.resolveConfigurableFace(
                            level, pos, context.getClickLocation(), context.getClickedFace(), pipeBlock.getPipeType());
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (!(level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipeBe)) {
                return InteractionResult.PASS;
            }
            if (targetFace == null) {
                player.sendOverlayMessage(
                        Component.literal("Настройка доступна только у стороны, подключённой к блоку")
                                .withStyle(ChatFormatting.YELLOW));
                return InteractionResult.CONSUME;
            }
            if (player instanceof ServerPlayer serverPlayer) {
                openPipeEndpointMenu(serverPlayer, pipeBe, targetFace);
            }
            return InteractionResult.SUCCESS;
        }

        // 2. Convenience SRN block rotation (RMB) and clean dismantle (Shift+RMB)
        var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId == null || !SimpleResourceNetwork.MODID.equals(blockId.getNamespace())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (player.isShiftKeyDown()) {
            if (level.destroyBlock(pos, !player.isCreative(), player)) {
                level.playSound(null, pos, SoundType.METAL.getBreakSound(), SoundSource.BLOCKS, 0.7f, 1.1f);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        if (state.getBlock() instanceof MonitorBlock) {
            return InteractionResult.PASS;
        }
        BlockState rotated = rotateFacing(state);
        if (rotated != state) {
            level.setBlock(pos, rotated, Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.55f, 1.25f);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /**
     * Server-authoritative entry point for Ctrl + RMB seam toggling. Symmetrically disconnects or reconnects a pipe
     * face so adjacent pipes (or a pipe and a block) stop touching each other.
     */
    public static boolean tryTogglePipeSeam(ServerPlayer player, BlockPos pos, Direction face) {
        if (player == null || pos == null || face == null || player.isSpectator()) {
            return false;
        }
        boolean holdingWrench =
                player.getMainHandItem().is(PipeFeature.WRENCH.get())
                        || player.getOffhandItem().is(PipeFeature.WRENCH.get());
        if (!holdingWrench) {
            return false;
        }
        Level level = player.level();
        if (!level.isLoaded(pos) || pos.distToCenterSqr(player.position()) > 64.0) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipeBe)) {
            return false;
        }
        boolean disconnected = pipeBe.toggleSideDisconnected(face);
        BlockPos neighborPos = pos.relative(face);
        if (level.getBlockEntity(neighborPos) instanceof LogisticPipeBlockEntity neighborPipe) {
            neighborPipe.setSideDisconnected(face.getOpposite(), disconnected);
        }
        LogisticPipeBlock.rebuildNearbyNetworks(level, pos);
        level.playSound(
                null,
                pos,
                disconnected ? SoundEvents.UI_BUTTON_CLICK.value() : SoundType.METAL.getPlaceSound(),
                SoundSource.BLOCKS,
                0.65f,
                disconnected ? 0.85f : 1.15f);
        player.sendOverlayMessage(
                Component.literal(
                                (disconnected ? "Соединение отключено: " : "Соединение включено: ")
                                        + directionLabel(face))
                        .withStyle(disconnected ? ChatFormatting.YELLOW : ChatFormatting.AQUA));
        return true;
    }

    /**
     * Server-authoritative helper for opening pipe configuration. Verifies Wrench possession, distance, and that the
     * target face is actively connected to a compatible functional block before opening the menu.
     */
    public static boolean tryOpenPipeEndpointMenu(ServerPlayer player, BlockPos pos, Direction face) {
        if (player == null || pos == null || face == null || player.isSpectator()) {
            return false;
        }
        boolean holdingWrench =
                player.getMainHandItem().is(PipeFeature.WRENCH.get())
                        || player.getOffhandItem().is(PipeFeature.WRENCH.get());
        if (!holdingWrench) {
            return false;
        }
        Level level = player.level();
        if (!level.isLoaded(pos) || pos.distToCenterSqr(player.position()) > 64.0) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipe)) {
            return false;
        }
        if (!LogisticPipeBlock.isConfigurableEndpoint(level, pos, face, pipe.getPipeType())) {
            player.sendOverlayMessage(
                    Component.literal("Настройка доступна только у стороны, подключённой к блоку")
                            .withStyle(ChatFormatting.YELLOW));
            return false;
        }
        openPipeEndpointMenu(player, pipe, face);
        return true;
    }

    public static void openPipeEndpointMenu(ServerPlayer player, LogisticPipeBlockEntity pipe, Direction face) {
        MenuProvider provider =
                new MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.literal(pipe.getPipeType().displayName() + " · " + directionLabel(face));
                    }

                    @Override
                    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player owner) {
                        return new PipeEndpointMenu(id, inventory, pipe, face);
                    }
                };
        player.openMenu(
                provider,
                buf -> {
                    buf.writeBlockPos(pipe.getBlockPos());
                    buf.writeByte(face.ordinal());
                });
    }

    private static BlockState rotateFacing(BlockState state) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            EnumProperty<Direction> prop = BlockStateProperties.HORIZONTAL_FACING;
            return state.setValue(prop, state.getValue(prop).getClockWise());
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            EnumProperty<Direction> prop = BlockStateProperties.FACING;
            Direction next = Direction.values()[(state.getValue(prop).ordinal() + 1) % Direction.values().length];
            return state.setValue(prop, next);
        }
        return state;
    }

    public static String directionLabel(Direction dir) {
        return switch (dir) {
            case NORTH -> "Север";
            case SOUTH -> "Юг";
            case WEST -> "Запад";
            case EAST -> "Восток";
            case UP -> "Верх";
            case DOWN -> "Низ";
        };
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltip,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(
                Component.literal("ПКМ по торцу трубы у блока: настройка каналов и фильтров")
                        .withStyle(ChatFormatting.AQUA));
        tooltip.accept(
                Component.literal("Ctrl + ПКМ по грани трубы: отключить/включить соединение")
                        .withStyle(ChatFormatting.GRAY));
        tooltip.accept(
                Component.literal("На блоках SRN: ПКМ — поворот, Shift + ПКМ — аккуратно снять")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }
}
