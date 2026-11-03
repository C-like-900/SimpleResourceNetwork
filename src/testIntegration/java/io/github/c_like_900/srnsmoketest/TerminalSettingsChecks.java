package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalActionPayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalPayloadBudget;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSnapshotPayload;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.List;
import java.util.UUID;

/** Real server menu authorization; only socket delivery is replaced by an observable menu state. */
final class TerminalSettingsChecks {
    private final TerminalCheckFixture fixture;
    private ItemStack terminal;
    private TestMenu menu;
    private int checks;
    private int request;

    private TerminalSettingsChecks(ServerLevel level) {
        fixture = new TerminalCheckFixture(level, new BlockPos(1_600, 120, 1_600), "TerminalSettings");
    }

    static int run(ServerLevel level) {
        var suite = new TerminalSettingsChecks(level);
        suite.offlineAndRevisions();
        suite.menuAuthority();
        suite.serverSamples();
        suite.cursorAndCarrier();
        suite.purchaseIntent();
        suite.snapshotCodec();
        suite.exhaustedRevision();
        suite.payloadBudgets();
        suite.configureAndRunFromMenu();
        suite.fixture.player.containerMenu = suite.fixture.player.inventoryMenu;
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Terminal settings: " + message);
        }
    }

    private void reset(boolean bound, int quantumLevel) {
        fixture.reset();
        terminal = fixture.terminal(TerminalData.FRESH.withLevel(TerminalUpgrade.QUANTUM, quantumLevel));
        if (!bound) {
            terminal.remove(ModDataComponents.NETWORK_LINK.get());
        }
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        menu = new TestMenu(fixture.player, terminal, InteractionHand.MAIN_HAND);
        fixture.player.containerMenu = menu;
    }

    private TerminalActionPayload packet(
            int action, int revision, int index, int slot, int mode, int amount, int sample, boolean enabled) {
        return new TerminalActionPayload(
                menu.containerId, ++request, revision, action, index, 0, slot, mode, amount, sample, enabled);
    }

    private void apply(int action, int index, int slot, int mode, int amount, int source, boolean enabled) {
        menu.apply(
                fixture.player,
                packet(action, TerminalData.get(terminal).revision(), index, slot, mode, amount, source, enabled));
    }

    private void offlineAndRevisions() {
        reset(false, 1);
        check(
                menu.stillValid(fixture.player) && !menu.getState().bound() && !menu.getState().accessible(),
                "unbound settings are usable without a network capability");
        apply(
                TerminalActionPayload.SAVE_RULE,
                0,
                5,
                QuantumRule.DEPOSIT_ALL,
                0,
                TerminalActionPayload.ANY_SAMPLE,
                true);
        check(
                menu.getState().accepted() && TerminalData.get(terminal).rules().size() == 1,
                "an unbound carrier stores one unrestricted deposit rule");
        int revision = TerminalData.get(terminal).revision();
        menu.apply(fixture.player, packet(TerminalActionPayload.GLOBAL, revision - 1, 0, 0, 0, 0, 0, true));
        check(
                !menu.getState().accepted()
                        && !TerminalData.get(terminal).quantumEnabled()
                        && menu.getData().revision() == revision
                        && menu.getData().rules().size() == 1,
                "a stale update gets the current snapshot and cannot erase existing rules");
        apply(TerminalActionPayload.GLOBAL, 0, 0, 0, 0, 0, true);
        check(TerminalData.get(terminal).quantumEnabled(), "global enable persists offline on this item");
        apply(
                TerminalActionPayload.SAVE_RULE,
                1,
                6,
                QuantumRule.DEPOSIT_ALL,
                0,
                TerminalActionPayload.ANY_SAMPLE,
                true);
        check(
                !menu.getState().accepted() && TerminalData.get(terminal).rules().size() == 1,
                "server enforces one-rule capacity independently of client controls");
        apply(TerminalActionPayload.TOGGLE_RULE, 0, 0, 0, 0, 0, false);
        check(!TerminalData.get(terminal).rules().getFirst().enabled(), "rule enable edits receive a server ACK");
        apply(TerminalActionPayload.DELETE_RULE, 0, 0, 0, 0, 0, false);
        check(TerminalData.get(terminal).rules().isEmpty(), "rule delete persists after acknowledgement");
        reset(false, 0);
        apply(TerminalActionPayload.GLOBAL, 0, 0, 0, 0, 0, true);
        check(
                !menu.getState().accepted() && !TerminalData.get(terminal).quantumEnabled(),
                "a forged enable request cannot bypass a locked quantum branch");
    }

    private void menuAuthority() {
        reset(false, 1);
        var intent = packet(TerminalActionPayload.GLOBAL, TerminalData.get(terminal).revision(), 0, 0, 0, 0, 0, true);
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        menu.apply(fixture.player, intent);
        check(!TerminalData.get(terminal).quantumEnabled(), "a closed menu has no mutation authority");
        fixture.player.containerMenu = menu;
        menu.apply(
                fixture.player,
                new TerminalActionPayload(
                        menu.containerId + 1,
                        ++request,
                        TerminalData.get(terminal).revision(),
                        TerminalActionPayload.GLOBAL,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        true));
        check(!TerminalData.get(terminal).quantumEnabled(), "wrong container ids cannot edit a held terminal");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        menu.apply(fixture.player, intent);
        check(
                !menu.stillValid(fixture.player) && !TerminalData.get(terminal).quantumEnabled(),
                "replacing the held terminal with an identical copy revokes menu identity");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.player.getInventory().setSelectedSlot(1);
        check(!menu.stillValid(fixture.player), "changing the selected hand slot invalidates an open menu");
        fixture.player.getInventory().setSelectedSlot(0);
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(fixture.pos, fixture.level.dimension().identifier().toString()));
        menu.apply(fixture.player, intent);
        check(
                !menu.stillValid(fixture.player) && !TerminalData.get(terminal).quantumEnabled(),
                "binding a previously unbound carrier invalidates the original capability");
        reset(true, 1);
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(fixture.pos.east(10), fixture.level.dimension().identifier().toString()));
        check(!menu.stillValid(fixture.player), "rebinding an online terminal invalidates settings identity");
    }

    private void serverSamples() {
        reset(false, 3);
        ItemStack named = new ItemStack(Items.IRON_INGOT, 9);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Exact sample"));
        fixture.player.getInventory().setItem(12, named);
        apply(TerminalActionPayload.SAVE_RULE, 0, 4, QuantumRule.SUPPLY, 16, 12, true);
        QuantumRule saved = TerminalData.get(terminal).rules().getFirst();
        check(
                saved.slot() == 4
                        && saved.filter().toStack().getHoverName().getString().equals("Exact sample")
                        && fixture.player.getInventory().getItem(4).isEmpty()
                        && named.getCount() == 9,
                "a sample from another real inventory slot configures an empty target and is never" + " consumed");
        fixture.player.getInventory().setItem(12, new ItemStack(Items.GOLD_INGOT));
        apply(
                TerminalActionPayload.SAVE_RULE,
                0,
                4,
                QuantumRule.SUPPLY,
                8,
                TerminalActionPayload.EXISTING_SAMPLE,
                true);
        check(
                TerminalData.get(terminal).rules().getFirst().filter().equals(saved.filter()),
                "existing sample selector preserves the server's exact saved components");
        apply(TerminalActionPayload.SAVE_RULE, 1, 6, QuantumRule.SUPPLY, 1, 0, true);
        check(
                !menu.getState().accepted() && TerminalData.get(terminal).rules().size() == 1,
                "the held terminal cannot be routed as a quantum sample");
        apply(TerminalActionPayload.SAVE_RULE, 1, 6, QuantumRule.SUPPLY, 1, TerminalActionPayload.ANY_SAMPLE, true);
        check(!menu.getState().accepted(), "supply requires an exact sample even for forged requests");
        apply(
                TerminalActionPayload.SAVE_RULE,
                1,
                36,
                QuantumRule.DEPOSIT_ALL,
                0,
                TerminalActionPayload.ANY_SAMPLE,
                true);
        check(!menu.getState().accepted(), "armour slots are not legal quantum targets");
        apply(
                TerminalActionPayload.SAVE_RULE,
                1,
                4,
                QuantumRule.DEPOSIT_ALL,
                0,
                TerminalActionPayload.ANY_SAMPLE,
                true);
        check(
                !menu.getState().accepted() && TerminalData.get(terminal).rules().size() == 1,
                "duplicate targets cannot overwrite another rule");
        menu.setCarried(new ItemStack(Items.ENDER_PEARL, 3));
        apply(
                TerminalActionPayload.SAVE_RULE,
                1,
                40,
                QuantumRule.SUPPLY,
                16,
                TerminalActionPayload.CURSOR_SAMPLE,
                true);
        check(
                menu.getState().accepted()
                        && menu.getCarried().getCount() == 3
                        && TerminalData.get(terminal).rules().get(1).slot() == 40,
                "cursor sample and offhand target are supported without consuming cursor items");
        apply(
                TerminalActionPayload.SAVE_RULE,
                1,
                40,
                QuantumRule.SUPPLY,
                17,
                TerminalActionPayload.EXISTING_SAMPLE,
                true);
        check(
                !menu.getState().accepted() && TerminalData.get(terminal).rules().get(1).amount() == 16,
                "server rejects quantities above the actual sample's normal stack limit");
        menu.setCarried(ItemStack.EMPTY);
    }

    private void cursorAndCarrier() {
        reset(false, 1);
        var player = new ConnectedPlayer(fixture.level);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        menu = new TestMenu(player, terminal, InteractionHand.MAIN_HAND);
        player.containerMenu = menu;
        ItemStack cursor = new ItemStack(Items.DIAMOND, 7);
        menu.setCarried(cursor);
        for (ContainerInput input : ContainerInput.values()) {
            menu.clicked(0, 0, input, player);
            menu.clicked(-999, 0, input, player);
        }
        check(
                menu.slots.isEmpty()
                        && menu.getCarried() == cursor
                        && cursor.getCount() == 7
                        && player.getMainHandItem() == terminal,
                "pickup, swap, throw, quick move and outside clicks cannot move carrier or cursor");
        check(menu.quickMoveStack(player, 0).isEmpty(), "quick transfer has no physical source slots");
        menu.removed(player);
        menu.removed(player);
        int diamonds = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.DIAMOND)) {
                diamonds += stack.getCount();
            }
        }
        check(menu.getCarried().isEmpty() && diamonds == 7, "close returns cursor items exactly once");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, terminal);
        menu = new TestMenu(player, terminal, InteractionHand.OFF_HAND);
        player.containerMenu = menu;
        check(
                menu.stillValid(player) && menu.getHand() == InteractionHand.OFF_HAND,
                "the same ownership rules support an offhand terminal");
    }

    private void purchaseIntent() {
        reset(true, 1);
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1));
        int revision = TerminalData.get(terminal).revision();
        int stocked = fixture.storage.getTotalStored();
        menu.apply(
                fixture.player,
                new TerminalActionPayload(
                        menu.containerId,
                        ++request,
                        revision,
                        TerminalActionPayload.BUY,
                        TerminalUpgrade.CRAFTING.ordinal(),
                        1,
                        0,
                        0,
                        0,
                        0,
                        false));
        check(
                !menu.getState().accepted() && fixture.storage.getTotalStored() == stocked,
                "forged expected upgrade level cannot pay or unlock");
        apply(TerminalActionPayload.BUY, TerminalUpgrade.CRAFTING.ordinal(), 0, 0, 0, 0, false);
        check(
                menu.getState().accepted()
                        && TerminalData.get(terminal).canCraft()
                        && fixture.storage.getTotalStored() == 0,
                "validated menu intent atomically buys one independent item upgrade");
    }

    private void snapshotCodec() {
        reset(true, 1);
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1));
        TerminalSnapshotPayload state =
                TerminalSettingsMenu.snapshot(fixture.player, terminal, menu.containerId, 17, true, "Тест");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), fixture.level.registryAccess());
        try {
            TerminalSnapshotPayload.write(buffer, state);
            TerminalSnapshotPayload restored = TerminalSnapshotPayload.read(buffer);
            check(
                    restored.data().equals(state.data())
                            && restored.bound()
                            && restored.accessible()
                            && restored.request() == 17
                            && restored.quotes().size() == 6
                            && !restored.quantumStatus().isEmpty()
                            && restored.freeUpgrades() == state.freeUpgrades(),
                    "opening snapshot includes item state, diagnostic status and all six branch stage quotes");
            var crafting = restored.quotes().getFirst();
            check(
                    crafting.costs().size() == TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1).size()
                            && crafting.costs().get(1).available() == 8,
                    "quote codec preserves exact needed materials and server availability");
        } finally {
            buffer.release();
        }
        reset(false, 1);
        fixture.player.getInventory().setItem(12, new ItemStack(Items.CRAFTING_TABLE));
        fixture.player.getInventory().setItem(13, new ItemStack(Items.IRON_INGOT, 8));
        fixture.player.getInventory().setItem(14, new ItemStack(Items.REDSTONE, 4));
        var offline = TerminalSettingsMenu.snapshot(fixture.player, terminal, menu.containerId, 0, true, "");
        check(
                !offline.accessible()
                        && offline.quotes().getFirst().costs().stream()
                                .allMatch(cost -> cost.available() >= cost.needed()),
                "offline settings quote includes server inventory materials without requiring a network");
        check(
                offline.quotes().stream()
                        .anyMatch(
                                quote ->
                                        quote.upgrade() == TerminalUpgrade.QUANTUM.ordinal()
                                                && quote.nextLevel() == 3
                                                && !quote.costs().isEmpty()),
                "future quantum stages expose their actual configured cost before they are unlocked");
    }

    private void exhaustedRevision() {
        reset(false, 1);
        TerminalData exhausted =
                new TerminalData(
                        0,
                        0,
                        0,
                        1,
                        Integer.MAX_VALUE,
                        false,
                        List.of(new QuantumRule(4, ItemResource.of(Items.IRON_INGOT), QuantumRule.SUPPLY, 16, true)));
        terminal.set(TerminalFeature.DATA.get(), exhausted);
        fixture.player.getInventory().setItem(12, new ItemStack(Items.IRON_INGOT, 3));
        for (int action :
                new int[] {
                    TerminalActionPayload.GLOBAL,
                    TerminalActionPayload.SAVE_RULE,
                    TerminalActionPayload.TOGGLE_RULE,
                    TerminalActionPayload.DELETE_RULE
                }) {
            apply(action, 0, 4, QuantumRule.SUPPLY, 16, 12, true);
            check(
                    !menu.getState().accepted() && TerminalData.get(terminal) == exhausted,
                    "exhausted revision safely rejects mutation " + action + " without changing rules");
        }
    }

    private void payloadBudgets() {
        reset(false, 1);
        check(
                TerminalPayloadBudget.openingFits(fixture.player, InteractionHand.MAIN_HAND, false, menu.getState()),
                "ordinary opening snapshot fits the conservative wire budget");
        ItemStack heavy = new ItemStack(Items.IRON_INGOT, 7);
        heavy.set(DataComponents.CUSTOM_NAME, Component.literal("x".repeat(40_000)));
        fixture.player.getInventory().setItem(12, heavy);
        TerminalData before = TerminalData.get(terminal);
        apply(TerminalActionPayload.SAVE_RULE, 0, 4, QuantumRule.SUPPLY, 16, 12, true);
        check(
                !menu.getState().accepted()
                        && TerminalData.get(terminal) == before
                        && fixture.player.getInventory().getItem(12) == heavy
                        && heavy.getCount() == 7,
                "oversized sample is rejected before mutation without consuming inventory items");
        TerminalData oversized =
                new TerminalData(
                        0,
                        0,
                        0,
                        1,
                        0,
                        false,
                        List.of(new QuantumRule(4, ItemResource.of(heavy), QuantumRule.SUPPLY, 16, true)));
        terminal.set(TerminalFeature.DATA.get(), oversized);
        var snapshot = TerminalSettingsMenu.snapshot(fixture.player, terminal, menu.containerId, 0, true, "");
        check(
                !TerminalPayloadBudget.openingFits(fixture.player, InteractionHand.MAIN_HAND, true, snapshot)
                        && TerminalData.get(terminal) == oversized
                        && oversized.rules().size() == 1,
                "oversized legacy/admin settings fail the opening budget without truncating stored rules");
    }

    private void configureAndRunFromMenu() {
        reset(true, 0);
        fixture.player.getInventory().setItem(12, new ItemStack(Items.COBBLESTONE));
        int paymentSlot = 13;
        for (ItemStack cost : TerminalConfig.cost(TerminalUpgrade.QUANTUM, 1)) {
            fixture.player.getInventory().setItem(paymentSlot++, cost.copy());
        }
        fixture.stock(List.of(new ItemStack(Items.COBBLESTONE, 64)));
        apply(TerminalActionPayload.BUY, TerminalUpgrade.QUANTUM.ordinal(), 0, 0, 0, 0, false);
        check(
                menu.getState().accepted() && menu.getData().ruleCapacity() == 1,
                "fresh terminal opens its first quantum level through a real menu purchase paid from inventory");
        apply(TerminalActionPayload.SAVE_RULE, 0, 4, QuantumRule.SUPPLY, 16, 12, true);
        apply(TerminalActionPayload.GLOBAL, 0, 0, 0, 0, 0, true);
        check(
                menu.getData().quantumEnabled()
                        && menu.getData().rules().size() == 1
                        && menu.getState().quantumStatus().contains("закройте"),
                "configured menu reports the exact remaining pause instead of silently doing nothing");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        fixture.player.tickCount = TerminalConfig.intervalTicks() - 1;
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        fixture.level.tickNonPassenger(fixture.player);
        fixture.player.doTick();
        check(
                fixture.player.getInventory().getItem(4).is(Items.COBBLESTONE)
                        && fixture.player.getInventory().getItem(4).getCount() == 16
                        && fixture.storage.getTotalStored() == 48
                        && fixture.controller.getEnergyStorage().getEnergyStored()
                                == energy - TerminalConfig.operationEnergy(),
                "menu purchase, rule save, enable and close lead to a real event-driven quantum delivery");
        check(
                fixture.player.getInventory().getItem(12).getCount() == 1
                        && fixture.player.getMainHandItem() == terminal,
                "the sample and upgraded terminal remain intact after the full configuration workflow");
    }

    private static final class TestMenu extends TerminalSettingsMenu {
        TestMenu(ServerPlayer player, ItemStack terminal, InteractionHand hand) {
            super(93, player.getInventory(), terminal, hand, true);
        }

        @Override
        protected void sendSnapshot(ServerPlayer player, TerminalSnapshotPayload snapshot) {
            // The real mutation path updates getState(); tests do not require an attached network
            // socket.
        }
    }

    private static final class ConnectedPlayer extends FakePlayer {
        ConnectedPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "TerminalCursor"));
        }

        @Override
        public boolean hasDisconnected() {
            return false;
        }
    }
}
