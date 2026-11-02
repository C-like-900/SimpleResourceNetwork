package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.network.AtomicResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Server authority for purchases: the exact held item receives its level in the resource payment transaction. */
public final class TerminalDevelopment {
    public record Result(boolean success, Component message) {}

    private TerminalDevelopment() {}

    public static Result purchase(
            ServerPlayer player, ItemStack terminal, TerminalUpgrade upgrade, int expectedLevel, int expectedRevision) {
        var server = player.level().getServer();
        if (server == null
                || !server.isSameThread()
                || !player.isAlive()
                || player.isSpectator()
                || upgrade == null
                || !TerminalItemOwnership.held(player, terminal)
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return failure("Терминал больше не находится в руке.");
        }
        ResourceNetwork network = WirelessBlockPick.accessibleNetwork(player, terminal);
        var binding = terminal.get(ModDataComponents.NETWORK_LINK.get());
        TerminalData previous = TerminalData.get(terminal);
        if (network == null || binding == null) {
            return failure("Нет связи с доступной сетью.");
        }
        if (previous.level(upgrade) != expectedLevel || previous.revision() != expectedRevision) {
            return failure("Данные терминала изменились. Обновите страницу.");
        }
        if (expectedLevel >= TerminalConfig.maxLevel(upgrade)) {
            return failure("Достигнут максимальный уровень.");
        }
        final TerminalData upgraded;
        final Map<ItemResource, Integer> requirements = new LinkedHashMap<>();
        try {
            upgraded = previous.withLevel(upgrade, expectedLevel + 1);
            for (ItemStack stack : TerminalConfig.cost(upgrade, expectedLevel + 1)) {
                requirements.merge(ItemResource.of(stack), stack.getCount(), Math::addExact);
            }
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return failure("Покупка отключена: неверная стоимость или версия данных.");
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                var sources = network.getContributionSources();
                for (var requirement : requirements.entrySet()) {
                    if (!consume(sources, requirement.getKey(), requirement.getValue(), transaction)) {
                        return failure("В сети недостаточно ресурсов.");
                    }
                }
                if (!player.isAlive()
                        || player.isSpectator()
                        || !TerminalItemOwnership.held(player, terminal)
                        || TerminalData.get(terminal) != previous
                        || !binding.equals(terminal.get(ModDataComponents.NETWORK_LINK.get()))
                        || WirelessBlockPick.accessibleNetwork(player, terminal) != network) {
                    return failure("Терминал или связь изменились.");
                }
                var journal = new ComponentSnapshotJournal(terminal);
                journal.updateSnapshots(transaction);
                terminal.set(TerminalFeature.DATA.get(), upgraded);
                if (!player.isAlive()
                        || player.isSpectator()
                        || !TerminalItemOwnership.held(player, terminal)
                        || !binding.equals(terminal.get(ModDataComponents.NETWORK_LINK.get()))
                        || WirelessBlockPick.accessibleNetwork(player, terminal) != network
                        || TerminalData.get(terminal) != upgraded) {
                    return failure("Терминал или связь изменились.");
                }
            } catch (RuntimeException unavailable) {
                return failure("Ресурсы сети сейчас недоступны.");
            }
            // Commit callbacks are outside the ordinary failure catch: a callback cannot turn a paid upgrade into
            // retry.
            transaction.commit();
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return new Result(true, Component.literal(upgrade.title() + ": уровень " + (expectedLevel + 1)));
    }

    private static boolean consume(
            List<AtomicResourcePayment.Source<ItemResource>> sources,
            ItemResource resource,
            int wanted,
            Transaction transaction) {
        int remaining = wanted;
        Set<ResourceHandler<ItemResource>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var source : sources) {
            if (!source.permitsExtraction().test(resource) || !visited.add(source.handler())) {
                continue;
            }
            var handler = source.handler();
            for (int slot = 0; slot < handler.size() && remaining > 0; slot++) {
                if (!resource.equals(handler.getResource(slot))) {
                    continue;
                }
                int extracted = handler.extract(slot, resource, remaining, transaction);
                if (extracted < 0 || extracted > remaining) {
                    throw new IllegalStateException("Invalid terminal payment extraction");
                }
                remaining -= extracted;
            }
            if (remaining == 0) {
                return true;
            }
        }
        return remaining == 0;
    }

    private static Result failure(String message) {
        return new Result(false, Component.literal(message));
    }
}
