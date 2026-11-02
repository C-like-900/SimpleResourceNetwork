package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalItemOwnership;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Server upgrade payments use accessible network storage first, then the player's actual inventory. */
public final class UpgradeResourcePayment {
    private UpgradeResourcePayment() {}

    public static int countInventory(ServerPlayer player, ItemResource resource) {
        return countAvailable(null, player, resource);
    }

    public static int countAvailable(ResourceNetwork network, ServerPlayer player, ItemResource resource) {
        try {
            return AtomicResourcePayment.count(sources(network, player), resource);
        } catch (RuntimeException unavailable) {
            return 0;
        }
    }

    /** Tests every ingredient together, without retaining changes to either source. */
    public static boolean canAfford(List<ItemStack> costs, ResourceNetwork network, ServerPlayer player) {
        if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return false;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                return consume(costs, network, player, transaction);
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
    }

    /** The caller also journals the purchased level and commits only after its authority checks still pass. */
    public static boolean consume(
            List<ItemStack> costs, ResourceNetwork network, ServerPlayer player, Transaction transaction) {
        Map<ItemResource, Integer> requirements = new LinkedHashMap<>();
        if (costs == null || costs.isEmpty() || costs.size() > 128) {
            throw new IllegalArgumentException("Invalid upgrade cost");
        }
        for (ItemStack stack : costs) {
            if (stack == null || stack.isEmpty() || stack.getCount() <= 0) {
                throw new IllegalArgumentException("Invalid upgrade ingredient");
            }
            requirements.merge(ItemResource.of(stack), stack.getCount(), Math::addExact);
        }
        List<AtomicResourcePayment.Source<ItemResource>> sources = sources(network, player);
        for (var requirement : requirements.entrySet()) {
            int remaining = requirement.getValue();
            Set<ResourceHandler<ItemResource>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            for (var source : sources) {
                if (!source.permitsExtraction().test(requirement.getKey()) || !visited.add(source.handler())) {
                    continue;
                }
                var handler = source.handler();
                for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
                    if (!requirement.getKey().equals(handler.getResource(slot))) {
                        continue;
                    }
                    int extracted = handler.extract(slot, requirement.getKey(), remaining, transaction);
                    if (extracted < 0 || extracted > remaining) {
                        throw new IllegalStateException("Invalid upgrade payment extraction");
                    }
                    remaining -= extracted;
                }
                if (remaining == 0) {
                    break;
                }
            }
            if (remaining != 0) {
                return false;
            }
        }
        return true;
    }

    private static List<AtomicResourcePayment.Source<ItemResource>> sources(
            ResourceNetwork network, ServerPlayer player) {
        List<AtomicResourcePayment.Source<ItemResource>> sources = new ArrayList<>();
        if (network != null && network.isActive()) {
            sources.addAll(network.getContributionSources());
        }
        if (player != null) {
            var inventory = PlayerInventoryWrapper.of(player);
            for (int index = 0; index <= TerminalItemOwnership.MAIN_SIZE; index++) {
                int slot = index == TerminalItemOwnership.MAIN_SIZE ? TerminalItemOwnership.OFFHAND_SLOT : index;
                if (!(TerminalItemOwnership.getSlot(player, slot).getItem() instanceof WirelessTerminalItem)) {
                    sources.add(new AtomicResourcePayment.Source<>(inventory.getSlot(slot), resource -> true));
                }
            }
        }
        return sources;
    }
}
