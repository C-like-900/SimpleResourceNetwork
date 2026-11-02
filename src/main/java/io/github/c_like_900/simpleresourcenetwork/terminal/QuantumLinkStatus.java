package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Stateless diagnostics. Reading a status never migrates data, simulates a transfer or spends FE. */
final class QuantumLinkStatus {
    private QuantumLinkStatus() {}

    static String describe(ServerPlayer player, ItemStack terminal) {
        var server = player.level().getServer();
        if (server == null || !server.isSameThread()) {
            return "Проверка доступна только на сервере.";
        }
        int carrier = TerminalItemOwnership.slotOf(player, terminal);
        if (carrier < 0) {
            return "Терминал должен находиться в инвентаре или второй руке.";
        }
        if (!player.isAlive() || player.isSpectator()) {
            return "Недоступно в текущем состоянии игрока.";
        }
        if (!TerminalConfig.quantumEnabled()) {
            return "Квантовая связь отключена настройками сервера.";
        }
        TerminalData data = TerminalData.get(terminal);
        if (data.ruleCapacity() == 0) {
            return "Сначала откройте квантовую связь I во вкладке развития.";
        }
        if (!data.quantumEnabled()) {
            return "Автоматизация выключена. Включите квантовую связь.";
        }
        List<QuantumRule> rules = data.rules().subList(0, Math.min(data.ruleCapacity(), data.rules().size()));
        if (rules.stream().noneMatch(QuantumRule::enabled)) {
            return data.rules().isEmpty()
                    ? "Создайте и сохраните хотя бы одно правило."
                    : "Все доступные правила выключены.";
        }
        ResourceNetwork network = WirelessBlockPick.accessibleNetwork(player, terminal);
        if (network == null) {
            return unavailableNetwork(player, terminal);
        }
        int energy = TerminalConfig.operationEnergy();
        if (energy > 0 && network.getController().getEnergyStorage().getEnergyStored() < energy) {
            return "Недостаточно энергии контроллера: нужно " + energy + " FE на перенос.";
        }
        if (Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return "Пауза: завершается другая операция с предметами.";
        }
        Set<Integer> claimed = earlierSlots(player, carrier);
        String firstReason = null;
        boolean anyReady = false;
        List<ItemStack> stock = null;
        try {
            for (QuantumRule rule : rules) {
                if (!rule.enabled()) {
                    continue;
                }
                ItemStack current = TerminalItemOwnership.getSlot(player, rule.slot());
                String reason;
                if (!claimed.add(rule.slot())) {
                    reason = "слот занят правилом другого терминала";
                } else if (rule.slot() == carrier || current.getItem() instanceof WirelessTerminalItem) {
                    reason = "слот содержит терминал";
                } else if (!current.isEmpty() && current.getCount() > current.getMaxStackSize()) {
                    reason = "стопка превышает обычный размер";
                } else if (!current.isEmpty() && !rule.matches(ItemResource.of(current))) {
                    reason = "предмет не совпадает с образцом";
                } else if (rule.mode() == QuantumRule.SUPPLY) {
                    if (current.getCount() >= Math.min(rule.amount(), rule.filter().getMaxStackSize())) {
                        reason = "нужное количество уже есть";
                    } else {
                        if (stock == null) {
                            stock = network.getAllStoredItems();
                        }
                        reason =
                                stock.stream().anyMatch(stack -> rule.filter().equals(ItemResource.of(stack)))
                                        ? null
                                        : "в доступных хранилищах нет точного образца";
                    }
                } else if (current.isEmpty()) {
                    reason = "слот пуст";
                } else if (rule.mode() == QuantumRule.KEEP && current.getCount() <= rule.amount()) {
                    reason = "лишних предметов нет";
                } else {
                    // Capacity and third-party handlers are only authoritative inside the real transfer transaction.
                    reason = null;
                }
                if (reason == null) {
                    anyReady = true;
                } else if (firstReason == null) {
                    firstReason = slotName(rule.slot()) + ": " + reason + ".";
                }
            }
        } catch (RuntimeException unavailable) {
            return "Хранилище временно недоступно. Повторите проверку.";
        }
        if (anyReady) {
            if (!player.containerMenu.getCarried().isEmpty() || !player.inventoryMenu.getCarried().isEmpty()) {
                return "Пауза: освободите предмет на курсоре.";
            }
            if (player.containerMenu != player.inventoryMenu) {
                return "Пауза: закройте меню; переносы выполняются во время игры.";
            }
            return "Готово: проверка каждые "
                    + TerminalConfig.intervalTicks()
                    + " тиков; нужна ёмкость в месте назначения.";
        }
        return firstReason == null ? "Нет доступных правил." : firstReason;
    }

    private static String unavailableNetwork(ServerPlayer player, ItemStack terminal) {
        NetworkLinkData link = terminal.get(ModDataComponents.NETWORK_LINK.get());
        Identifier dimension = link == null ? null : Identifier.tryParse(link.dimension());
        if (dimension == null) {
            return "Сначала привяжите терминал к контроллеру сети.";
        }
        var level = player.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null || !level.isLoaded(link.pos())) {
            return "Контроллер недоступен: его измерение или чанк не загружен.";
        }
        if (!(level.getBlockEntity(link.pos()) instanceof ControllerBlockEntity controller) || controller.isRemoved()) {
            return "В точке привязки нет контроллера сети.";
        }
        if (controller.getNetwork() == null || !controller.getNetwork().isActive()) {
            return "Сеть контроллера неактивна. Проверьте питание и конфликт контроллеров.";
        }
        return player.level().dimension().equals(level.dimension())
                ? "Вне радиуса сети. Подойдите к контроллеру или установите трансивер."
                : "Другое измерение: нужен межпространственный трансивер.";
    }

    private static Set<Integer> earlierSlots(ServerPlayer player, int carrier) {
        Set<Integer> claimed = new HashSet<>();
        for (int index = 0; index <= TerminalItemOwnership.MAIN_SIZE; index++) {
            int slot = index == TerminalItemOwnership.MAIN_SIZE ? TerminalItemOwnership.OFFHAND_SLOT : index;
            if (slot == carrier) {
                break;
            }
            ItemStack stack = TerminalItemOwnership.getSlot(player, slot);
            if (!(stack.getItem() instanceof WirelessTerminalItem)) {
                continue;
            }
            TerminalData data = TerminalData.get(stack);
            if (!data.quantumEnabled()
                    || data.ruleCapacity() == 0
                    || WirelessBlockPick.accessibleNetwork(player, stack) == null) {
                continue;
            }
            for (int i = 0; i < Math.min(data.ruleCapacity(), data.rules().size()); i++) {
                QuantumRule rule = data.rules().get(i);
                if (rule.enabled()) {
                    claimed.add(rule.slot());
                }
            }
        }
        return claimed;
    }

    private static String slotName(int slot) {
        if (slot == TerminalItemOwnership.OFFHAND_SLOT) {
            return "Вторая рука";
        }
        return slot < 9 ? "Панель " + (slot + 1) : "Инвентарь " + (slot - 8);
    }
}
