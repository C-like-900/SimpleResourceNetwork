package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.List;

/** Real menu actions check free creative development, mode changes and server ownership. */
final class ControllerCreativeChecks {
    private final ServerLevel level;
    private int fixtures;
    private int checks;

    private ControllerCreativeChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new ControllerCreativeChecks(level);
        suite.freeDevelopment();
        suite.inventoryPayments();
        suite.modeChangesAndAuthority();
        suite.checks += ControllerSnapshotChecks.run(level);
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Creative controller: " + message);
        }
    }

    private TerminalCheckFixture fixture() {
        return new TerminalCheckFixture(level, new BlockPos(1_800 + fixtures++ * 8, 120, 1_800), "CreativeController");
    }

    private ControllerMenu open(TerminalCheckFixture fixture, GameType mode) {
        fixture.player.setGameMode(mode);
        var menu = new ControllerMenu(94, fixture.player.getInventory(), fixture.controller);
        fixture.player.containerMenu = menu;
        menu.broadcastChanges();
        return menu;
    }

    private int button(DevelopmentAttribute attribute, int expectedLevel) {
        return attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * expectedLevel;
    }

    private boolean hasConfiguredCosts(DevelopmentView quote, DevelopmentAttribute attribute, int nextLevel) {
        List<ItemStack> expected = DevelopmentConfig.cost(attribute, nextLevel);
        if (quote.costs().size() != expected.size()) {
            return false;
        }
        for (int index = 0; index < expected.size(); index++) {
            var actual = quote.costs().get(index);
            var item = expected.get(index);
            if (!ItemStack.isSameItemSameComponents(actual.item(), item) || actual.required() != item.getCount()) {
                return false;
            }
        }
        return true;
    }

    private void freeDevelopment() {
        var fixture = fixture();
        fixture.controller.getEnergyStorage().setEnergyDirectly(0);
        fixture.controller.getNetwork().setActive(false);
        fixture.stock(List.of(new ItemStack(Items.IRON_BLOCK, 2), new ItemStack(Items.DIAMOND, 2)));
        var inventoryCost = DevelopmentConfig.cost(DevelopmentAttribute.ENERGY_EFFICIENCY, 1);
        int inventoryCount = inventoryCost.getFirst().getCount() + 3;
        fixture.player.getInventory().setItem(9, inventoryCost.getFirst().copyWithCount(inventoryCount));
        fixture.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, inventoryCost.get(1).copy());
        var menu = open(fixture, GameType.CREATIVE);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            var quote = menu.getSnapshot().attributes().get(attribute.ordinal());
            check(
                    hasConfiguredCosts(quote, attribute, 1)
                            && quote.affordable()
                            && quote.costs().stream().allMatch(cost -> cost.available() >= cost.required()),
                    "creative quote retains configured items and counts with satisfied availability: " + attribute);
        }
        check(
                menu.getSnapshot()
                                .attributes()
                                .get(DevelopmentAttribute.ENERGY_EFFICIENCY.ordinal())
                                .costs()
                                .getFirst()
                                .available()
                        == inventoryCount,
                "creative quote preserves actual availability when it exceeds the required count");
        List<Integer> expected = new ArrayList<>(fixture.controller.getDevelopmentLevels());
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            menu.clickMenuButton(fixture.player, button(attribute, 0));
            expected.set(attribute.ordinal(), 1);
            check(
                    fixture.controller.getDevelopmentLevels().equals(expected),
                    "one creative click raises only the selected attribute: " + attribute);
        }
        check(
                fixture.storage.getTotalStored() == 4
                        && fixture.controller.getEnergyStorage().getEnergyStored() == 0
                        && fixture.player.getInventory().getItem(9).getCount() == inventoryCount
                        && ItemStack.matches(fixture.player.getOffhandItem(), inventoryCost.get(1)),
                "creative development never removes network, inventory, offhand resources or energy");
        check(
                fixture.controller.getEnergyStorage().getMaxEnergyStored() == 100_000,
                "creative capacity upgrade updates the real buffer without filling it");
        menu.clickMenuButton(fixture.player, button(DevelopmentAttribute.IMPORT_SPEED, 0));
        check(
                fixture.controller.getDevelopmentLevels().equals(expected),
                "duplicate stale creative request cannot add a level");
        var storage = DevelopmentAttribute.STORAGE_SLOTS;
        for (int current = 1; current < DevelopmentConfig.maxLevel(storage); current++) {
            menu.clickMenuButton(fixture.player, button(storage, current));
        }
        int maximum = fixture.controller.getDevelopmentLevel(storage);
        menu.clickMenuButton(fixture.player, button(storage, maximum));
        check(
                maximum == 3
                        && fixture.controller.getDevelopmentLevel(storage) == maximum
                        && !menu.getSnapshot().attributes().get(storage.ordinal()).affordable()
                        && menu.getSnapshot().attributes().get(storage.ordinal()).costs().isEmpty(),
                "creative mode still respects the configured maximum and disables the completed branch");
        fixture.controller.purchaseDevelopment(DevelopmentAttribute.IMPORT_BATCH, 1);
        check(
                fixture.controller.getDevelopmentLevel(DevelopmentAttribute.IMPORT_BATCH) == 1,
                "the player-free backend overload retains its normal paid behavior");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
    }

    private void modeChangesAndAuthority() {
        var fixture = fixture();
        var attribute = DevelopmentAttribute.IMPORT_SPEED;
        var menu = open(fixture, GameType.CREATIVE);
        check(
                menu.getSnapshot().attributes().get(attribute.ordinal()).affordable()
                        && hasConfiguredCosts(menu.getSnapshot().attributes().get(attribute.ordinal()), attribute, 1),
                "creative quote shows the normal configured price before the mode switch");
        fixture.player.setGameMode(GameType.SURVIVAL);
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && !menu.getSnapshot().attributes().get(attribute.ordinal()).affordable()
                        && hasConfiguredCosts(menu.getSnapshot().attributes().get(attribute.ordinal()), attribute, 1)
                        && menu.getSnapshot().attributes().get(attribute.ordinal()).costs().stream()
                                .allMatch(cost -> cost.available() == 0),
                "switching to survival before clicking restores exact available counts and revokes affordability");
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        int stockedBefore = fixture.storage.getTotalStored();
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && fixture.storage.getTotalStored() == stockedBefore
                        && !menu.getSnapshot().attributes().get(attribute.ordinal()).affordable()
                        && menu.getSnapshot().hubCount(UpgradeDeviceHub.IMPORT_BUS) == 0,
                "survival refuses device branch upgrade until at least one matching block is connected");
        level.setBlock(
                fixture.pos.west(),
                ModBlocks.IMPORT_BUS.get().defaultBlockState().setValue(ImportBusBlock.FACING, Direction.WEST),
                3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1
                        && fixture.storage.getTotalStored() == 0
                        && menu.getSnapshot().hubCount(UpgradeDeviceHub.IMPORT_BUS) == 1,
                "survival purchases from the network once the required device block is connected");
        fixture.player.setGameMode(GameType.CREATIVE);
        for (int tick = 0; tick < 20; tick++) {
            menu.broadcastChanges();
        }
        var refreshedQuote = menu.getSnapshot().attributes().get(attribute.ordinal());
        check(
                refreshedQuote.affordable()
                        && hasConfiguredCosts(refreshedQuote, attribute, 2)
                        && refreshedQuote.costs().stream().allMatch(cost -> cost.available() >= cost.required()),
                "switching back to creative refreshes normal prices with satisfied availability");
        fixture.player.setGameMode(GameType.SPECTATOR);
        check(
                !menu.clickMenuButton(fixture.player, button(attribute, 1))
                        && fixture.controller.getDevelopmentLevel(attribute) == 1,
                "spectator cannot use the old controller menu");
        fixture.player.setGameMode(GameType.CREATIVE);
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        check(!menu.clickMenuButton(fixture.player, button(attribute, 1)), "closed creative menu has no authority");
        fixture.controller.purchaseDevelopment(attribute, 1, fixture.player);
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1,
                "backend rejects free upgrade without the matching open menu");
        fixture.player.containerMenu = menu;
        fixture.player.setPos(fixture.pos.getX() + 100, fixture.pos.getY(), fixture.pos.getZ());
        check(!menu.clickMenuButton(fixture.player, button(attribute, 1)), "distant creative viewer cannot upgrade");
        fixture.player.setPos(fixture.pos.getX() + .5, fixture.pos.getY(), fixture.pos.getZ() + 2.5);
        var other = fixture();
        other.controller.purchaseDevelopment(attribute, 0, fixture.player);
        check(
                other.controller.getDevelopmentLevel(attribute) == 0,
                "a creative menu for one controller cannot authorize development of another");
        check(
                !menu.clickMenuButton(fixture.player, -1) && !menu.clickMenuButton(fixture.player, Integer.MAX_VALUE),
                "malformed creative button ids are rejected");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
    }

    private void inventoryPayments() {
        var attribute = DevelopmentAttribute.ENERGY_EFFICIENCY;
        List<ItemStack> cost = DevelopmentConfig.cost(attribute, 1);
        var fixture = fixture();
        fixture.controller.getNetwork().setActive(false);
        fixture.player.getInventory().setItem(9, cost.get(0).copy());
        fixture.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, cost.get(1).copy());
        for (int index = 2; index < cost.size(); index++) {
            fixture.player.getInventory().setItem(8 + index, cost.get(index).copy());
        }
        var menu = open(fixture, GameType.SURVIVAL);
        var quote = menu.getSnapshot().attributes().get(attribute.ordinal());
        check(
                quote.affordable() && quote.costs().stream().allMatch(item -> item.available() == item.required()),
                "offline survival quote sees actual inventory and offhand, without consuming them");
        fixture.controller.purchaseDevelopment(attribute, 0);
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && !fixture.player.getInventory().getItem(9).isEmpty(),
                "legacy player-free overload cannot spend a nearby player's inventory");
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1
                        && fixture.player.getInventory().getItem(9).isEmpty()
                        && fixture.player.getOffhandItem().isEmpty(),
                "offline survival controller purchase commits all actual inventory ingredients");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        fixture = fixture();
        fixture.stock(List.of(cost.get(0).copy(), cost.get(1).copyWithCount(1)));
        fixture.player.getInventory().setItem(9, cost.get(0).copy());
        fixture.player.getInventory().setItem(10, cost.get(1).copy());
        for (int index = 2; index < cost.size(); index++) {
            fixture.player.getInventory().setItem(9 + index, cost.get(index).copy());
        }
        menu = open(fixture, GameType.SURVIVAL);
        check(
                menu.getSnapshot().attributes().get(attribute.ordinal()).costs().get(1).available()
                        == cost.get(1).getCount() + 1,
                "controller quote combines matching resources in both sources");
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1
                        && fixture.storage.getTotalStored() == 0
                        && fixture.player.getInventory().getItem(9).getCount() == cost.get(0).getCount()
                        && fixture.player.getInventory().getItem(10).getCount() == 1,
                "controller spends network first and the exact inventory remainder");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        fixture = fixture();
        fixture.stock(List.of(cost.get(0).copy()));
        fixture.player.getInventory().setItem(9, cost.get(1).copyWithCount(cost.get(1).getCount() - 1));
        menu = open(fixture, GameType.SURVIVAL);
        check(
                !menu.getSnapshot().attributes().get(attribute.ordinal()).affordable(),
                "partial resources cannot make a controller quote affordable");
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && fixture.storage.getTotalStored() == cost.get(0).getCount()
                        && fixture.player.getInventory().getItem(9).getCount() == cost.get(1).getCount() - 1,
                "controller shortage restores tentative network and inventory debits together");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
    }
}
