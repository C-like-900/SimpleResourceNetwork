package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalDevelopment;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Portable item state, bounded codecs and paid item-level credit on a real server network. */
final class TerminalDevelopmentChecks {
    private final TerminalCheckFixture fixture;
    private int checks;

    private TerminalDevelopmentChecks(ServerLevel level) {
        fixture = new TerminalCheckFixture(level, new BlockPos(1_400, 120, 1_400), "TerminalDev");
    }

    static int run(ServerLevel level) {
        var suite = new TerminalDevelopmentChecks(level);
        suite.legacyAndFresh();
        suite.codecsAndValidation();
        suite.purchases();
        suite.inventoryPayments();
        suite.creativePurchases();
        suite.purchaseAuthorization();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Terminal development: " + message);
        }
    }

    private void legacyAndFresh() {
        ItemStack legacy = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        check(
                !legacy.has(TerminalFeature.DATA.get()) && TerminalData.get(legacy).equals(TerminalData.LEGACY),
                "missing components keep all old crafting/pattern/jobs features with quantum locked");
        ItemStack fresh = ModItems.WIRELESS_TERMINAL.get().getDefaultInstance();
        check(TerminalData.get(fresh).equals(TerminalData.FRESH), "new default terminal explicitly starts undeveloped");
        check(
                !TerminalData.FRESH.canCraft() && !TerminalData.FRESH.canPatterns() && !TerminalData.FRESH.canJobs(),
                "new terminal has none of the three independent optional workspaces");
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            TerminalData upgraded = TerminalData.FRESH.withLevel(upgrade, 1);
            for (TerminalUpgrade other : TerminalUpgrade.values()) {
                check(upgraded.level(other) == (upgrade == other ? 1 : 0), "one upgrade does not grant " + other);
            }
            check(upgraded.revision() == 1, "level mutation advances the item revision");
        }
        check(
                TerminalConfig.ruleCapacity(0) == 0
                        && TerminalConfig.ruleCapacity(1) == 1
                        && TerminalConfig.ruleCapacity(2) == 4
                        && TerminalConfig.ruleCapacity(3) == 9,
                "quantum has the promised locked/one/four/nine rule capacities");
    }

    private void codecsAndValidation() {
        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Exact quantum sample"));
        var rules =
                new ArrayList<>(
                        List.of(
                                new QuantumRule(40, ItemResource.of(named), QuantumRule.SUPPLY, 16, true),
                                new QuantumRule(12, ItemResource.EMPTY, QuantumRule.KEEP, 0, false)));
        TerminalData data = TerminalData.FRESH.withLevel(TerminalUpgrade.QUANTUM, 3).withRules(rules).withEnabled(true);
        rules.clear();
        check(
                data.rules().size() == 2 && data.revision() == 3,
                "immutable rule list and revision survive caller mutation");
        var ops = RegistryOps.create(NbtOps.INSTANCE, fixture.level.registryAccess());
        var encoded = TerminalData.CODEC.encodeStart(ops, data).getOrThrow();
        check(
                TerminalData.CODEC.parse(ops, encoded).getOrThrow().equals(data),
                "bounded codec retains offhand, disabled rules and exact named item components");
        ItemStack portable = fixture.terminal(data);
        var itemNbt = ItemStack.CODEC.encodeStart(ops, portable).getOrThrow();
        ItemStack restored = ItemStack.CODEC.parse(ops, itemNbt).getOrThrow();
        check(
                TerminalData.get(restored).equals(data)
                        && restored.get(ModDataComponents.NETWORK_LINK.get())
                                .equals(portable.get(ModDataComponents.NETWORK_LINK.get())),
                "real item save/load carries both progression and network binding without player identity");
        check(TerminalData.get(portable.copy()).equals(data), "normal item copy preserves portable settings");
        expectInvalid(() -> new QuantumRule(36, ItemResource.of(Items.IRON_INGOT), QuantumRule.SUPPLY, 1, true));
        expectInvalid(() -> new QuantumRule(1, ItemResource.EMPTY, QuantumRule.SUPPLY, 1, true));
        expectInvalid(() -> new QuantumRule(1, ItemResource.of(Items.ENDER_PEARL), QuantumRule.SUPPLY, 17, true));
        expectInvalid(() -> new QuantumRule(1, ItemResource.of(Items.IRON_PICKAXE), QuantumRule.SUPPLY, 2, true));
        expectInvalid(() -> new QuantumRule(1, ItemResource.of(portable), QuantumRule.DEPOSIT_ALL, 1, true));
        expectInvalid(() -> data.withRules(List.of(data.rules().getFirst(), data.rules().getFirst())));
        var invalid = (CompoundTag) encoded.copy();
        invalid.putInt("quantum", 4);
        check(
                TerminalData.CODEC.parse(ops, invalid).error().isPresent(),
                "codec rejects levels above fixed quantum maximum");
        var malformedRule =
                (CompoundTag)
                        QuantumRule.CODEC
                                .encodeStart(
                                        ops,
                                        new QuantumRule(
                                                1, ItemResource.of(Items.IRON_INGOT), QuantumRule.DEPOSIT_ALL, 1, true))
                                .getOrThrow();
        var filter = (CompoundTag) malformedRule.get("filter");
        var components = new CompoundTag();
        components.putInt("minecraft:max_damage", 100);
        filter.put("components", components);
        check(
                QuantumRule.CODEC.parse(ops, malformedRule).error().isPresent(),
                "malformed stack components fail codec decoding instead of becoming unrestricted ANY");
    }

    private void expectInvalid(Runnable operation) {
        boolean rejected = false;
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        check(rejected, "invalid saved rule or item sample is rejected");
    }

    private void purchases() {
        fixture.reset();
        ItemStack terminal = fixture.terminal(TerminalData.FRESH);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1));
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        var result = TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0);
        check(
                result.success() && TerminalData.get(terminal).canCraft() && fixture.storage.getTotalStored() == 0,
                "network resources and exactly one held terminal level commit together");
        check(
                fixture.controller.getEnergyStorage().getEnergyStored() == energy,
                "upgrade purchases have no hidden FE charge");
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success(),
                "repeating an old purchase cannot grant or charge a second level");
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.PATTERNS, 1));
        int stock = fixture.storage.getTotalStored();
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.PATTERNS, 0, 0).success()
                        && fixture.storage.getTotalStored() == stock
                        && !TerminalData.get(terminal).canPatterns(),
                "a stale expected revision cannot charge a different upgrade");
        check(
                TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.PATTERNS, 0, 1).success()
                        && TerminalData.get(terminal).canCraft()
                        && TerminalData.get(terminal).canPatterns(),
                "independent pattern purchase retains existing crafting development");
        fixture.reset();
        terminal = fixture.terminal(TerminalData.FRESH);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.stock(List.of(new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.IRON_INGOT, 7)));
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.storage.getTotalStored() == 8
                        && TerminalData.get(terminal).equals(TerminalData.FRESH),
                "shortage after a first paid ingredient restores every ingredient and grants no item credit");
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1));
        fixture.bus.getFilterInventory().setStackInSlot(0, new ItemStack(Items.DIAMOND));
        int filteredStock = fixture.storage.getTotalStored();
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.storage.getTotalStored() == filteredStock,
                "network payment respects the exposing bus extraction filter");
    }

    private void purchaseAuthorization() {
        fixture.reset();
        ItemStack terminal = fixture.terminal(TerminalData.FRESH);
        fixture.stock(TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1));
        int stockBeforeAuthorizationChecks = fixture.storage.getTotalStored();
        fixture.player.getInventory().setItem(15, terminal);
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success(),
                "owning a terminal in a bag slot does not authorize a held-menu purchase");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success(),
                "a replaced terminal identity invalidates the original purchase request");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.player.setPos(fixture.pos.getX() + 1_000, fixture.pos.getY(), fixture.pos.getZ());
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success(),
                "wireless range is enforced before payment");
        fixture.player.setPos(fixture.pos.getX() + 2, fixture.pos.getY(), fixture.pos.getZ());
        fixture.controller.getNetwork().setActive(false);
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.storage.getTotalStored() == stockBeforeAuthorizationChecks
                        && TerminalData.get(terminal).equals(TerminalData.FRESH),
                "offline network does not consume or unlock anything");
    }

    private void inventoryPayments() {
        fixture.reset();
        ItemStack terminal = fixture.terminal(TerminalData.FRESH);
        terminal.remove(ModDataComponents.NETWORK_LINK.get());
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.controller.getNetwork().setActive(false);
        fixture.player.getInventory().setItem(9, new ItemStack(Items.CRAFTING_TABLE));
        fixture.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_INGOT, 8));
        fixture.player.getInventory().setItem(10, new ItemStack(Items.REDSTONE, 4));
        check(
                UpgradeResourcePayment.countInventory(fixture.player, ItemResource.of(Items.IRON_INGOT)) == 8
                        && UpgradeResourcePayment.canAfford(
                                TerminalConfig.cost(TerminalUpgrade.CRAFTING, 1), null, fixture.player)
                        && fixture.player.getOffhandItem().getCount() == 8,
                "inventory quote includes offhand and simulation retains every resource");
        check(
                TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && TerminalData.get(terminal).canCraft()
                        && fixture.player.getInventory().getItem(9).isEmpty()
                        && fixture.player.getOffhandItem().isEmpty()
                        && fixture.player.getMainHandItem() == terminal,
                "unbound offline terminal pays from main inventory and offhand without replacing its carrier");

        fixture.reset();
        terminal = fixture.terminal(TerminalData.FRESH);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.stock(List.of(new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.IRON_INGOT, 3)));
        fixture.player.getInventory().setItem(9, new ItemStack(Items.CRAFTING_TABLE));
        fixture.player.getInventory().setItem(10, new ItemStack(Items.IRON_INGOT, 8));
        fixture.player.getInventory().setItem(11, new ItemStack(Items.REDSTONE, 4));
        check(
                UpgradeResourcePayment.countAvailable(
                                fixture.controller.getNetwork(), fixture.player, ItemResource.of(Items.IRON_INGOT))
                        == 11,
                "combined quote includes exact network and inventory amounts");
        check(
                TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.storage.getTotalStored() == 0
                        && fixture.player.getInventory().getItem(9).getCount() == 1
                        && fixture.player.getInventory().getItem(10).getCount() == 3,
                "mixed payment drains network first and only the remaining inventory cost");

        fixture.reset();
        terminal = fixture.terminal(TerminalData.FRESH);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.stock(List.of(new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.IRON_INGOT, 3)));
        fixture.player.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 4));
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.storage.getTotalStored() == 4
                        && fixture.player.getInventory().getItem(9).getCount() == 4
                        && TerminalData.get(terminal).equals(TerminalData.FRESH),
                "late shortage restores both network and inventory after tentative debits");
        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep my named material"));
        fixture.player.getInventory().setItem(10, named);
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.player.getInventory().getItem(10) == named
                        && fixture.storage.getTotalStored() == 4,
                "different inventory components cannot silently satisfy the missing plain ingredient");
        check(
                UpgradeResourcePayment.countInventory(fixture.player, ItemResource.of(terminal)) == 0,
                "wireless carriers are excluded from all upgrade material inventory sources");
    }

    private void creativePurchases() {
        fixture.reset();
        ItemStack terminal = fixture.terminal(TerminalData.FRESH);
        terminal.remove(ModDataComponents.NETWORK_LINK.get());
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        fixture.player.setGameMode(GameType.CREATIVE);
        fixture.controller.getNetwork().setActive(false);
        fixture.player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 5));
        check(
                TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success()
                        && fixture.player.getInventory().getItem(9).getCount() == 5,
                "actual server creative mode unlocks an offline terminal without materials");
        check(
                !TerminalDevelopment.purchase(fixture.player, terminal, TerminalUpgrade.CRAFTING, 0, 0).success(),
                "creative requests still reject stale levels");
        int maximum = TerminalConfig.maxLevel(TerminalUpgrade.CRAFTING);
        for (int current = 1; current < maximum; current++) {
            check(
                    TerminalDevelopment.purchase(
                                    fixture.player,
                                    terminal,
                                    TerminalUpgrade.CRAFTING,
                                    current,
                                    TerminalData.get(terminal).revision())
                            .success(),
                    "creative mode may reach every configured level");
        }
        check(
                !TerminalDevelopment.purchase(
                                fixture.player,
                                terminal,
                                TerminalUpgrade.CRAFTING,
                                maximum,
                                TerminalData.get(terminal).revision())
                        .success(),
                "creative mode still respects the configured maximum");
        fixture.player.setGameMode(GameType.SURVIVAL);
        check(
                !TerminalDevelopment.purchase(
                                        fixture.player,
                                        terminal,
                                        TerminalUpgrade.PATTERNS,
                                        0,
                                        TerminalData.get(terminal).revision())
                                .success()
                        && !TerminalData.get(terminal).canPatterns()
                        && fixture.player.getInventory().getItem(9).getCount() == 5,
                "switching to survival removes free purchase authority and retains unrelated inventory");
    }
}

