package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;

import net.minecraft.core.BlockPos;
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

    private void freeDevelopment() {
        var fixture = fixture();
        fixture.controller.getEnergyStorage().setEnergyDirectly(0);
        fixture.controller.getNetwork().setActive(false);
        fixture.stock(List.of(new ItemStack(Items.IRON_BLOCK, 2), new ItemStack(Items.DIAMOND, 2)));
        var menu = open(fixture, GameType.CREATIVE);
        check(
                menu.getSnapshot().attributes().stream().allMatch(view -> view.affordable() && view.costs().isEmpty()),
                "creative viewer receives free server quotes even without energy or an active network");
        List<Integer> expected = new ArrayList<>(fixture.controller.getDevelopmentLevels());
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            menu.clickMenuButton(fixture.player, button(attribute, 0));
            expected.set(attribute.ordinal(), 1);
            check(
                    fixture.controller.getDevelopmentLevels().equals(expected),
                    "one creative click raises only the selected attribute: " + attribute);
        }
        check(
                fixture.storage.getTotalStored() == 4 && fixture.controller.getEnergyStorage().getEnergyStored() == 0,
                "free development never removes existing resources or energy");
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
                        && !menu.getSnapshot().attributes().get(storage.ordinal()).affordable(),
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
                menu.getSnapshot().attributes().get(attribute.ordinal()).affordable(),
                "creative quote precedes the mode switch");
        fixture.player.setGameMode(GameType.SURVIVAL);
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 0
                        && !menu.getSnapshot().attributes().get(attribute.ordinal()).affordable()
                        && !menu.getSnapshot().attributes().get(attribute.ordinal()).costs().isEmpty(),
                "switching to survival before clicking revokes the stale free quote");
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        menu.clickMenuButton(fixture.player, button(attribute, 0));
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1 && fixture.storage.getTotalStored() == 0,
                "survival still purchases from the network and pays the complete configured cost");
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
