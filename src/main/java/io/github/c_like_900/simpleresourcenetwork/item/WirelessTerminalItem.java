package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.NetworkLinkerRenderer;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTerminalSession;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalMenus;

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

import java.util.List;
import java.util.function.Consumer;

/** Wireless Terminal: Handheld wireless access to the Network Storage Grid. */
public class WirelessTerminalItem extends Item {
    private static final int BASE_RANGE_BLOCKS = 64;
    private static final int GRID_MODE = 0;
    private static final int PATTERN_MODE = 1;
    public static final int AUTOCRAFT_MODE = 2;

    public WirelessTerminalItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public int getBaseRange() {
        return BASE_RANGE_BLOCKS;
    }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.set(TerminalFeature.DATA.get(), TerminalData.FRESH);
        return stack;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();

        if (player != null && player.isShiftKeyDown()) {
            BlockEntity targetEntity = level.getBlockEntity(pos);
            BlockPos controllerPos = null;

            if (targetEntity instanceof ControllerBlockEntity) {
                controllerPos = pos;
            } else if (targetEntity instanceof INetworkNode node && node.getNetwork() != null) {
                controllerPos = node.getNetwork().getControllerPos();
            }

            if (controllerPos != null) {
                if (!level.isClientSide()) {
                    ItemStack stack = context.getItemInHand();
                    String dimensionId = level.dimension().identifier().toString();
                    stack.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(controllerPos, dimensionId));
                    level.playSound(
                            null,
                            player.blockPosition(),
                            SoundEvents.EXPERIENCE_ORB_PICKUP,
                            SoundSource.PLAYERS,
                            0.6F,
                            1.2F);
                    player.sendOverlayMessage(
                            Component.literal(
                                    "§a[Сеть] Терминал успешно привязан к сети ("
                                            + controllerPos.toShortString()
                                            + ")"));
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
            if (player.isShiftKeyDown()) {
                TerminalMenus.open(serverPlayer, stack, hand, false);
            } else {
                openTerminal(serverPlayer, stack, hand);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * Opens the player's Wireless Terminal via configurable hotkey from anywhere in the inventory (preferring a linked
     * terminal in main hand, offhand, hotbar, or main inventory).
     */
    public static boolean openFromHotkey(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        ItemStack fallbackUnlinked = ItemStack.EMPTY;
        InteractionHand fallbackHand = InteractionHand.MAIN_HAND;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof WirelessTerminalItem item) {
                if (stack.has(ModDataComponents.NETWORK_LINK.get())) {
                    item.openTerminal(player, stack, hand);
                    return true;
                }
                if (fallbackUnlinked.isEmpty()) {
                    fallbackUnlinked = stack;
                    fallbackHand = hand;
                }
            }
        }
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof WirelessTerminalItem item) {
                if (stack.has(ModDataComponents.NETWORK_LINK.get())) {
                    item.openTerminal(player, stack, InteractionHand.MAIN_HAND);
                    return true;
                }
                if (fallbackUnlinked.isEmpty()) {
                    fallbackUnlinked = stack;
                    fallbackHand = InteractionHand.MAIN_HAND;
                }
            }
        }
        if (!fallbackUnlinked.isEmpty() && fallbackUnlinked.getItem() instanceof WirelessTerminalItem item) {
            item.openTerminal(player, fallbackUnlinked, fallbackHand);
            return true;
        }
        return false;
    }

    public void openTerminal(ServerPlayer player, ItemStack stack, InteractionHand hand) {
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link == null) {
            player.sendOverlayMessage(
                    Component.literal("§cТерминал не привязан к сети! Нажмите Shift+ПКМ по Контроллеру."));
            return;
        }

        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }

        Identifier dimensionId = Identifier.tryParse(link.dimension());
        if (dimensionId == null) {
            return;
        }
        ResourceKey<Level> targetDimension = ResourceKey.create(Registries.DIMENSION, dimensionId);
        ServerLevel targetLevel = server.getLevel(targetDimension);
        if (targetLevel == null) {
            player.sendOverlayMessage(Component.literal("§cМир сети недоступен!"));
            return;
        }

        BlockPos targetPos = link.pos();
        if (!targetLevel.isLoaded(targetPos)) {
            player.sendOverlayMessage(Component.literal("§cЧанк с контроллером сети выгружен!"));
            return;
        }

        BlockEntity targetEntity = targetLevel.getBlockEntity(targetPos);
        if (!(targetEntity instanceof ControllerBlockEntity controller)) {
            player.sendOverlayMessage(Component.literal("§cКонтроллер сети не найден по привязанным координатам!"));
            return;
        }

        ResourceNetwork network = controller.getNetwork();
        if (network == null || !network.isActive()) {
            player.sendOverlayMessage(Component.literal("§cВ сети нет энергии или контроллер отключен!"));
            return;
        }

        boolean sameDimension = player.level().dimension().equals(targetDimension);
        if (!sameDimension) {
            if (network.getDimensionalTransceiverCount() == 0) {
                player.sendOverlayMessage(
                        Component.literal(
                                "§cДля межпространственной связи в сети нужен Межпространственный ретранслятор!"));
                return;
            }
        } else {
            double distanceBlocks = Math.sqrt(player.blockPosition().distSqr(targetPos));
            boolean hasTransceiver = network.getTransceiverCount() > 0;
            int range = controller.getWirelessTerminalRange();
            if (!hasTransceiver && distanceBlocks > range) {
                player.sendOverlayMessage(
                        Component.literal(
                                String.format(
                                        "§cВне зоны действия! Дистанция: %d бл. (макс. %d бл.)",
                                        (int) distanceBlocks, range)));
                return;
            }
        }

        openMenuForTerminal(player, stack, targetPos, targetLevel);
    }

    protected void openMenuForTerminal(
            ServerPlayer player, ItemStack stack, BlockPos controllerPos, ServerLevel networkLevel) {
        openMode(player, stack, networkLevel, controllerPos, GRID_MODE);
    }

    public void openMode(
            ServerPlayer player, ItemStack stack, ServerLevel networkLevel, BlockPos controllerPos, int mode) {
        openMode(player, stack, networkLevel, controllerPos, mode, false);
    }

    public void openMode(
            ServerPlayer player,
            ItemStack stack,
            ServerLevel networkLevel,
            BlockPos controllerPos,
            int mode,
            boolean initialStockPage) {
        var session = WirelessTerminalSession.capture(player, networkLevel, controllerPos, stack);
        if ((mode < GRID_MODE || mode > AUTOCRAFT_MODE) && mode != WirelessTerminalSession.CONTROLLER_MODE
                || session == null
                || !session.valid(player)
                || !session.canMode(mode)) {
            return;
        }
        var linkedController =
                networkLevel.getBlockEntity(controllerPos) instanceof ControllerBlockEntity controller
                        ? controller
                        : null;
        var openedMenu =
                player.openMenu(
                        new MenuProvider() {
                            @Override
                            public Component getDisplayName() {
                                return Component.translatable(
                                        mode == WirelessTerminalSession.CONTROLLER_MODE
                                                ? "gui.simple_resource_network.controller"
                                                : mode == PATTERN_MODE
                                                        ? "gui.simple_resource_network.pattern_terminal"
                                                        : mode == AUTOCRAFT_MODE
                                                                ? "gui.simple_resource_network.autocraft_terminal"
                                                                : "gui.simple_resource_network.grid");
                            }

                            @Override
                            public AbstractContainerMenu createMenu(
                                    int containerId, Inventory inventory, Player player) {
                                if (mode == WirelessTerminalSession.CONTROLLER_MODE) {
                                    return new ControllerMenu(containerId, inventory, linkedController, session);
                                }
                                if (mode == PATTERN_MODE) {
                                    var virtual =
                                            new PatternTerminalBlockEntity(
                                                    controllerPos,
                                                    ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
                                    virtual.setLevel(networkLevel);
                                    virtual.setNetwork(linkedController.getNetwork());
                                    return new PatternTerminalMenu(containerId, inventory, virtual, session);
                                }
                                if (mode == AUTOCRAFT_MODE) {
                                    return new AutocraftTerminalMenu(
                                            containerId,
                                            inventory,
                                            controllerPos,
                                            networkLevel,
                                            session,
                                            initialStockPage);
                                }
                                return new GridMenu(containerId, inventory, controllerPos, networkLevel, session);
                            }
                        },
                        buffer -> {
                            buffer.writeBlockPos(controllerPos);
                            buffer.writeBoolean(true); // isWireless
                            if (mode == GRID_MODE) {
                                FilterFeature.writeOpeningData(buffer, linkedController);
                            }
                            TerminalData.STREAM_CODEC.encode(buffer, modeOpeningData(session.getTerminalData()));
                            if (mode == AUTOCRAFT_MODE && initialStockPage) {
                                buffer.writeBoolean(true);
                            }
                        });
        if (mode == GRID_MODE) {
            FilterFeature.syncOpenedMenu(player, openedMenu, linkedController);
        }
    }

    public static TerminalData modeOpeningData(TerminalData data) {
        // These screens only need capabilities. Item filters can exceed the 32 KiB menu-opening limit.
        return new TerminalData(
                data.crafting(),
                data.patterns(),
                data.jobs(),
                data.quantum(),
                data.revision(),
                data.quantumEnabled(),
                List.of());
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> tooltipAdder,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltipAdder, flag);
        NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
        if (link != null) {
            Identifier dimensionId = Identifier.tryParse(link.dimension());
            ResourceKey<Level> dimensionKey =
                    dimensionId != null ? ResourceKey.create(Registries.DIMENSION, dimensionId) : Level.OVERWORLD;
            String dimensionName = NetworkLinkerRenderer.getDimensionName(dimensionKey);
            tooltipAdder.accept(Component.literal("§7• Сеть: §aПривязана"));
            tooltipAdder.accept(
                    Component.literal(
                            String.format(
                                    "§7• Координаты: §fX: %d, Y: %d, Z: %d",
                                    link.pos().getX(), link.pos().getY(), link.pos().getZ())));
            tooltipAdder.accept(Component.literal("§7• Мир: §b" + dimensionName));
        } else {
            tooltipAdder.accept(Component.literal("§c• Не привязан к сети"));
            tooltipAdder.accept(Component.literal("§8  (Shift+ПКМ по Контроллеру для привязки)"));
        }

        tooltipAdder.accept(Component.literal("§8  Увеличивается веткой «Дальность терминала»"));
        tooltipAdder.accept(Component.literal("§7• СКМ по блоку: взять из сети"));
        tooltipAdder.accept(Component.literal("§8  Работает и из инвентаря"));
        tooltipAdder.accept(Component.literal("§7• Горячая клавиша (по умолч. [G]): открыть из инвентаря"));
        tooltipAdder.accept(Component.literal("§7• Shift+ПКМ в воздух: развитие и настройки"));
        tooltipAdder.accept(Component.literal("§7• Вкладка «Контроллер»: развитие привязанной сети"));
        tooltipAdder.accept(
                Component.literal(
                        "§7• Базовый радиус: §e"
                                + getBaseRange()
                                + " бл. §7(§a∞ §7с ретранслятором, §dмежмир §7с межпространственным)"));
    }
}