/** Small real-world fixture shared only by the two terminal domain integration suites. */
final class TerminalCheckFixture {
    final ServerLevel level;
    final BlockPos pos;
    final FakePlayer player;
    final ControllerBlockEntity controller;
    final BulkStorageBlockEntity storage;
    final StorageBusBlockEntity bus;

    TerminalCheckFixture(ServerLevel level, BlockPos pos, String name) {
        this.level = level;
        this.pos = pos;
        for (BlockPos block : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(3, 2, 3))) {
            level.getChunkAt(block);
            level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(pos.east(2), BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(
                pos.east(),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST),
                3);
        controller = (ControllerBlockEntity) level.getBlockEntity(pos);
        storage = (BulkStorageBlockEntity) level.getBlockEntity(pos.east(2));
        bus = (StorageBusBlockEntity) level.getBlockEntity(pos.east());
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        controller.serverTick();
        NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
        player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
        reset();
    }

    void reset() {
        player.containerMenu = player.inventoryMenu;
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.getInventory().setSelectedSlot(0);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5);
        bus.getFilterInventory().setStackInSlot(0, ItemStack.EMPTY);
        bus.setBlacklist(false);
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        controller.getNetwork().setActive(true);
        storage.restoreData(BulkStorageData.EMPTY);
    }

    ItemStack terminal(TerminalData data) {
        var stack = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        stack.set(TerminalFeature.DATA.get(), data);
        stack.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(pos, level.dimension().identifier().toString()));
        return stack;
    }

    void stock(List<ItemStack> stacks) {
        List<BulkStorageData.Cell> cells = new ArrayList<>();
        for (ItemStack stack : stacks) {
            cells.add(new BulkStorageData.Cell(cells.size(), ItemResource.of(stack), stack.getCount()));
        }
        storage.restoreData(new BulkStorageData(cells));
    }
}
