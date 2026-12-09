package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalSearch;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerData;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultData;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSamples;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSnapshot;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncNetworkResourcesPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalChemicalClickPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;
import java.util.UUID;

/** Server integration checks for GasDrawer, GasVault, gas upgrades, StorageBus deduplication, Monitor & Terminal. */
final class GasStorageChecks {
    private static final ChemicalResource HYDROGEN = ChemicalResource.of("mekanism:hydrogen");
    private static final ChemicalResource OXYGEN = ChemicalResource.of("mekanism:oxygen");
    private static final ChemicalResource FISSILE_FUEL = ChemicalResource.of("mekanism:fissile_fuel");

    private final ServerLevel level;
    private int checks;
    private int fixtureIndex;

    private GasStorageChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new GasStorageChecks(level);
        suite.gasDrawerLifecycleAndScaling();
        suite.gasVaultCellsUpgradesAndMenu();
        suite.networkGasAggregationMonitorAndTerminal();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("GasStorage: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(31_000 + fixtureIndex++ * 48, 130, 31_000);
        final ControllerBlockEntity controller;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-3, -1, -4), pos.offset(10, 2, 6))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(pos);
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getEnergyStorage().setEnergyDirectly(50_000);
            controller.getNetwork().setActive(true);
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "GasTester"));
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

    private void gasDrawerLifecycleAndScaling() {
        var fixture = new Fixture();
        BlockPos drawerPos = fixture.pos.east();
        level.setBlock(drawerPos, GasFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);

        var drawer = (GasDrawerBlockEntity) level.getBlockEntity(drawerPos);
        check(drawer != null && drawer.getCapacityMb() == 64_000L, "fresh gas drawer starts at 64 buckets");
        var handler = drawer.getChemicalHandler();
        check(!drawer.toggleLock(), "empty gas drawer refuses to lock");

        // Simulated insert does not mutate state.
        check(handler.insert(0, HYDROGEN, 10_000L, true) == 10_000L, "simulated hydrogen insert succeeds");
        check(
                drawer.getStoredAmount() == 0L && drawer.getStoredChemical().isEmpty(),
                "simulated insert leaves drawer empty");

        // Real insert clamps to base 64 B and rejects mismatched gases.
        check(handler.insert(0, HYDROGEN, 90_000L, false) == 64_000L, "insert clamps to base 64 B limit");
        check(handler.insert(0, OXYGEN, 1_000L, false) == 0L, "mismatched gas rejected");
        check(
                drawer.getStoredAmount() == 64_000L && drawer.getStoredChemical().equals(HYDROGEN),
                "drawer commits 64k mB hydrogen");

        // Controller upgrade scales capacity up to 256k mB at level 1.
        fixture.develop(DevelopmentAttribute.GAS_DRAWER_CAPACITY, 1);
        check(drawer.getCapacityMb() == 256_000L, "level 1 controller scales gas drawer to 256 B");
        check(handler.insert(0, HYDROGEN, 136_000L, false) == 136_000L, "expanded drawer accepts up to 200k mB");
        check(drawer.getStoredAmount() == 200_000L, "drawer now stores 200k mB");

        // Disconnect preserves over-capacity gas while blocking new inserts.
        drawer.setNetwork(null);
        check(drawer.getCapacityMb() == 64_000L, "disconnected drawer falls back to 64k mB capacity");
        check(drawer.getStoredAmount() == 200_000L, "disconnected drawer keeps all 200k mB safely");
        check(handler.insert(0, HYDROGEN, 1_000L, false) == 0L, "over-capacity drawer blocks new inserts");
        check(handler.extract(0, HYDROGEN, 50_000L, false) == 50_000L, "over-capacity drawer permits extraction");
        check(drawer.getStoredAmount() == 150_000L, "extraction reduces over-capacity drawer cleanly");

        // Lock preserves filter at 0 mB until unlocked.
        check(drawer.toggleLock() && drawer.isLocked(), "non-empty drawer locks to stored gas");
        check(handler.extract(0, HYDROGEN, 150_000L, false) == 150_000L, "draining locked drawer empties volume");
        check(
                drawer.getStoredAmount() == 0L && drawer.getStoredChemical().equals(HYDROGEN),
                "locked empty drawer remembers hydrogen");
        check(handler.insert(0, OXYGEN, 1_000L, false) == 0L, "locked empty drawer rejects oxygen");
        check(handler.insert(0, HYDROGEN, 8_000L, false) == 8_000L, "locked empty drawer accepts hydrogen again");

        // Codec / Data Component round-trip.
        GasDrawerData snapshot = drawer.getDrawerData();
        var nbt = GasDrawerData.CODEC.encodeStart(NbtOps.INSTANCE, snapshot).getOrThrow();
        GasDrawerData decoded = GasDrawerData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        check(decoded.equals(snapshot), "gas drawer data component round-trips through NBT");
        check(drawer.toggleLock() && !drawer.isLocked(), "drawer unlocks cleanly");
    }

    private void gasVaultCellsUpgradesAndMenu() {
        var fixture = new Fixture();
        BlockPos vaultPos = fixture.pos.east();
        level.setBlock(vaultPos, GasFeature.VAULT_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);

        var vault = (GasVaultBlockEntity) level.getBlockEntity(vaultPos);
        check(
                vault != null && vault.getActiveSlots() == 27 && vault.getCellCapacityMb() == 32_000L,
                "fresh gas vault starts at 27x32B");
        var handler = vault.getChemicalHandler();

        check(handler.insert(27, HYDROGEN, 1_000L, false) == 0L, "locked cell 27 rejects insertion at level 0");
        check(handler.insert(0, HYDROGEN, 50_000L, false) == 32_000L, "cell 0 clamps at base 32B");
        check(handler.insert(1, OXYGEN, 12_000L, false) == 12_000L, "cell 1 accepts oxygen independently");

        fixture.develop(DevelopmentAttribute.GAS_VAULT_SLOTS, 3);
        fixture.develop(DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY, 2);
        check(
                vault.getActiveSlots() == 54 && vault.getCellCapacityMb() == 512_000L,
                "upgraded gas vault reaches 54 cells of 512B");
        check(handler.insert(40, FISSILE_FUEL, 200_000L, false) == 200_000L, "unlocked cell 40 accepts 200B fuel");

        // Disconnect preserves closed cell 40 while blocking new inserts into it.
        vault.setNetwork(null);
        check(
                vault.getActiveSlots() == 27 && vault.getCellAmount(40) == 200_000L,
                "disconnected gas vault preserves closed cell 40");
        check(
                handler.insert(40, FISSILE_FUEL, 1_000L, false) == 0L,
                "closed cell 40 blocks insertion after disconnect");
        check(
                handler.extract(40, FISSILE_FUEL, 25_000L, false) == 25_000L,
                "closed cell 40 remains extractable after disconnect");
        check(vault.getCellAmount(40) == 175_000L, "extraction from closed cell 40 succeeds");

        // Real GasVaultMenu reads cells accurately.
        fixture.player.setPos(vaultPos.getX() + 0.5, vaultPos.getY(), vaultPos.getZ() + 1.5);
        var menu = new GasVaultMenu(88, fixture.player.getInventory(), vault);
        check(
                menu.getCellChemical(0).equals(HYDROGEN)
                        && menu.getCellAmount(0) == 32_000L
                        && menu.getCellChemical(40).equals(FISSILE_FUEL)
                        && menu.getCellAmount(40) == 175_000L,
                "GasVaultMenu exposes stored cells cleanly");

        // Data component codec round-trip.
        GasVaultData data = vault.getVaultData();
        var nbt = GasVaultData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(GasVaultData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data), "gas vault data round-trips");
    }

    private void networkGasAggregationMonitorAndTerminal() {
        var fixture = new Fixture();
        BlockPos drawerPos = fixture.pos.east();
        BlockPos vaultPos = fixture.pos.west();
        BlockPos gridPos = fixture.pos.south();
        BlockPos monitorPos = fixture.pos.south(2);
        BlockPos busPos = fixture.pos.east().north();

        level.setBlock(drawerPos, GasFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(vaultPos, GasFeature.VAULT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(gridPos, ModBlocks.GRID.get().defaultBlockState(), 3);
        level.setBlock(
                monitorPos,
                MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.SOUTH),
                3);
        // Attach a StorageBus facing SOUTH toward the GasDrawer to verify deduplication.
        level.setBlock(
                busPos,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(fixture.pos.north(), ModBlocks.CABLE.get().defaultBlockState(), 3);

        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var drawer = (GasDrawerBlockEntity) level.getBlockEntity(drawerPos);
        var vault = (GasVaultBlockEntity) level.getBlockEntity(vaultPos);
        var grid = (GridBlockEntity) level.getBlockEntity(gridPos);
        var monitor = (MonitorBlockEntity) level.getBlockEntity(monitorPos);

        check(drawer.getChemicalHandler().insert(0, HYDROGEN, 40_000L, false) == 40_000L, "seed 40B hydrogen drawer");
        check(vault.getChemicalHandler().insert(0, HYDROGEN, 20_000L, false) == 20_000L, "seed 20B hydrogen vault");
        check(vault.getChemicalHandler().insert(1, OXYGEN, 8_000L, false) == 8_000L, "seed 8B oxygen vault");

        List<ResourceNetwork.ChemicalEntry> gases = network.getAllStoredChemicals();
        check(gases.size() == 2, "network aggregates two distinct gases across drawer, vault, and bus");
        check(
                network.getMonitorChemicalAmount(Identifier.fromNamespaceAndPath("mekanism", "hydrogen")) == 60_000L,
                "hydrogen total is 60,000 mB without double-counting StorageBus");
        check(
                network.getMonitorChemicalAmount(Identifier.fromNamespaceAndPath("mekanism", "oxygen")) == 8_000L,
                "oxygen total is 8,000 mB");

        // Priority insertion fills GasDrawer (priority 100) before GasVault (priority 0).
        check(network.insertChemical(HYDROGEN, 10_000L, false) == 10_000L, "network inserts 10B hydrogen");
        check(
                drawer.getStoredAmount() == 50_000L && vault.getCellAmount(0) == 20_000L,
                "network inserts hydrogen into high-priority GasDrawer first");

        // Extraction drains cleanly across network.
        check(network.extractChemical(HYDROGEN, 25_000L, false) == 25_000L, "network extracts 25B hydrogen");
        check(
                network.getMonitorChemicalAmount(Identifier.fromNamespaceAndPath("mekanism", "hydrogen")) == 45_000L,
                "remaining network hydrogen equals 45,000 mB");

        // Monitor GAS source validation & live sampling.
        MonitorSettings invalidGas =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.GAS, MonitorSettings.BAR, "mekanism:empty", "")));
        check(!invalidGas.registryValid(), "MonitorSettings rejects mekanism:empty gas");

        MonitorSettings gasSettings =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.GAS, MonitorSettings.BAR, "mekanism:hydrogen", "", 90)));
        check(gasSettings.registryValid(), "MonitorSettings accepts mekanism:hydrogen gas");
        monitor.serverTick();
        check(
                monitor.updateSettings(gasSettings, monitor.getSettingsRevision()),
                "MonitorBlockEntity accepts GAS widget settings");

        MonitorSnapshot snapshot = MonitorSamples.collect(network, gasSettings);
        check(snapshot.active() && snapshot.rows().size() == 1, "MonitorSamples produces 1 active gas row");
        MonitorSnapshot.Row gasRow = snapshot.rows().getFirst();
        check(
                gasRow.value().equals("45 B")
                        && gasRow.item().equals("chemical:mekanism:hydrogen")
                        && Math.abs(gasRow.progress() - 0.5f) < 0.001f,
                "Monitor GAS row aggregates 45 B / 90 B target with chemical icon prefix");

        // Terminal GridMenu gas listing, payload round-trips, and search.
        fixture.player.setPos(gridPos.getX() + 0.5, gridPos.getY(), gridPos.getZ() + 1.5);
        GridMenu gridMenu = new GridMenu(96, fixture.player.getInventory(), grid);
        List<ResourceNetwork.ChemicalEntry> menuGases = gridMenu.getStoredChemicals();
        check(
                menuGases.size() == 2 && menuGases.get(0).amount() == 45_000L && menuGases.get(1).amount() == 8_000L,
                "GridMenu exposes sorted stored network gases");

        SyncNetworkResourcesPayload syncPayload =
                new SyncNetworkResourcesPayload(96, List.of(), menuGases, gridMenu.getNetworkPools());
        RegistryFriendlyByteBuf syncBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            SyncNetworkResourcesPayload.STREAM_CODEC.encode(syncBuf, syncPayload);
            SyncNetworkResourcesPayload decoded = SyncNetworkResourcesPayload.STREAM_CODEC.decode(syncBuf);
            check(
                    decoded.equals(syncPayload) && syncBuf.readableBytes() == 0,
                    "SyncNetworkResourcesPayload round-trips chemical entries");
        } finally {
            syncBuf.release();
        }

        for (ChemicalResource target : List.of(HYDROGEN, ChemicalResource.EMPTY)) {
            TerminalChemicalClickPayload clickPayload = new TerminalChemicalClickPayload(96, target, 1);
            RegistryFriendlyByteBuf clickBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                TerminalChemicalClickPayload.STREAM_CODEC.encode(clickBuf, clickPayload);
                TerminalChemicalClickPayload decoded = TerminalChemicalClickPayload.STREAM_CODEC.decode(clickBuf);
                check(
                        decoded.equals(clickPayload) && clickBuf.readableBytes() == 0,
                        "TerminalChemicalClickPayload round-trips for " + target.id());
            } finally {
                clickBuf.release();
            }
        }

        check(TerminalSearch.matchesChemical(HYDROGEN, "водород"), "chemical search matches Russian name");
        check(TerminalSearch.matchesChemical(HYDROGEN, "@mekanism hydro*"), "chemical search matches @mod + wildcard");
        check(!TerminalSearch.matchesChemical(OXYGEN, "hydrogen"), "chemical search filters non-matching gas");

        // StorageBus-only gas drawer joins network without a direct cable.
        BlockPos busOnlyCable = fixture.pos.north(2);
        BlockPos busOnlyBus = fixture.pos.north(3);
        BlockPos busOnlyDrawer = fixture.pos.north(4);
        level.setBlock(busOnlyCable, ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(
                busOnlyBus,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.NORTH),
                3);
        level.setBlock(busOnlyDrawer, GasFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        network.setActive(true);
        var remoteDrawer = (GasDrawerBlockEntity) level.getBlockEntity(busOnlyDrawer);
        check(remoteDrawer != null && remoteDrawer.getNetwork() == network, "StorageBus-only GasDrawer joins network");
        check(
                remoteDrawer.getChemicalHandler().insert(0, FISSILE_FUEL, 12_000L, false) == 12_000L,
                "seed 12B fuel in StorageBus-only drawer");
        check(
                network.getMonitorChemicalAmount(FISSILE_FUEL.id()) == 12_000L,
                "StorageBus-only GasDrawer exposes gas to network without double-counting");
    }
}
