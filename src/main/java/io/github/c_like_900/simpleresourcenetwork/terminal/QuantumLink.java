package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashSet;
import java.util.Set;

/** Bounded, server-tick automation. Every move and its FE charge share one root transaction. */
public final class QuantumLink {
    private QuantumLink() {}

    /** Read-only, server-owned explanation for the terminal settings page. */
    public static String describe(ServerPlayer player, ItemStack terminal) {
        return QuantumLinkStatus.describe(player, terminal);
    }

    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player
                && player.tickCount % TerminalConfig.intervalTicks() == 0) {
            runPass(player);
        }
    }

    /** Exposed for server integration checks; no menus, network scans or graph rebuilds occur here. */
    public static int runPass(ServerPlayer player) {
        var server = player.level().getServer();
        if (server == null
                || !server.isSameThread()
                || !player.isAlive()
                || player.isSpectator()
                || player.containerMenu != player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return 0;
        }
        int moved = 0;
        Set<Integer> claimedSlots = new HashSet<>();
        for (int index = 0; index <= TerminalItemOwnership.MAIN_SIZE; index++) {
            int carrierSlot = index == TerminalItemOwnership.MAIN_SIZE ? TerminalItemOwnership.OFFHAND_SLOT : index;
            ItemStack terminal = TerminalItemOwnership.getSlot(player, carrierSlot);
            if (!(terminal.getItem() instanceof WirelessTerminalItem)) {
                continue;
            }
            // Persist compatibility once. Missing components must retain every pre-upgrade terminal feature.
            if (!terminal.has(TerminalFeature.DATA.get())) {
                terminal.set(TerminalFeature.DATA.get(), TerminalData.LEGACY);
                player.getInventory().setChanged();
            }
            TerminalData data = TerminalData.get(terminal);
            if (!TerminalConfig.quantumEnabled() || !data.quantumEnabled() || data.ruleCapacity() == 0) {
                continue;
            }
            ResourceNetwork network = WirelessBlockPick.accessibleNetwork(player, terminal);
            NetworkLinkData binding = terminal.get(ModDataComponents.NETWORK_LINK.get());
            if (network == null || binding == null) {
                continue;
            }
            for (int ruleIndex = 0; ruleIndex < Math.min(data.ruleCapacity(), data.rules().size()); ruleIndex++) {
                QuantumRule rule = data.rules().get(ruleIndex);
                if (!rule.enabled() || !claimedSlots.add(rule.slot())) {
                    continue;
                }
                moved += transfer(player, terminal, carrierSlot, data, binding, network, rule);
            }
        }
        if (moved > 0) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        return moved;
    }

    private static int transfer(
            ServerPlayer player,
            ItemStack terminal,
            int carrierSlot,
            TerminalData data,
            NetworkLinkData binding,
            ResourceNetwork network,
            QuantumRule rule) {
        ItemStack current = TerminalItemOwnership.getSlot(player, rule.slot());
        if (rule.slot() == carrierSlot
                || current.getItem() instanceof WirelessTerminalItem
                || (!current.isEmpty() && current.getCount() > current.getMaxStackSize())) {
            return 0;
        }
        // NeoForge's canonical player wrapper owns the actual inventory snapshots, including offhand slot 40.
        ResourceHandler<ItemResource> inventory = PlayerInventoryWrapper.of(player).getSlot(rule.slot());
        int moved;
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                moved =
                        rule.mode() == QuantumRule.SUPPLY
                                ? supply(network, inventory, current, rule, transaction)
                                : deposit(network, inventory, current, rule, transaction);
                if (moved <= 0) {
                    return 0;
                }
                int energy = TerminalConfig.operationEnergy();
                var controller = network.getController();
                if (controller == null
                        || (energy > 0 && controller.getEnergyStorage().extract(energy, transaction) != energy)
                        || !stillValid(player, terminal, carrierSlot, data, binding, network)) {
                    return 0;
                }
            } catch (RuntimeException unavailable) {
                // Source, destination and energy snapshots all roll back together.
                return 0;
            }
            transaction.commit();
        }
        return moved;
    }

    private static int supply(
            ResourceNetwork network,
            ResourceHandler<ItemResource> inventory,
            ItemStack current,
            QuantumRule rule,
            Transaction transaction) {
        if (!current.isEmpty() && !rule.filter().equals(ItemResource.of(current))) {
            return 0;
        }
        int present = current.isEmpty() ? 0 : current.getCount();
        int wanted = Math.min(rule.amount(), rule.filter().getMaxStackSize()) - present;
        if (wanted <= 0) {
            return 0;
        }
        ItemStack extracted = network.extractItem(rule.filter().toStack(), wanted, transaction);
        if (extracted.isEmpty()) {
            return 0;
        }
        if (extracted.getCount() > wanted
                || !rule.filter().equals(ItemResource.of(extracted))
                || inventory.insert(0, rule.filter(), extracted.getCount(), transaction) != extracted.getCount()) {
            throw new IllegalStateException("Quantum supply destination rejected the extracted items");
        }
        return extracted.getCount();
    }

    private static int deposit(
            ResourceNetwork network,
            ResourceHandler<ItemResource> inventory,
            ItemStack current,
            QuantumRule rule,
            Transaction transaction) {
        if (current.isEmpty()) {
            return 0;
        }
        ItemResource resource = ItemResource.of(current);
        if (!rule.matches(resource)) {
            return 0;
        }
        int wanted =
                switch (rule.mode()) {
                    case QuantumRule.DEPOSIT_ALL -> current.getCount();
                    case QuantumRule.KEEP -> Math.max(0, current.getCount() - rule.amount());
                    case QuantumRule.DEPOSIT_BATCH -> Math.min(current.getCount(), rule.amount());
                    default -> 0;
                };
        if (wanted <= 0) {
            return 0;
        }
        ItemStack remaining = network.insertItem(resource.toStack(wanted), transaction);
        if ((!remaining.isEmpty() && !resource.equals(ItemResource.of(remaining))) || remaining.getCount() > wanted) {
            throw new IllegalStateException("Invalid quantum deposit remainder");
        }
        int accepted = wanted - (remaining.isEmpty() ? 0 : remaining.getCount());
        if (accepted > 0 && inventory.extract(0, resource, accepted, transaction) != accepted) {
            throw new IllegalStateException("Quantum deposit source changed during transfer");
        }
        return accepted;
    }

    private static boolean stillValid(
            ServerPlayer player,
            ItemStack terminal,
            int carrierSlot,
            TerminalData data,
            NetworkLinkData binding,
            ResourceNetwork network) {
        return player.isAlive()
                && !player.isSpectator()
                && player.containerMenu == player.inventoryMenu
                && player.inventoryMenu.getCarried().isEmpty()
                && TerminalItemOwnership.getSlot(player, carrierSlot) == terminal
                && TerminalData.get(terminal) == data
                && binding.equals(terminal.get(ModDataComponents.NETWORK_LINK.get()))
                && WirelessBlockPick.accessibleNetwork(player, terminal) == network;
    }
}
