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
}
