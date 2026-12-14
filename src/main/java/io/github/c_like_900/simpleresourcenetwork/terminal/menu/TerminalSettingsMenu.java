package io.github.c_like_900.simpleresourcenetwork.terminal.menu;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumLink;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalDevelopment;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalItemOwnership;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.item.ItemResource;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** An offline-capable item configuration capability, bound to one exact held stack and its original link. */
public class TerminalSettingsMenu extends AbstractContainerMenu {
    public static final int RESOURCES_BUTTON = 150;
    private static final int MAIN_INVENTORY_SIZE = 36;
    private final Player owner;
    private final ItemStack terminal;
    private final @Nullable InteractionHand hand;
    private final int inventorySlot;
    private final NetworkLinkData originalBinding;
    private final boolean quantumPage;
    private TerminalSnapshotPayload state;
    private int replySerial;
    private int syncTicks;

    public TerminalSettingsMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(TerminalMenus.SETTINGS.get(), id);
        owner = inventory.player;
        hand = buffer.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        inventorySlot = -1;
        quantumPage = buffer.readBoolean();
        // A client owns a snapshot, never the server's identity capability.
        terminal = ItemStack.EMPTY;
        originalBinding = null;
        state = TerminalSnapshotPayload.read(buffer);
    }

    public TerminalSettingsMenu(
            int id, Inventory inventory, ItemStack terminal, InteractionHand hand, boolean quantumPage) {
        this(id, inventory, terminal, hand, -1, quantumPage);
    }

    public TerminalSettingsMenu(
            int id,
            Inventory inventory,
            ItemStack terminal,
            @Nullable InteractionHand hand,
            int inventorySlot,
            boolean quantumPage) {
        super(TerminalMenus.SETTINGS.get(), id);
        owner = inventory.player;
        this.terminal = terminal;
        this.hand = hand;
        this.inventorySlot = inventorySlot;
        this.quantumPage = quantumPage;
        originalBinding = terminal.get(ModDataComponents.NETWORK_LINK.get());
        state = snapshot((ServerPlayer) owner, terminal, id, 0, true, "");
    }

    static boolean carrierMatches(
            Player player, ItemStack terminal, @Nullable InteractionHand hand, int inventorySlot) {
        if (hand != null) {
            return player.getItemInHand(hand) == terminal;
        }
        return inventorySlot >= 0
                && inventorySlot < MAIN_INVENTORY_SIZE
                && player.getInventory().getItem(inventorySlot) == terminal;
    }

    public TerminalSnapshotPayload getState() {
        return state;
    }

    public TerminalData getData() {
        return state.data();
    }

    public InteractionHand getHand() {
        return hand;
    }

    public boolean isQuantumPage() {
        return quantumPage;
    }

    public int getReplySerial() {
        return replySerial;
    }

    public void receive(TerminalSnapshotPayload payload) {
        state = payload;
        replySerial++;
    }

    public static TerminalSnapshotPayload snapshot(
            ServerPlayer player, ItemStack terminal, int containerId, int request, boolean accepted, String message) {
        TerminalData data = TerminalData.get(terminal);
        ResourceNetwork network = WirelessBlockPick.accessibleNetwork(player, terminal);
        List<TerminalSnapshotPayload.Quote> quotes = new ArrayList<>();
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            for (int targetLevel = 1; targetLevel <= upgrade.maxLevel(); targetLevel++) {
                List<TerminalSnapshotPayload.Cost> costs = new ArrayList<>();
                try {
                    Map<ItemResource, Integer> requirements = new LinkedHashMap<>();
                    for (ItemStack cost : TerminalConfig.cost(upgrade, targetLevel)) {
                        requirements.merge(ItemResource.of(cost), cost.getCount(), Math::addExact);
                    }
                    for (var requirement : requirements.entrySet()) {
                        ItemStack sample = requirement.getKey().toStack();
                        costs.add(
                                new TerminalSnapshotPayload.Cost(
                                        sample,
                                        requirement.getValue(),
                                        UpgradeResourcePayment.countAvailable(network, player, requirement.getKey())));
                    }
                } catch (IllegalArgumentException invalidConfig) {
                    // A broken server quote disables its button while offline settings remain usable.
                    costs.clear();
                }
                quotes.add(new TerminalSnapshotPayload.Quote(upgrade.ordinal(), targetLevel, List.copyOf(costs)));
            }
        }
        return new TerminalSnapshotPayload(
                containerId,
                request,
                accepted,
                data,
                terminal.has(ModDataComponents.NETWORK_LINK.get()),
                network != null,
                player.isCreative(),
                List.copyOf(quotes),
                message,
                QuantumLink.describe(player, terminal));
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        return owner == player
                && player.isAlive()
                && !player.isSpectator()
                && carrierMatches(player, terminal, hand, inventorySlot)
                && !terminal.isEmpty()
                && terminal.getItem() instanceof WirelessTerminalItem
                && Objects.equals(originalBinding, terminal.get(ModDataComponents.NETWORK_LINK.get()));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(int slotId, int mouseButton, ContainerInput type, Player player) {
        // This menu owns no slots. Even outside clicks must preserve the real carried stack.
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        int mode = button == RESOURCES_BUTTON ? 0 : button - 100;
        if (mode < 0 || mode > 5 || (mode == 1 && !getData().canPatterns()) || (mode == 2 && !getData().canJobs())) {
            return false;
        }
        if (mode == 3 || mode == 4) {
            TerminalMenus.open(serverPlayer, terminal, hand, inventorySlot, mode == 4);
            return true;
        }
        var item = (WirelessTerminalItem) terminal.getItem();
        if (mode == 0) {
            item.openTerminal(serverPlayer, terminal, hand != null ? hand : InteractionHand.MAIN_HAND);
            return true;
        }
        var network = WirelessBlockPick.accessibleNetwork(serverPlayer, terminal);
        if (network == null
                || network.getController() == null
                || !(network.getController().getLevel() instanceof ServerLevel level)) {
            return false;
        }
        item.openMode(serverPlayer, terminal, level, network.getControllerPos(), mode);
        return true;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer player && stillValid(player) && ++syncTicks >= 20) {
            syncTicks = 0;
            TerminalSnapshotPayload next = snapshot(player, terminal, containerId, 0, true, "");
            if (!equivalentState(state, next)) {
                state = next;
                sendSnapshot(player, next);
            }
        }
    }

    private static boolean equivalentState(TerminalSnapshotPayload first, TerminalSnapshotPayload second) {
        if (!first.data().equals(second.data())
                || first.bound() != second.bound()
                || first.accessible() != second.accessible()
                || first.freeUpgrades() != second.freeUpgrades()
                || !first.quantumStatus().equals(second.quantumStatus())
                || first.quotes().size() != second.quotes().size()) {
            return false;
        }
        for (int i = 0; i < first.quotes().size(); i++) {
            var a = first.quotes().get(i);
            var b = second.quotes().get(i);
            if (a.upgrade() != b.upgrade() || a.nextLevel() != b.nextLevel() || a.costs().size() != b.costs().size()) {
                return false;
            }
            for (int j = 0; j < a.costs().size(); j++) {
                var left = a.costs().get(j);
                var right = b.costs().get(j);
                if (left.needed() != right.needed()
                        || left.available() != right.available()
                        || !ItemStack.matches(left.item(), right.item())) {
                    return false;
                }
            }
        }
        return true;
    }

    public void apply(ServerPlayer player, TerminalActionPayload packet) {
        if (packet.containerId() != containerId
                || player.containerMenu != this
                || packet.request() <= 0
                || !stillValid(player)) {
            return;
        }
        try {
            applyValidated(player, packet);
        } catch (ArithmeticException exhaustedRevision) {
            reply(player, packet.request(), false, "Достигнут предел версии данных терминала.");
        }
    }

    private void applyValidated(ServerPlayer player, TerminalActionPayload packet) {
        TerminalData data = TerminalData.get(terminal);
        if (packet.action() == TerminalActionPayload.REFRESH) {
            reply(player, packet.request(), true, "Данные обновлены.");
            return;
        }
        if (packet.revision() != data.revision()) {
            reply(
                    player,
                    packet.request(),
                    false,
                    "Терминал изменился. Получены актуальные данные; повторите действие.");
            return;
        }
        if (packet.action() == TerminalActionPayload.BUY) {
            if (packet.index() < 0 || packet.index() >= TerminalUpgrade.values().length) {
                reply(player, packet.request(), false, "Неизвестное улучшение.");
                return;
            }
            var result =
                    TerminalDevelopment.purchase(
                            player,
                            terminal,
                            TerminalUpgrade.values()[packet.index()],
                            packet.expectedLevel(),
                            packet.revision());
            reply(player, packet.request(), result.success(), result.message().getString());
            return;
        }
        if (data.ruleCapacity() == 0) {
            reply(player, packet.request(), false, "Сначала откройте ветку «Квантовая связь».");
            return;
        }
        if (packet.action() == TerminalActionPayload.GLOBAL) {
            terminal.set(TerminalFeature.DATA.get(), data.withEnabled(packet.enabled()));
            reply(
                    player,
                    packet.request(),
                    true,
                    packet.enabled()
                            ? "Автообмен включён. Он начнёт работу после закрытия окна."
                            : "Автообмен выключен.");
            return;
        }
        List<QuantumRule> rules = new ArrayList<>(data.rules());
        int index = packet.index();
        if (packet.action() == TerminalActionPayload.SAVE_RULE) {
            if (index < 0 || index > rules.size() || (index == rules.size() && rules.size() >= data.ruleCapacity())) {
                reply(player, packet.request(), false, "Нет свободных правил. Увеличьте уровень квантовой связи.");
                return;
            }
            ItemResource sample = resolveSample(player, packet.sampleSource(), index, rules);
            if (sample == null) {
                reply(player, packet.request(), false, "Образец недоступен. Выберите предмет из инвентаря ещё раз.");
                return;
            }
            if (!TerminalPayloadBudget.sampleFits(player, sample)) {
                reply(
                        player,
                        packet.request(),
                        false,
                        "У образца слишком много данных (лимит 1024 байта). Выберите другой предмет; правило не"
                                + " изменено.");
                return;
            }
            try {
                QuantumRule rule =
                        new QuantumRule(packet.targetSlot(), sample, packet.mode(), packet.amount(), packet.enabled());
                if (index == rules.size()) {
                    rules.add(rule);
                } else {
                    rules.set(index, rule);
                }
                terminal.set(TerminalFeature.DATA.get(), data.withRules(rules));
            } catch (IllegalArgumentException invalid) {
                reply(
                        player,
                        packet.request(),
                        false,
                        "Проверьте слот, количество и образец. Для одного слота можно создать"
                                + " только одно правило.");
                return;
            }
        } else if (packet.action() == TerminalActionPayload.TOGGLE_RULE
                || packet.action() == TerminalActionPayload.DELETE_RULE) {
            if (index < 0 || index >= rules.size()) {
                reply(player, packet.request(), false, "Правило уже изменено. Список обновлён.");
                return;
            }
            QuantumRule rule = rules.get(index);
            if (packet.action() == TerminalActionPayload.DELETE_RULE) {
                rules.remove(index);
            } else {
                rules.set(
                        index,
                        new QuantumRule(rule.slot(), rule.filter(), rule.mode(), rule.amount(), packet.enabled()));
            }
            terminal.set(TerminalFeature.DATA.get(), data.withRules(rules));
        } else {
            reply(player, packet.request(), false, "Неизвестное действие.");
            return;
        }
        reply(player, packet.request(), true, "Правила сохранены в этом терминале.");
    }

    private ItemResource resolveSample(ServerPlayer player, int source, int index, List<QuantumRule> rules) {
        if (source == TerminalActionPayload.ANY_SAMPLE) {
            return ItemResource.EMPTY;
        }
        if (source == TerminalActionPayload.EXISTING_SAMPLE) {
            return index < rules.size() ? rules.get(index).filter() : null;
        }
        ItemStack sample;
        if (source == TerminalActionPayload.CURSOR_SAMPLE) {
            sample = getCarried();
        } else if (TerminalItemOwnership.validSlot(source)) {
            sample = TerminalItemOwnership.getSlot(player, source);
        } else {
            return null;
        }
        return sample.isEmpty() || sample.getItem() instanceof WirelessTerminalItem ? null : ItemResource.of(sample);
    }

    private void reply(ServerPlayer player, int request, boolean accepted, String message) {
        state = snapshot(player, terminal, containerId, request, accepted, message);
        player.getInventory().setChanged();
        sendSnapshot(player, state);
    }

    protected void sendSnapshot(ServerPlayer player, TerminalSnapshotPayload snapshot) {
        PacketDistributor.sendToPlayer(player, snapshot);
    }
}
