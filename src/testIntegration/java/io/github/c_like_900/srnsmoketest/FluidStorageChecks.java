package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerData;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultData;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.UUID;

/** Server integration checks for FluidDrawer, FluidVault, fluid upgrades, menu transfers and network deduplication. */
final class FluidStorageChecks {
    private static final FluidResource WATER = FluidResource.of(Fluids.WATER);
    private static final FluidResource LAVA = FluidResource.of(Fluids.LAVA);

    private final ServerLevel level;
    private int checks;
    private int fixtureIndex;

    private FluidStorageChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new FluidStorageChecks(level);
        suite.fluidDrawerLifecycleAndScaling();
        suite.fluidVaultCellsUpgradesAndMenu();
        suite.networkFluidAggregationAndDeduplication();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("FluidStorage: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(26_000 + fixtureIndex++ * 48, 130, 26_000);
        final ControllerBlockEntity controller;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(10, 2, 6))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(pos);
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getEnergyStorage().setEnergyDirectly(50_000);
            controller.getNetwork().setActive(true);
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FluidTester"));
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        }

        void develop(DevelopmentAttribute attribute, int target) {
            player.setGameMode(GameType.CREATIVE);
            var menu = new ControllerMenu(99, player.getInventory(), controller);
            player.containerMenu = menu;
            for (int current = controller.getDevelopmentLevel(attribute); current < target; current++) {
                check(
                        menu.clickMenuButton(player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * current)
                                && controller.getDevelopmentLevel(attribute) == current + 1,
                        "controller purchases " + attribute + " level " + (current + 1));
            }
            player.containerMenu = player.inventoryMenu;
            player.setGameMode(GameType.SURVIVAL);
        }
    }

    private void fluidDrawerLifecycleAndScaling() {
        var fixture = new Fixture();
        BlockPos drawerPos = fixture.pos.east();
        level.setBlock(drawerPos, FluidFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);

        var drawer = (FluidDrawerBlockEntity) level.getBlockEntity(drawerPos);
        check(drawer != null && drawer.getCapacityMb() == 32_000, "fresh fluid drawer starts at 32 buckets");
        ResourceHandler<FluidResource> capability =
                level.getCapability(Capabilities.Fluid.BLOCK, drawerPos, Direction.UP);
        check(capability != null, "fluid drawer exposes NeoForge fluid capability");
        check(!drawer.toggleLock(), "empty fluid drawer refuses to lock");

        // Simulated transaction rollback leaves state clean.
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, WATER, 10_000, tx) == 10_000, "simulated water insert succeeds");
        }
        check(
                drawer.getStoredAmount() == 0 && drawer.getStoredFluid().isEmpty(),
                "aborted fluid transaction rolls back");

        // Committed insert respects base capacity and rejects other fluids.
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, WATER, 50_000, tx) == 32_000, "insert clamps to base 32 bucket limit");
            check(capability.insert(0, LAVA, 1_000, tx) == 0, "mismatched fluid rejected");
            tx.commit();
        }
        check(
                drawer.getStoredAmount() == 32_000 && drawer.getStoredFluid().equals(WATER),
                "drawer commits 32k mB water");

        // Controller upgrade scales capacity up to 128k mB at level 1 and 32,768k mB at level 5.
        fixture.develop(DevelopmentAttribute.FLUID_DRAWER_CAPACITY, 1);
        check(drawer.getCapacityMb() == 128_000, "level 1 controller scales fluid drawer to 128 buckets");
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, WATER, 68_000, tx) == 68_000, "expanded drawer accepts up to 100k mB");
            tx.commit();
        }
        check(drawer.getStoredAmount() == 100_000, "drawer now stores 100k mB");

        // Disconnect preserves over-capacity fluid while blocking new inserts.
        drawer.setNetwork(null);
        check(drawer.getCapacityMb() == 32_000, "disconnected drawer falls back to 32k mB capacity");
        check(drawer.getStoredAmount() == 100_000, "disconnected drawer keeps all 100k mB safely");
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, WATER, 1_000, tx) == 0, "over-capacity drawer blocks new inserts");
            check(capability.extract(0, WATER, 20_000, tx) == 20_000, "over-capacity drawer permits extraction");
            tx.commit();
        }
        check(drawer.getStoredAmount() == 80_000, "extraction reduces over-capacity drawer cleanly");

        // Lock preserves filter at 0 mB until unlocked.
        check(drawer.toggleLock() && drawer.isLocked(), "non-empty drawer locks to stored fluid");
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.extract(0, WATER, 80_000, tx) == 80_000, "draining locked drawer empties volume");
            tx.commit();
        }
        check(
                drawer.getStoredAmount() == 0 && drawer.getStoredFluid().equals(WATER),
                "locked empty drawer remembers water");
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, LAVA, 1_000, tx) == 0, "locked empty drawer rejects lava");
            check(capability.insert(0, WATER, 4_000, tx) == 4_000, "locked empty drawer accepts water again");
            tx.commit();
        }
        // Codec / Data Component round-trip.
        FluidDrawerData snapshot = drawer.getDrawerData();
        var nbt = FluidDrawerData.CODEC.encodeStart(NbtOps.INSTANCE, snapshot).getOrThrow();
        FluidDrawerData decoded = FluidDrawerData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        check(decoded.equals(snapshot), "fluid drawer data component round-trips through NBT");
        check(drawer.toggleLock() && !drawer.isLocked(), "drawer unlocks cleanly");
    }

    private void fluidVaultCellsUpgradesAndMenu() {
        var fixture = new Fixture();
        BlockPos vaultPos = fixture.pos.east();
        level.setBlock(vaultPos, FluidFeature.VAULT_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);

        var vault = (FluidVaultBlockEntity) level.getBlockEntity(vaultPos);
        check(
                vault != null && vault.getActiveSlots() == 27 && vault.getCellCapacityMb() == 16_000,
                "fresh fluid vault starts at 27x16B");
        ResourceHandler<FluidResource> capability =
                level.getCapability(Capabilities.Fluid.BLOCK, vaultPos, Direction.NORTH);
        check(capability != null, "fluid vault exposes NeoForge fluid capability");

        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(27, WATER, 1_000, tx) == 0, "locked cell 27 rejects insertion at level 0");
            check(capability.insert(0, WATER, 20_000, tx) == 16_000, "cell 0 clamps at base 16B");
            check(capability.insert(1, LAVA, 4_000, tx) == 4_000, "cell 1 accepts lava independently");
            tx.commit();
        }

        fixture.develop(DevelopmentAttribute.FLUID_VAULT_SLOTS, 3);
        fixture.develop(DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY, 2);
        check(
                vault.getActiveSlots() == 54 && vault.getCellCapacityMb() == 256_000,
                "upgraded vault reaches 54 cells of 256B");

        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(40, LAVA, 100_000, tx) == 100_000, "unlocked cell 40 accepts 100B lava");
            tx.commit();
        }

        // Disconnect preserves cell 40 while blocking insertion into it.
        vault.setNetwork(null);
        check(
                vault.getActiveSlots() == 27 && vault.getCellAmount(40) == 100_000,
                "disconnected vault preserves closed cell 40");
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(40, LAVA, 1_000, tx) == 0, "closed cell 40 blocks insertion after disconnect");
            check(capability.extract(40, LAVA, 10_000, tx) == 10_000, "closed cell 40 remains extractable");
            tx.commit();
        }
        check(vault.getCellAmount(40) == 90_000, "extraction from closed cell 40 succeeds");

        // Real menu cursor bucket interaction: drain water bucket into cell 2, then fill empty bucket back.
        fixture.player.setPos(vaultPos.getX() + 0.5, vaultPos.getY(), vaultPos.getZ() + 1.5);
        fixture.player.setGameMode(GameType.SURVIVAL);
        var menu = new FluidVaultMenu(77, fixture.player.getInventory(), vault);
        fixture.player.containerMenu = menu;
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        check(menu.handleCellClick(fixture.player, 2, 0, false), "clicking empty cell with water bucket drains it");
        check(
                vault.getCellFluid(2).equals(WATER)
                        && vault.getCellAmount(2) == 1_000
                        && menu.getCarried().is(Items.BUCKET),
                "water bucket converts to empty bucket and adds 1000 mB to cell 2");
        check(menu.handleCellClick(fixture.player, 2, 1, false), "right-clicking cell with empty bucket fills it");
        check(
                vault.getCellAmount(2) == 0
                        && vault.getCellFluid(2).isEmpty()
                        && menu.getCarried().is(Items.WATER_BUCKET),
                "empty bucket refills to water bucket and empties cell 2");
        menu.setCarried(ItemStack.EMPTY);
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        // Data component codec round-trip.
        FluidVaultData data = vault.getVaultData();
        var nbt = FluidVaultData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(
                FluidVaultData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data),
                "fluid vault data round-trips");
    }

    private void networkFluidAggregationAndDeduplication() {
        var fixture = new Fixture();
        BlockPos drawerPos = fixture.pos.east();
        BlockPos vaultPos = fixture.pos.west();
        BlockPos busPos = fixture.pos.east().north();
        level.setBlock(drawerPos, FluidFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(vaultPos, FluidFeature.VAULT_BLOCK.get().defaultBlockState(), 3);
        // Attach a StorageBus facing SOUTH toward the FluidDrawer to verify deduplication.
        level.setBlock(
                busPos,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(fixture.pos.north(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var drawer = (FluidDrawerBlockEntity) level.getBlockEntity(drawerPos);
        var vault = (FluidVaultBlockEntity) level.getBlockEntity(vaultPos);
        try (Transaction tx = Transaction.openRoot()) {
            drawer.getFluidHandler().insert(0, WATER, 10_000, tx);
            vault.getFluidHandler().insert(0, WATER, 5_000, tx);
            vault.getFluidHandler().insert(1, LAVA, 3_000, tx);
            tx.commit();
        }

        List<ResourceNetwork.FluidEntry> fluids = network.getAllStoredFluids();
        check(fluids.size() == 2, "network aggregates two distinct fluid types across drawer, vault and bus");
        check(
                network.getMonitorFluidAmount(BuiltInRegistries.FLUID.getKey(Fluids.WATER)) == 15_000L,
                "water total is 15,000 mB without double-counting the storage bus pointing at the drawer");
        check(
                network.getMonitorFluidAmount(BuiltInRegistries.FLUID.getKey(Fluids.LAVA)) == 3_000L,
                "lava total is 3,000 mB");

        // Priority insertion fills FluidDrawer (priority 100) before FluidVault (priority 0).
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = network.insertFluid(WATER, 4_000, tx);
            check(inserted == 4_000, "network fluid insert succeeds");
            tx.commit();
        }
        check(
                drawer.getStoredAmount() == 14_000 && vault.getCellAmount(0) == 5_000,
                "network inserts water into high-priority FluidDrawer first");

        // Extraction drains cleanly across network.
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = network.extractFluid(WATER, 7_000, tx);
            check(extracted == 7_000, "network extracts 7,000 mB water across vault and drawer");
            tx.commit();
        }
        check(
                network.getMonitorFluidAmount(BuiltInRegistries.FLUID.getKey(Fluids.WATER)) == 12_000L,
                "remaining network water equals 12,000 mB");
    }
}
