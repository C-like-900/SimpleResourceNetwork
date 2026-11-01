package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.NetworkLinkerRenderer;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.Consumer;

/**
 * Wireless Terminal: Handheld wireless access to the Network Storage Grid.
 */
public class WirelessTerminalItem extends Item {

    public WirelessTerminalItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public int getBaseRange() {
        return 64;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (player != null && player.isShiftKeyDown()) {
            BlockEntity be = level.getBlockEntity(pos);
            BlockPos controllerPos = null;

            if (be instanceof ControllerBlockEntity) {
                controllerPos = pos;
            } else if (be instanceof INetworkNode node && node.getNetwork() != null) {
                controllerPos = node.getNetwork().getControllerPos();
            }

            if (controllerPos != null) {
                if (!level.isClientSide()) {
                    ItemStack stack = context.getItemInHand();
                    String dim = level.dimension().identifier().toString();
                    stack.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(controllerPos, dim));
                    level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
                    player.sendOverlayMessage(Component.literal("§a[Сеть] Терминал успешно привязан к сети (" + controllerPos.toShortString() + ")"));
                }
                return InteractionResult.SUCCESS;
            }
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            openTerminal(serverPlayer, stack, hand);
        }
        return InteractionResult.SUCCESS;
    }

    public void openTerminal(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link == null) {
            player.sendOverlayMessage(Component.literal("§cТерминал не привязан к сети! Нажмите Shift+ПКМ по Контроллеру."));
            return;
        }

        MinecraftServer server = player.level().getServer();
        if (server == null) return;

        Identifier dimId = Identifier.tryParse(link.dimension());
        if (dimId == null) return;
        ResourceKey<Level> targetDim = ResourceKey.create(Registries.DIMENSION, dimId);
        ServerLevel targetLevel = server.getLevel(targetDim);
        if (targetLevel == null) {
            player.sendOverlayMessage(Component.literal("§cМир сети недоступен!"));
            return;
        }

        BlockPos targetPos = link.pos();
        if (!targetLevel.isLoaded(targetPos)) {
            player.sendOverlayMessage(Component.literal("§cЧанк с контроллером сети выгружен!"));
            return;
        }

        BlockEntity be = targetLevel.getBlockEntity(targetPos);
        if (!(be instanceof ControllerBlockEntity controller)) {
            player.sendOverlayMessage(Component.literal("§cКонтроллер сети не найден по привязанным координатам!"));
            return;
        }

        ResourceNetwork network = controller.getNetwork();
        if (network == null || !network.isActive()) {
            player.sendOverlayMessage(Component.literal("§cВ сети нет энергии или контроллер отключен!"));
            return;
        }

        boolean sameDim = player.level().dimension().equals(targetDim);
        if (!sameDim) {
            if (network.getDimensionalTransceiverCount() == 0) {
                player.sendOverlayMessage(Component.literal("§cДля межпространственной связи в сети нужен Межпространственный ретранслятор!"));
                return;
            }
        } else {
            double dist = Math.sqrt(player.blockPosition().distSqr(targetPos));
            boolean hasTransceiver = network.getTransceiverCount() > 0;
            int range = controller.getWirelessTerminalRange();
            if (!hasTransceiver && dist > range) {
                player.sendOverlayMessage(Component.literal(String.format("§cВне зоны действия! Дистанция: %d бл. (макс. %d бл.)", (int) dist, range)));
                return;
            }
        }

        openMenuForTerminal(player, stack, targetPos, targetLevel);
    }

    protected void openMenuForTerminal(ServerPlayer player, ItemStack stack, BlockPos controllerPos, ServerLevel networkLevel) {
        openMode(player,stack,networkLevel,controllerPos,0);
    }

    public void openMode(ServerPlayer player, ItemStack stack, ServerLevel networkLevel, BlockPos controllerPos, int mode) {
        var session=io.github.c_like_900.simpleresourcenetwork.menu.WirelessTerminalSession.capture(player,networkLevel,controllerPos,stack);
        if(mode<0 || mode>2 || session==null || !session.valid(player)) return;
        var linkedController = networkLevel.getBlockEntity(controllerPos) instanceof ControllerBlockEntity controller ? controller : null;
        var openedMenu = player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable(mode==1 ? "gui.simple_resource_network.pattern_terminal"
                        : mode==2 ? "gui.simple_resource_network.autocraft_terminal" : "gui.simple_resource_network.grid");
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                if(mode==1) {
                    var virtual=new io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity(
                            controllerPos,io.github.c_like_900.simpleresourcenetwork.init.ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
                    virtual.setLevel(networkLevel);
                    virtual.setNetwork(linkedController.getNetwork());
                    return new io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu(containerId,inventory,virtual,session);
                }
                if(mode==2) return new io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu(
                        containerId,inventory,controllerPos,networkLevel,session);
                return new GridMenu(containerId, inventory, controllerPos, networkLevel,session);
            }
        }, buf -> {
            buf.writeBlockPos(controllerPos);
            buf.writeBoolean(true); // isWireless
            if(mode==0) io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature.writeOpeningData(buf, linkedController);
        });
        if(mode==0) io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature.syncOpenedMenu(player, openedMenu, linkedController);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltipAdder, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link != null) {
            Identifier dimId = Identifier.tryParse(link.dimension());
            ResourceKey<Level> dimKey = dimId != null ? ResourceKey.create(Registries.DIMENSION, dimId) : Level.OVERWORLD;
            String dimName = NetworkLinkerRenderer.getDimensionName(dimKey);
            tooltipAdder.accept(Component.literal("§7• Сеть: §aПривязана"));
            tooltipAdder.accept(Component.literal(String.format("§7• Координаты: §fX: %d, Y: %d, Z: %d", link.pos().getX(), link.pos().getY(), link.pos().getZ())));
            tooltipAdder.accept(Component.literal("§7• Мир: §b" + dimName));
        } else {
            tooltipAdder.accept(Component.literal("§c• Не привязан к сети"));
            tooltipAdder.accept(Component.literal("§8  (Shift+ПКМ по Контроллеру для привязки)"));
        }

        tooltipAdder.accept(Component.literal("§8  Увеличивается веткой «Дальность терминала»"));
        tooltipAdder.accept(Component.literal("§7• Базовый радиус: §e" + getBaseRange() + " бл. §7(§a∞ §7с ретранслятором, §dмежмир §7с межпространственным)"));
    }
}
