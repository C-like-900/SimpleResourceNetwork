package io.github.c_like_900.simpleresourcenetwork.terminal.menu;

import io.github.c_like_900.simpleresourcenetwork.SimpleResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import org.jetbrains.annotations.Nullable;

public final class TerminalMenus {
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, SimpleResourceNetwork.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<TerminalSettingsMenu>> SETTINGS =
            MENUS.register("terminal_settings", () -> IMenuTypeExtension.create(TerminalSettingsMenu::new));

    private TerminalMenus() {}

    public static void register(IEventBus bus) {
        MENUS.register(bus);
    }

    public static void open(ServerPlayer player, ItemStack terminal, InteractionHand hand, boolean quantumPage) {
        open(player, terminal, hand, -1, quantumPage);
    }

    public static void open(
            ServerPlayer player,
            ItemStack terminal,
            @Nullable InteractionHand hand,
            int inventorySlot,
            boolean quantumPage) {
        if (!TerminalSettingsMenu.carrierMatches(player, terminal, hand, inventorySlot)
                || terminal.isEmpty()
                || !player.isAlive()
                || player.isSpectator()
                || !(terminal.getItem() instanceof WirelessTerminalItem)) {
            return;
        }
        InteractionHand wireHand = hand != null ? hand : InteractionHand.MAIN_HAND;
        TerminalSnapshotPayload opening = TerminalSettingsMenu.snapshot(player, terminal, 0, 0, true, "");
        if (!TerminalPayloadBudget.openingFits(player, wireHand, quantumPage, opening)) {
            player.sendOverlayMessage(
                    Component.literal(
                            "Настройки терминала слишком велики для открытия окна. Данные и все правила сохранены в"
                                    + " предмете."));
            return;
        }
        player.openMenu(
                new MenuProvider() {
                    @Override
                    public Component getDisplayName() {
                        return Component.translatable("item.simple_resource_network.wireless_terminal");
                    }

                    @Override
                    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player ignored) {
                        return new TerminalSettingsMenu(id, inventory, terminal, hand, inventorySlot, quantumPage);
                    }
                },
                buffer -> {
                    buffer.writeBoolean(wireHand == InteractionHand.OFF_HAND);
                    buffer.writeBoolean(quantumPage);
                    TerminalSnapshotPayload.write(buffer, opening);
                });
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("12");
        registrar.playToServer(
                TerminalActionPayload.TYPE,
                TerminalActionPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player() instanceof ServerPlayer player
                                            && player.containerMenu instanceof TerminalSettingsMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.apply(player, payload);
                                    }
                                }));
        registrar.playToClient(
                TerminalSnapshotPayload.TYPE,
                TerminalSnapshotPayload.STREAM_CODEC,
                (payload, context) ->
                        context.enqueueWork(
                                () -> {
                                    if (context.player().containerMenu instanceof TerminalSettingsMenu menu
                                            && menu.containerId == payload.containerId()) {
                                        menu.receive(payload);
                                    }
                                }));
    }
}
