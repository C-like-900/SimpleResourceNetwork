package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumLink;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real player/network transfers verify item conservation, ordinary stack sizes, ownership and shared transactions. */
final class QuantumLinkChecks {
    private static final int TERMINAL_SLOT = 15;
    private final TerminalCheckFixture fixture;
    private int checks;

    private QuantumLinkChecks(ServerLevel level) {
        fixture = new TerminalCheckFixture(level, new BlockPos(1_500, 120, 1_500), "QuantumLink");
    }

    static int run(ServerLevel level) {
        var suite = new QuantumLinkChecks(level);
        suite.supplyAndLimits();
        suite.depositModes();
        suite.capacityAndFailures();
        suite.authorizationAndCarriers();
        suite.transferAndConflicts();
        suite.atomicRollback();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Quantum link: " + message);
        }
    }

    private ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private TerminalData data(List<QuantumRule> rules) {
        return TerminalData.FRESH.withLevel(TerminalUpgrade.QUANTUM, 3).withRules(rules).withEnabled(true);
    }

    private ItemStack install(QuantumRule rule) {
        fixture.reset();
        ItemStack terminal = fixture.terminal(data(List.of(rule)));
        fixture.player.getInventory().setItem(TERMINAL_SLOT, terminal);
        return terminal;
    }

    private int pass() {
        return QuantumLink.runPass(fixture.player);
    }

    private ItemStack target(int slot) {
        return slot == 40 ? fixture.player.getOffhandItem() : fixture.player.getInventory().getItem(slot);
    }

    private void supplyAndLimits() {
        install(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 16, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 40)));
        fixture.player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        check(
                pass() == 11 && target(0).getCount() == 16 && fixture.storage.getTotalStored() == 29,
                "supply maintains sixteen by moving exactly eleven missing items");
        check(
                fixture.controller.getEnergyStorage().getEnergyStored() == energy - TerminalConfig.operationEnergy(),
                "a positive transfer debits one configured FE operation charge atomically");
        energy = fixture.controller.getEnergyStorage().getEnergyStored();
        check(
                pass() == 0 && fixture.controller.getEnergyStorage().getEnergyStored() == energy,
                "an already satisfied target spends no energy and moves no items");
        fixture.player.getInventory().setItem(0, new ItemStack(Items.DIRT, 3));
        check(
                pass() == 0 && target(0).is(Items.DIRT) && fixture.storage.getTotalStored() == 29,
                "supply never replaces an unrelated item in the target slot");
        install(new QuantumRule(40, ItemResource.of(Items.ENDER_PEARL), QuantumRule.SUPPLY, 16, true));
        fixture.stock(List.of(new ItemStack(Items.ENDER_PEARL, 9)));
        check(
                pass() == 9
                        && target(40).is(Items.ENDER_PEARL)
                        && target(40).getCount() == 9
                        && fixture.storage.getTotalStored() == 0,
                "offhand supply accepts partial stock within its actual limit sixteen");
        install(new QuantumRule(2, ItemResource.of(Items.IRON_PICKAXE), QuantumRule.SUPPLY, 1, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_PICKAXE)));
        check(
                pass() == 1 && target(2).getCount() == 1 && target(2).getMaxStackSize() == 1,
                "nonstackable tools are supplied as one ordinary stack");
        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Quantum named iron"));
        install(new QuantumRule(0, ItemResource.of(named), QuantumRule.SUPPLY, 8, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 20), named.copyWithCount(3)));
        check(
                pass() == 3
                        && ItemStack.isSameItemSameComponents(target(0), named)
                        && fixture.storage.getTotalStored() == 20,
                "supply preserves exact custom components and leaves plain variants alone");
    }

    private void depositModes() {
        int[] modes = {QuantumRule.DEPOSIT_ALL, QuantumRule.KEEP, QuantumRule.DEPOSIT_BATCH};
        int[] expectedMoved = {32, 22, 10};
        for (int i = 0; i < modes.length; i++) {
            install(new QuantumRule(3, iron(), modes[i], 10, true));
            fixture.player.getInventory().setItem(3, new ItemStack(Items.IRON_INGOT, 32));
            check(
                    pass() == expectedMoved[i]
                            && target(3).getCount() == 32 - expectedMoved[i]
                            && fixture.storage.getTotalStored() == expectedMoved[i],
                    "deposit mode " + modes[i] + " conserves all thirty-two items with its distinct amount semantics");
        }
        install(new QuantumRule(40, ItemResource.EMPTY, QuantumRule.DEPOSIT_ALL, 0, true));
        fixture.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND, 7));
        check(
                pass() == 7 && target(40).isEmpty() && fixture.storage.getTotalStored() == 7,
                "explicit ANY deposit takes all seven offhand diamonds");
        install(new QuantumRule(3, iron(), QuantumRule.DEPOSIT_ALL, 1, true));
        fixture.player.getInventory().setItem(3, new ItemStack(Items.GOLD_INGOT, 12));
        check(
                pass() == 0 && target(3).getCount() == 12 && fixture.storage.getTotalStored() == 0,
                "deposit's exact sample excludes unrelated resource identities");
        install(new QuantumRule(3, ItemResource.EMPTY, QuantumRule.KEEP, 10, true));
        fixture.player.getInventory().setItem(3, new ItemStack(Items.IRON_INGOT, 5));
        check(pass() == 0 && target(3).getCount() == 5, "keep never extracts from below its retained minimum");
    }

    private List<BulkStorageData.Cell> fullCells(int ironCount) {
        List<BulkStorageData.Cell> cells = new ArrayList<>();
        cells.add(new BulkStorageData.Cell(0, iron(), ironCount));
        for (int slot = 1; slot < 27; slot++) {
            cells.add(new BulkStorageData.Cell(slot, ItemResource.of(Items.DIRT), 64));
        }
        return cells;
    }

    private void capacityAndFailures() {
        install(new QuantumRule(0, iron(), QuantumRule.DEPOSIT_ALL, 0, true));
        fixture.player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 12));
        fixture.storage.restoreData(new BulkStorageData(fullCells(60)));
        int total = fixture.storage.getTotalStored();
        check(
                pass() == 4 && target(0).getCount() == 8 && fixture.storage.getTotalStored() == total + 4,
                "nearly full storage accepts exactly four without deleting the player's remaining eight");
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        check(
                pass() == 0
                        && target(0).getCount() == 8
                        && fixture.storage.getTotalStored() == total + 4
                        && fixture.controller.getEnergyStorage().getEnergyStored() == energy,
                "full storage rolls back without drops, item changes or a no-op FE debit");
        install(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 16, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 32)));
        fixture.controller.getEnergyStorage().setEnergyDirectly(Math.max(0, TerminalConfig.operationEnergy() - 1));
        check(
                pass() == 0 && target(0).isEmpty() && fixture.storage.getTotalStored() == 32,
                "insufficient operation FE rolls back tentative network extraction and player insertion");
        install(new QuantumRule(0, iron(), QuantumRule.DEPOSIT_ALL, 0, true));
        fixture.player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 9));
        fixture.controller.getEnergyStorage().setEnergyDirectly(0);
        check(
                pass() == 0 && target(0).getCount() == 9 && fixture.storage.getTotalStored() == 0,
                "insufficient FE also restores tentative deposit source and destination");
    }

    private void authorizationAndCarriers() {
        ItemStack terminal = install(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 8, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 32)));
        fixture.player.setPos(fixture.pos.getX() + 1_000, fixture.pos.getY(), fixture.pos.getZ());
        check(pass() == 0 && target(0).isEmpty(), "out-of-range carrier cannot access linked storage");
        fixture.player.setPos(fixture.pos.getX(), fixture.pos.getY(), fixture.pos.getZ());
        fixture.controller.getNetwork().setActive(false);
        check(pass() == 0, "inactive controller prevents automation");
        fixture.controller.getNetwork().setActive(true);
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(fixture.pos.above(8), fixture.level.dimension().identifier().toString()));
        check(pass() == 0, "misbound terminal cannot access the nearby active controller");
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(fixture.pos, fixture.level.dimension().identifier().toString()));
        fixture.player.inventoryMenu.setCarried(new ItemStack(Items.DIRT));
        check(pass() == 0 && target(0).isEmpty(), "a carried cursor item pauses inventory automation");
        fixture.player.inventoryMenu.setCarried(ItemStack.EMPTY);
        fixture.player.containerMenu =
                new net.minecraft.world.inventory.ChestMenu(
                        net.minecraft.world.inventory.MenuType.GENERIC_9x3,
                        71,
                        fixture.player.getInventory(),
                        new net.minecraft.world.SimpleContainer(27),
                        3);
        check(pass() == 0, "an open external container pauses automation");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        terminal.set(TerminalFeature.DATA.get(), TerminalData.get(terminal).withEnabled(false));
        check(
                pass() == 0 && fixture.storage.getTotalStored() == 32,
                "the item's quantum master switch is authoritative");
        install(new QuantumRule(TERMINAL_SLOT, ItemResource.EMPTY, QuantumRule.DEPOSIT_ALL, 0, true));
        check(
                pass() == 0 && target(TERMINAL_SLOT).is(ModItems.WIRELESS_TERMINAL.get()),
                "a rule cannot move its own terminal carrier slot");
        install(new QuantumRule(0, ItemResource.EMPTY, QuantumRule.DEPOSIT_ALL, 0, true));
        fixture.player.getInventory().setItem(0, fixture.terminal(TerminalData.FRESH));
        check(
                pass() == 0 && target(0).is(ModItems.WIRELESS_TERMINAL.get()),
                "ANY deposit never moves another wireless terminal");
        ItemStack legacy = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        fixture.player.getInventory().setItem(5, legacy);
        pass();
        check(
                legacy.has(TerminalFeature.DATA.get()) && TerminalData.get(legacy).equals(TerminalData.LEGACY),
                "ordinary owned legacy terminal migrates once without granting quantum automation");
    }

    private void transferAndConflicts() {
        ItemStack terminal = install(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 8, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 32)));
        var recipient = FakePlayerFactory.get(fixture.level, new GameProfile(UUID.randomUUID(), "QuantumRecipient"));
        recipient.getInventory().clearContent();
        recipient.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        recipient.containerMenu = recipient.inventoryMenu;
        recipient.inventoryMenu.setCarried(ItemStack.EMPTY);
        recipient.setGameMode(GameType.SURVIVAL);
        recipient.setPos(fixture.pos.getX(), fixture.pos.getY(), fixture.pos.getZ());
        fixture.player.getInventory().setItem(TERMINAL_SLOT, ItemStack.EMPTY);
        recipient.setItemInHand(InteractionHand.OFF_HAND, terminal);
        check(
                pass() == 0
                        && QuantumLink.runPass(recipient) == 8
                        && recipient.getInventory().getItem(0).getCount() == 8
                        && target(0).isEmpty(),
                "transferred terminal applies its portable rules to its new carrier, with no old-player settings");
        install(new QuantumRule(0, iron(), QuantumRule.DEPOSIT_ALL, 0, true));
        ItemStack supply = fixture.terminal(data(List.of(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 16, true))));
        fixture.player.getInventory().setItem(14, supply);
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 64)));
        check(
                pass() == 16 && target(0).getCount() == 16 && fixture.storage.getTotalStored() == 48,
                "only the first rule claims a player slot across multiple terminals, preventing supply/deposit loops");
        fixture.reset();
        List<QuantumRule> rules =
                List.of(
                        new QuantumRule(0, iron(), QuantumRule.SUPPLY, 4, true),
                        new QuantumRule(1, iron(), QuantumRule.SUPPLY, 4, true));
        terminal = fixture.terminal(data(rules).withLevel(TerminalUpgrade.QUANTUM, 1));
        fixture.player.getInventory().setItem(TERMINAL_SLOT, terminal);
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 32)));
        check(
                pass() == 4
                        && target(0).getCount() == 4
                        && target(1).isEmpty()
                        && TerminalData.get(terminal).rules().size() == 2,
                "lower capacity retains saved rules while executing only its first unlocked entry");
    }

    private void atomicRollback() {
        ItemStack terminal = install(new QuantumRule(0, iron(), QuantumRule.SUPPLY, 16, true));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 5)));
        var network = fixture.controller.getNetwork();
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        var broken =
                new FaultNode(
                        network,
                        true,
                        () -> {
                            check(
                                    fixture.storage.getTotalStored() == 0,
                                    "earlier source extraction is tentative before a later exception");
                            throw new IllegalStateException("Deliberate source failure");
                        });
        network.addNode(broken);
        check(
                pass() == 0
                        && fixture.storage.getTotalStored() == 5
                        && target(0).isEmpty()
                        && fixture.controller.getEnergyStorage().getEnergyStored() == energy,
                "later source failure rolls back every earlier storage/player/FE change");
        network.removeNode(broken);
        broken =
                new FaultNode(
                        network,
                        true,
                        () -> terminal.set(TerminalFeature.DATA.get(), TerminalData.get(terminal).withEnabled(false)));
        network.addNode(broken);
        check(
                pass() == 0 && fixture.storage.getTotalStored() == 5 && target(0).isEmpty(),
                "an item revision change during extraction cancels the pending transfer");
        network.removeNode(broken);
        install(new QuantumRule(0, iron(), QuantumRule.DEPOSIT_ALL, 0, true));
        fixture.storage.restoreData(new BulkStorageData(fullCells(63)));
        fixture.player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 12));
        int original = fixture.storage.getTotalStored();
        broken =
                new FaultNode(
                        network,
                        false,
                        () -> {
                            check(
                                    fixture.storage.getCellCount(0) == 64,
                                    "earlier destination insertion is tentative before a later failure");
                            throw new IllegalStateException("Deliberate destination failure");
                        });
        network.addNode(broken);
        check(
                pass() == 0 && fixture.storage.getTotalStored() == original && target(0).getCount() == 12,
                "later destination failure restores the earlier accepted item and leaves the player's source"
                        + " untouched");
        network.removeNode(broken);
    }

    private final class FaultNode implements IStorageNode {
        private ResourceNetwork network;
        private final boolean extracting;
        private final Runnable action;

        private FaultNode(ResourceNetwork network, boolean extracting, Runnable action) {
            this.network = network;
            this.extracting = extracting;
            this.action = action;
        }

        @Override
        public int getPriority() {
            return -100;
        }

        @Override
        public void setPriority(int priority) {}

        @Override
        public boolean canInsert(ItemStack stack) {
            return !extracting;
        }

        @Override
        public boolean canExtract(ItemStack stack) {
            return extracting;
        }

        @Override
        public ResourceHandler<ItemResource> getItemHandler() {
            return new ResourceHandler<>() {
                @Override
                public int size() {
                    return 1;
                }

                @Override
                public ItemResource getResource(int slot) {
                    return iron();
                }

                @Override
                public long getAmountAsLong(int slot) {
                    return 1;
                }

                @Override
                public long getCapacityAsLong(int slot, ItemResource resource) {
                    return 64;
                }

                @Override
                public boolean isValid(int slot, ItemResource resource) {
                    return true;
                }

                @Override
                public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                    action.run();
                    return 0;
                }

                @Override
                public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                    action.run();
                    return 0;
                }
            };
        }

        @Override
        public ServerLevel getLevel() {
            return fixture.level;
        }

        @Override
        public BlockPos getBlockPos() {
            return fixture.pos.east(2);
        }

        @Override
        public ResourceNetwork getNetwork() {
            return network;
        }

        @Override
        public void setNetwork(ResourceNetwork network) {
            this.network = network;
        }
    }
}
