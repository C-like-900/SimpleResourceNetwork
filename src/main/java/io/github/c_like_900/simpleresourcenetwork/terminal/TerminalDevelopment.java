package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.Objects;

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
        boolean creative = player.isCreative();
        if (previous.level(upgrade) != expectedLevel || previous.revision() != expectedRevision) {
            return failure("Данные терминала изменились. Обновите страницу.");
        }
        if (expectedLevel >= TerminalConfig.maxLevel(upgrade)) {
            return failure("Достигнут максимальный уровень.");
        }
        final TerminalData upgraded;
        final List<ItemStack> costs;
        try {
            upgraded = previous.withLevel(upgrade, expectedLevel + 1);
            costs = creative ? List.of() : TerminalConfig.cost(upgrade, expectedLevel + 1);
        } catch (IllegalArgumentException | ArithmeticException invalid) {
            return failure("Покупка отключена: неверная стоимость или версия данных.");
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                if (!creative && !UpgradeResourcePayment.consume(costs, network, player, transaction)) {
                    return failure("В инвентаре и доступной сети недостаточно ресурсов. Ничего не списано.");
                }
                if (!player.isAlive()
                        || player.isSpectator()
                        || player.isCreative() != creative
                        || !TerminalItemOwnership.held(player, terminal)
                        || TerminalData.get(terminal) != previous
                        || !Objects.equals(binding, terminal.get(ModDataComponents.NETWORK_LINK.get()))
                        || WirelessBlockPick.accessibleNetwork(player, terminal) != network) {
                    return failure("Терминал или связь изменились.");
                }
                var journal = new ComponentSnapshotJournal(terminal);
                journal.updateSnapshots(transaction);
                terminal.set(TerminalFeature.DATA.get(), upgraded);
                if (!player.isAlive()
                        || player.isSpectator()
                        || player.isCreative() != creative
                        || !TerminalItemOwnership.held(player, terminal)
                        || !Objects.equals(binding, terminal.get(ModDataComponents.NETWORK_LINK.get()))
                        || WirelessBlockPick.accessibleNetwork(player, terminal) != network
                        || TerminalData.get(terminal) != upgraded) {
                    return failure("Терминал или связь изменились.");
                }
            } catch (RuntimeException unavailable) {
                return failure("Ресурсы инвентаря или сети сейчас недоступны. Ничего не списано.");
            }
            // Commit callbacks are outside the ordinary failure catch: a callback cannot turn a paid upgrade into
            // retry.
            transaction.commit();
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return new Result(
                true,
                Component.literal(
                        upgrade.title()
                                + ": уровень "
                                + (expectedLevel + 1)
                                + (creative ? " открыт бесплатно в творческом режиме" : "")));
    }

    private static Result failure(String message) {
        return new Result(false, Component.literal(message));
    }
}
