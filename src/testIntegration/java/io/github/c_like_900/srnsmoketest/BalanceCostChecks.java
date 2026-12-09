package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalDevelopment;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Current balance, old-world config migration and nine-material real purchase transactions. */
final class BalanceCostChecks {
    private static final Identifier ANTIMATTER = Identifier.parse("simple_resource_network:antimatter");
    private final ServerLevel level;
    private int checks;
    private int fixtures;

    private BalanceCostChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new BalanceCostChecks(level);
        suite.defaultCosts();
        suite.costLimits();
        suite.configMigration();
        suite.nineMaterialControllerPayment();
        suite.nineMaterialTerminalPayment();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Upgrade balance: " + message);
        }
    }

    private TerminalCheckFixture fixture() {
        return new TerminalCheckFixture(level, new BlockPos(2_100 + 8 * fixtures++, 120, 2_100), "BalanceCosts");
    }

    private void defaultCosts() {
        check(BuiltInRegistries.ITEM.containsKey(ANTIMATTER), "antimatter is registered before advanced costs resolve");
        var sizes = new HashSet<Integer>();
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            for (int target = 1; target <= DevelopmentConfig.maxLevel(attribute); target++) {
                List<ItemStack> costs = DevelopmentConfig.cost(attribute, target);
                sizes.add(costs.size());
                distinctCosts(costs, attribute + " " + target);
                check(
                        costs.stream()
                                        .anyMatch(
                                                item ->
                                                        BuiltInRegistries.ITEM
                                                                .getKey(item.getItem())
                                                                .equals(ANTIMATTER))
                                == (target >= 3),
                        "controller antimatter starts only at advanced levels: " + attribute + " " + target);
            }
        }
        check(
                sizes.equals(new HashSet<>(List.of(3, 4, 5, 6, 7, 8, 9))),
                "controller recipes use every size from 3 to 9");
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            for (int target = 1; target <= TerminalConfig.maxLevel(upgrade); target++) {
                List<ItemStack> costs = TerminalConfig.cost(upgrade, target);
                distinctCosts(costs, upgrade + " " + target);
                check(
                        costs.stream()
                                        .anyMatch(
                                                item ->
                                                        BuiltInRegistries.ITEM
                                                                .getKey(item.getItem())
                                                                .equals(ANTIMATTER))
                                == (upgrade == TerminalUpgrade.QUANTUM && target >= 2),
                        "terminal antimatter is reserved for Quantum II and III: " + upgrade + " " + target);
            }
        }
    }

    private void distinctCosts(List<ItemStack> costs, String name) {
        check(costs.size() >= 3 && costs.size() <= 9, "default recipe has 3..9 ingredients: " + name);
        var items = new HashSet<Identifier>();
        for (ItemStack cost : costs) {
            check(
                    !cost.isEmpty() && cost.getCount() > 0,
                    "each default ingredient is registered and nonempty: " + name);
            items.add(BuiltInRegistries.ITEM.getKey(cost.getItem()));
        }
        check(items.size() == costs.size(), "default ingredient IDs are all different: " + name);
    }

    @SuppressWarnings("unchecked")
    private static <T> ModConfigSpec.ConfigValue<T> value(ModConfigSpec spec, String path) {
        return (ModConfigSpec.ConfigValue<T>) spec.getValues().get(path);
    }

    private void costLimits() {
        ModConfigSpec.ConfigValue<List<? extends String>> controller =
                value(DevelopmentConfig.SPEC, "development.energy_capacity.cost1");
        ModConfigSpec.ConfigValue<List<? extends String>> terminal =
                value(TerminalConfig.SPEC, "terminal.crafting.cost1");
        List<? extends String> oldController = controller.get();
        List<? extends String> oldTerminal = terminal.get();
        List<? extends String> nine =
                BalanceCostChecks.<List<? extends String>>value(TerminalConfig.SPEC, "terminal.quantum.cost3").get();
        try {
            controller.set(nine);
            terminal.set(nine);
            check(
                    DevelopmentConfig.cost(DevelopmentAttribute.ENERGY_CAPACITY, 1).size() == 9,
                    "controller accepts nine configured ingredients");
            check(
                    TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1).size() == 9,
                    "terminal accepts nine configured ingredients");
            List<String> ten = new ArrayList<>(nine);
            ten.add("minecraft:iron_ingot=1");
            controller.set(ten);
            terminal.set(ten);
            rejects(
                    () -> DevelopmentConfig.cost(DevelopmentAttribute.ENERGY_CAPACITY, 1),
                    "controller rejects ten entries before payment");
            rejects(
                    () -> TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1),
                    "terminal rejects ten entries before payment");
        } finally {
            controller.set(oldController);
            terminal.set(oldTerminal);
        }
    }

    private void rejects(Runnable action, String message) {
        boolean rejected = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, message);
    }

    private void configMigration() {
        var fixture = fixture();
        var menu = new ControllerMenu(97, fixture.player.getInventory(), fixture.controller);
        fixture.player.containerMenu = menu;
        fixture.player.setGameMode(GameType.CREATIVE);
        menu.clickMenuButton(fixture.player, DevelopmentAttribute.IMPORT_SPEED.ordinal());
        var controllerProgress = fixture.controller.getDevelopmentData();
        ItemStack carried = fixture.terminal(TerminalData.FRESH.withLevel(TerminalUpgrade.QUANTUM, 2));
        var terminalProgress = TerminalData.get(carried);
        Map<ModConfigSpec.ConfigValue<List<? extends String>>, List<? extends String>> previous = new LinkedHashMap<>();
        List<? extends String> customized = List.of("minecraft:iron_block=3", "minecraft:redstone_block=5");
        ModConfigSpec.ConfigValue<List<? extends String>> customController =
                value(DevelopmentConfig.SPEC, "development.energy_capacity.cost1");
        ModConfigSpec.ConfigValue<List<? extends String>> customTerminal =
                value(TerminalConfig.SPEC, "terminal.crafting.cost1");
        ModConfigSpec.ConfigValue<Boolean> controllerMigration =
                value(DevelopmentConfig.SPEC, "development.migrateLegacyCosts");
        ModConfigSpec.ConfigValue<Boolean> terminalMigration =
                value(TerminalConfig.SPEC, "terminal.migrateLegacyCosts");
        boolean oldControllerMigration = controllerMigration.get();
        boolean oldTerminalMigration = terminalMigration.get();
        ModConfigSpec.ConfigValue<Integer> maximum =
                value(DevelopmentConfig.SPEC, "development.energy_capacity.maxLevel");
        ModConfigSpec.ConfigValue<Integer> effect =
                value(DevelopmentConfig.SPEC, "development.effects.energyCapacity.level1");
        int oldMaximum = maximum.get();
        int oldEffect = effect.get();
        try {
            for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
                for (int target = 1; target <= 5; target++) {
                    rememberLegacyCost(
                            value(DevelopmentConfig.SPEC, "development." + attribute.key() + ".cost" + target),
                            previous);
                }
            }
            for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
                for (int target = 1; target <= TerminalConfig.maxLevel(upgrade); target++) {
                    rememberLegacyCost(
                            value(TerminalConfig.SPEC, "terminal." + upgrade.key() + ".cost" + target), previous);
                }
            }
            customController.set(customized);
            customTerminal.set(customized);
            maximum.set(3);
            effect.set(123_456);
            controllerMigration.set(false);
            terminalMigration.set(false);
            check(
                    DevelopmentConfig.migrateLegacyCosts() == 0 && TerminalConfig.migrateLegacyCosts() == 0,
                    "migration opt-out retains historical lists");
            check(
                    BalanceCostChecks.<List<? extends String>>value(
                                            DevelopmentConfig.SPEC, "development.import_speed.cost1")
                                    .get()
                                    .size()
                            == 2,
                    "opt-out does not silently apply new effective costs");
            controllerMigration.set(true);
            terminalMigration.set(true);
            check(
                    DevelopmentConfig.migrateLegacyCosts() == DevelopmentAttribute.COUNT * 5 - 1,
                    "all exact historical controller lists migrate, including currently unreachable levels");
            check(TerminalConfig.migrateLegacyCosts() == 5, "all exact historical terminal lists migrate");
            check(
                    customController.get().equals(customized) && customTerminal.get().equals(customized),
                    "actual customized two-material lists are retained byte for byte");
            check(
                    maximum.get() == 3 && effect.get() == 123_456,
                    "migration preserves custom maxima and effect balance");
            check(
                    fixture.controller.getDevelopmentData().equals(controllerProgress)
                            && TerminalData.get(carried).equals(terminalProgress),
                    "controller and carried terminal progression survive config migration unchanged");
            check(
                    DevelopmentConfig.migrateLegacyCosts() == 0 && TerminalConfig.migrateLegacyCosts() == 0,
                    "migration is idempotent on a subsequent world load");
        } finally {
            previous.forEach(ModConfigSpec.ConfigValue::set);
            maximum.set(oldMaximum);
            effect.set(oldEffect);
            controllerMigration.set(oldControllerMigration);
            terminalMigration.set(oldTerminalMigration);
            DevelopmentConfig.SPEC.save();
            TerminalConfig.SPEC.save();
            fixture.player.containerMenu = fixture.player.inventoryMenu;
        }
    }

    private void rememberLegacyCost(
            ModConfigSpec.ConfigValue<List<? extends String>> cost,
            Map<ModConfigSpec.ConfigValue<List<? extends String>>, List<? extends String>> previous) {
        previous.put(cost, cost.get());
        cost.set(List.copyOf(cost.getDefault().subList(0, 2)));
    }

    private void nineMaterialControllerPayment() {
        var fixture = fixture();
        level.setBlock(
                fixture.pos.west(),
                ModBlocks.IMPORT_BUS.get().defaultBlockState().setValue(ImportBusBlock.FACING, Direction.WEST),
                3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        var attribute = DevelopmentAttribute.IMPORT_SPEED;
        var menu = new ControllerMenu(98, fixture.player.getInventory(), fixture.controller);
        fixture.player.containerMenu = menu;
        fixture.player.setGameMode(GameType.CREATIVE);
        for (int current = 0; current < 4; current++) {
            menu.clickMenuButton(fixture.player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * current);
        }
        List<ItemStack> costs = DevelopmentConfig.cost(attribute, 5);
        menu.broadcastChanges();
        var quote = menu.getSnapshot().attributes().get(attribute.ordinal());
        check(
                quote.costs().size() == 9
                        && quote.costs().getLast().item().is(BuiltInRegistries.ITEM.getValue(ANTIMATTER)),
                "creative controller still exposes the full nine-material advanced price");
        fixture.player.setGameMode(GameType.SURVIVAL);
        stockMixed(fixture, costs, true);
        var beforeStorage = fixture.storage.getStorageData();
        var beforeInventory = inventory(fixture);
        menu.clickMenuButton(fixture.player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * 4);
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 4
                        && fixture.storage.getStorageData().equals(beforeStorage)
                        && matchesInventory(fixture, beforeInventory),
                "ninth controller shortage rolls back all earlier network and inventory ingredients");
        stockMixed(fixture, costs, false);
        menu.clickMenuButton(fixture.player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * 4);
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 5
                        && fixture.storage.getTotalStored() == 0
                        && fixture.player.getInventory().isEmpty(),
                "all nine controller materials commit once with the selected level");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
    }

    private void nineMaterialTerminalPayment() {
        var fixture = fixture();
        ItemStack terminal = fixture.terminal(TerminalData.FRESH.withLevel(TerminalUpgrade.QUANTUM, 2));
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        List<ItemStack> costs = TerminalConfig.cost(TerminalUpgrade.QUANTUM, 3);
        fixture.player.setGameMode(GameType.CREATIVE);
        var state = TerminalSettingsMenu.snapshot(fixture.player, terminal, 99, 0, true, "");
        var quote = state.quotes().getLast();
        check(
                state.freeUpgrades()
                        && quote.costs().size() == 9
                        && quote.costs().getLast().item().is(BuiltInRegistries.ITEM.getValue(ANTIMATTER)),
                "creative terminal shows nine real configured materials while payment remains free");
        fixture.player.setGameMode(GameType.SURVIVAL);
        stockMixed(fixture, costs, true);
        var beforeStorage = fixture.storage.getStorageData();
        var beforeInventory = inventory(fixture);
        var beforeData = TerminalData.get(terminal);
        var result =
                TerminalDevelopment.purchase(
                        fixture.player, terminal, TerminalUpgrade.QUANTUM, 2, beforeData.revision());
        check(
                !result.success()
                        && TerminalData.get(terminal).equals(beforeData)
                        && fixture.storage.getStorageData().equals(beforeStorage)
                        && matchesInventory(fixture, beforeInventory),
                "ninth terminal shortage restores network, player inventory and item progression together");
        stockMixed(fixture, costs, false);
        result =
                TerminalDevelopment.purchase(
                        fixture.player, terminal, TerminalUpgrade.QUANTUM, 2, beforeData.revision());
        check(
                result.success()
                        && TerminalData.get(terminal).quantum() == 3
                        && fixture.storage.getTotalStored() == 0
                        && fixture.player.getMainHandItem() == terminal
                        && inventory(fixture).subList(9, 18).stream().allMatch(ItemStack::isEmpty),
                "all nine terminal materials commit exactly once and preserve the held carrier");
    }

    private void stockMixed(TerminalCheckFixture fixture, List<ItemStack> costs, boolean shortage) {
        List<ItemStack> network = new ArrayList<>();
        for (int index = 0; index < costs.size(); index++) {
            ItemStack cost = costs.get(index).copy();
            if (index % 2 == 0 && index < costs.size() - 1) {
                network.add(cost);
            } else {
                if (shortage && index == costs.size() - 1) {
                    cost.shrink(1);
                }
                fixture.player.getInventory().setItem(9 + index, cost);
            }
        }
        fixture.stock(network);
    }

    private List<ItemStack> inventory(TerminalCheckFixture fixture) {
        List<ItemStack> result = new ArrayList<>();
        for (int slot = 0; slot < fixture.player.getInventory().getContainerSize(); slot++) {
            result.add(fixture.player.getInventory().getItem(slot).copy());
        }
        return result;
    }

    private boolean matchesInventory(TerminalCheckFixture fixture, List<ItemStack> expected) {
        List<ItemStack> actual = inventory(fixture);
        for (int slot = 0; slot < actual.size(); slot++) {
            if (!ItemStack.matches(actual.get(slot), expected.get(slot))) {
                return false;
            }
        }
        return true;
    }
}
