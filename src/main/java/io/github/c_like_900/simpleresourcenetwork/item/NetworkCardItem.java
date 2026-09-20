package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.block.DimensionalTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.block.WirelessTransceiverBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/**
 * Network Card: used to wirelessly bind and bridge two Network Transceivers.
 * Shift + Right-Click on a transceiver saves its coordinates and dimension into the card.
 */
public class NetworkCardItem extends Item {

    public NetworkCardItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        BlockState state = level.getBlockState(pos);

        if (state.getBlock() instanceof WirelessTransceiverBlock || state.getBlock() instanceof DimensionalTransceiverBlock) {
            if (player != null && player.isShiftKeyDown()) {
                if (!level.isClientSide()) {
                    String dim = level.dimension().identifier().toString();
                    stack.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(pos, dim));
                    level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
                    player.sendOverlayMessage(
                            Component.literal("Сетевая карта привязана к [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "] (" + dim + ")")
                                    .withStyle(ChatFormatting.GREEN)
                    );
                }
                return InteractionResult.SUCCESS;
            }
        }
        return super.useOn(context);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);

        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link != null) {
            tooltipAdder.accept(Component.literal("Привязано к: [" + link.pos().getX() + ", " + link.pos().getY() + ", " + link.pos().getZ() + "]")
                    .withStyle(ChatFormatting.AQUA));
            tooltipAdder.accept(Component.literal("Мир: " + link.dimension()).withStyle(ChatFormatting.GRAY));
        } else {
            tooltipAdder.accept(Component.literal("Не привязано").withStyle(ChatFormatting.RED));
            tooltipAdder.accept(Component.literal("Shift + ПКМ по ретранслятору для записи координат").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
