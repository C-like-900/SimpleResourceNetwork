package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlock;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Dedicated-server integration checks for universal Import Bus, Export Bus, Storage Bus filters across all 7 resource
 * types, universal Network Gateway (EXTRACT/INSERT + mutual-loop safety), and universal Interface fluid/gas/FE intake.
 */
final class UniversalBusGatewayChecks {
    private static final int BASE_X = 390;
    private static final int BASE_Y = 120;
    private static final int BASE_Z = 340;
    private static final ChemicalResource OXYGEN = new ChemicalResource(Identifier.parse("mekanism:oxygen"));
    private static final ChemicalResource HYDROGEN = new ChemicalResource(Identifier.parse("mekanism:hydrogen"));

    private final ServerLevel level;
    private int checks;

    private UniversalBusGatewayChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        UniversalBusGatewayChecks suite = new UniversalBusGatewayChecks(level);
        suite.universalImportAndExportBuses();
        suite.universalStorageBusFiltering();
        suite.universalGatewayAndLoopSafety();
        suite.universalInterfaceIntake();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("UniversalBusGatewayChecks: " + message);
        }
    }

    private BlockEntity place(int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        level.getChunkAt(pos);
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private void clearBox(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (BlockPos pos : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void activate(ControllerBlockEntity controller) {
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);
    }

    private void tickImport(ImportBusBlockEntity bus, int ticks) {
        for (int i = 0; i < ticks; i++) {
            bus.serverTick();
        }
    }

    private void tickExport(ExportBusBlockEntity bus, int ticks) {
        for (int i = 0; i < ticks; i++) {
            bus.serverTick();
        }
    }

    private void universalImportAndExportBuses() {
        int ox = BASE_X;
        int oy = BASE_Y;
        int oz = BASE_Z;
        clearBox(ox - 1, oy - 1, oz - 2, ox + 12, oy + 3, oz + 8);

        // Network with native storages for all non-item types
        var ctrl = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 2, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 3, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 4, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 5, oy, oz, ModBlocks.CABLE.get().defaultBlockState());

        var netFluid =
                (FluidDrawerBlockEntity) place(ox, oy, oz - 1, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var netGas =
                (GasDrawerBlockEntity) place(ox + 1, oy, oz - 1, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        var netEnergy =
                (EnergyCellBlockEntity) place(ox + 2, oy, oz - 1, EnergyCellFeature.BLOCK.get().defaultBlockState());
        var netXp = (XpObeliskBlockEntity) place(ox + 3, oy, oz - 1, XpObeliskFeature.BLOCK.get().defaultBlockState());
        var netSource =
                (SourceVesselBlockEntity)
                        place(ox + 4, oy, oz - 1, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
        var netSoul =
                (SoulPhylacteryBlockEntity)
                        place(ox + 5, oy, oz - 1, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());

        // ImportBus facing SOUTH toward external containers at (ox+1, oy, oz+2)
        var imp =
                (ImportBusBlockEntity)
                        place(
                                ox + 1,
                                oy,
                                oz + 1,
                                ModBlocks.IMPORT_BUS
                                        .get()
                                        .defaultBlockState()
                                        .setValue(ImportBusBlock.FACING, Direction.SOUTH));
        // ExportBus facing SOUTH toward external containers at (ox+4, oy, oz+2)
        var exp =
                (ExportBusBlockEntity)
                        place(
                                ox + 4,
                                oy,
                                oz + 1,
                                ModBlocks.EXPORT_BUS
                                        .get()
                                        .defaultBlockState()
                                        .setValue(ExportBusBlock.FACING, Direction.SOUTH));

        activate(ctrl);

        // 1. Fluid import (empty filter = all) & filtered export (Water snapshot)
        var extFluidSrc =
                (FluidDrawerBlockEntity) place(ox + 1, oy, oz + 2, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        try (Transaction tx = Transaction.openRoot()) {
            extFluidSrc.getFluidHandler().insert(0, FluidResource.of(Fluids.WATER), 2_000, tx);
            tx.commit();
        }
        tickImport(imp, 20);
        check(netFluid.getStoredAmount() == 1_000L, "universal ImportBus pulls 1000 mB fluid into network");

        var extFluidDst =
                (FluidDrawerBlockEntity) place(ox + 4, oy, oz + 2, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofFluid(FluidResource.of(Fluids.WATER)));
        tickExport(exp, 20);
        check(
                extFluidDst.getStoredAmount() == 1_000L && netFluid.getStoredAmount() == 0L,
                "universal ExportBus pushes filtered fluid snapshot out of network");

        // 2. Gas import (with Oxygen whitelist; rejects Hydrogen!) & export
        var extGasSrc =
                (GasDrawerBlockEntity) place(ox + 1, oy, oz + 2, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        extGasSrc.getChemicalHandler().insert(0, HYDROGEN, 2_000L, false);
        imp.getUniversalFilter().set(0, BusFilterEntry.ofGas(OXYGEN));
        tickImport(imp, 20);
        check(netGas.getStoredAmount() == 0L, "ImportBus gas whitelist blocks non-matching Hydrogen");
        extGasSrc.getChemicalHandler().extract(0, HYDROGEN, 2_000L, false);
        extGasSrc.getChemicalHandler().insert(0, OXYGEN, 2_000L, false);
        tickImport(imp, 20);
        check(netGas.getStoredAmount() == 1_000L, "ImportBus gas whitelist pulls matching Oxygen into network");

        var extGasDst =
                (GasDrawerBlockEntity) place(ox + 4, oy, oz + 2, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofGas(OXYGEN));
        tickExport(exp, 20);
        check(
                extGasDst.getStoredAmount() == 1_000L && netGas.getStoredAmount() == 0L,
                "ExportBus pushes filtered Oxygen gas out of network");

        // 3. Energy (FE), XP, Source, and Soul import & export via essence snapshots
        // EnergyCell external sides are input-only by design, so use a standalone Controller as external FE source.
        var extEnergySrc =
                (ControllerBlockEntity) place(ox + 1, oy, oz + 2, ModBlocks.CONTROLLER.get().defaultBlockState());
        extEnergySrc.getEnergyStorage().setEnergyDirectly(10_000);
        imp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.ENERGY));
        tickImport(imp, 20);
        check(netEnergy.getStoredEnergy() == 4_096L, "ImportBus imports FE energy via ENERGY filter snapshot");

        var extEnergyDst =
                (EnergyCellBlockEntity) place(ox + 4, oy, oz + 2, EnergyCellFeature.BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.ENERGY));
        tickExport(exp, 20);
        check(
                extEnergyDst.getStoredEnergy() == 4_000L && netEnergy.getStoredEnergy() == 96L,
                "ExportBus exports FE energy via ENERGY filter snapshot (capped by EnergyCell base transfer)");

        var extXpSrc =
                (XpObeliskBlockEntity) place(ox + 1, oy, oz + 2, XpObeliskFeature.BLOCK.get().defaultBlockState());
        extXpSrc.insertXp(500L);
        imp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.EXPERIENCE));
        tickImport(imp, 20);
        check(netXp.getStoredXp() == 100L, "ImportBus imports XP points via EXPERIENCE snapshot");

        var extXpDst =
                (XpObeliskBlockEntity) place(ox + 4, oy, oz + 2, XpObeliskFeature.BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.EXPERIENCE));
        tickExport(exp, 20);
        check(extXpDst.getStoredXp() == 100L && netXp.getStoredXp() == 0L, "ExportBus exports XP points");

        var extSourceSrc =
                (SourceVesselBlockEntity)
                        place(ox + 1, oy, oz + 2, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
        extSourceSrc.insertSource(400L);
        imp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.SOURCE));
        tickImport(imp, 20);
        check(netSource.getStoredSource() == 100L, "ImportBus imports Source via SOURCE snapshot");

        var extSourceDst =
                (SourceVesselBlockEntity)
                        place(ox + 4, oy, oz + 2, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.SOURCE));
        tickExport(exp, 20);
        check(extSourceDst.getStoredSource() == 100L && netSource.getStoredSource() == 0L, "ExportBus exports Source");

        var extSoulSrc =
                (SoulPhylacteryBlockEntity)
                        place(ox + 1, oy, oz + 2, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());
        extSoulSrc.insertSouls(10L);
        imp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.SOULS));
        tickImport(imp, 20);
        check(netSoul.getStoredSouls() == 2L, "ImportBus imports Souls via SOUL snapshot");

        var extSoulDst =
                (SoulPhylacteryBlockEntity)
                        place(ox + 4, oy, oz + 2, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());
        exp.getUniversalFilter().set(0, BusFilterEntry.ofPool(NetworkPoolType.SOULS));
        tickExport(exp, 20);
        check(extSoulDst.getStoredSouls() == 2L && netSoul.getStoredSouls() == 0L, "ExportBus exports Souls");

        // Verify NBT persistence of UniversalBusFilter across save/reload
        var savedTag = exp.saveCustomOnly(level.registryAccess());
        var reloaded = new ExportBusBlockEntity(exp.getBlockPos(), exp.getBlockState());
        reloaded.setLevel(level);
        reloaded.loadWithComponents(
                net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
        check(
                reloaded.getUniversalFilter().get(0).kind() == BusFilterEntry.Kind.SOUL,
                "universal filter snapshot persists cleanly across NBT save/reload");
    }

    private void universalStorageBusFiltering() {
        int ox = BASE_X;
        int oy = BASE_Y;
        int oz = BASE_Z + 12;
        clearBox(ox - 1, oy - 1, oz - 1, ox + 6, oy + 2, oz + 4);

        var ctrl = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        var bus =
                (StorageBusBlockEntity)
                        place(
                                ox + 2,
                                oy,
                                oz,
                                ModBlocks.STORAGE_BUS
                                        .get()
                                        .defaultBlockState()
                                        .setValue(StorageBusBlock.FACING, Direction.EAST));
        var tank = (FluidDrawerBlockEntity) place(ox + 3, oy, oz, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        try (Transaction tx = Transaction.openRoot()) {
            tank.getFluidHandler().insert(0, FluidResource.of(Fluids.LAVA), 3_000, tx);
            tx.commit();
        }
        activate(ctrl);

        // Whitelist WATER only -> LAVA in tank must be hidden from network
        bus.getUniversalFilter().set(0, BusFilterEntry.ofFluid(FluidResource.of(Fluids.WATER)));
        check(
                ctrl.getNetwork().getAllStoredFluids().isEmpty(),
                "StorageBus fluid whitelist hides non-matching Lava tank");

        // Switch whitelist to LAVA -> LAVA becomes visible!
        bus.getUniversalFilter().set(0, BusFilterEntry.ofFluid(FluidResource.of(Fluids.LAVA)));
        check(
                ctrl.getNetwork().getMonitorFluidAmount(Identifier.parse("minecraft:lava")) == 3_000L,
                "StorageBus fluid whitelist exposes matching Lava tank");
    }

    private void universalGatewayAndLoopSafety() {
        int ox = BASE_X + 16;
        int oy = BASE_Y;
        int oz = BASE_Z;
        clearBox(ox - 1, oy - 1, oz - 2, ox + 10, oy + 2, oz + 5);

        // Network A (ox..ox+2) exposes resources via Gateway A at (ox+2, oy, oz) in EXTRACT mode
        var ctrlA = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        var fluidA =
                (FluidDrawerBlockEntity) place(ox, oy, oz - 1, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var gasA = (GasDrawerBlockEntity) place(ox + 1, oy, oz - 1, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        var xpA = (XpObeliskBlockEntity) place(ox, oy, oz + 1, XpObeliskFeature.BLOCK.get().defaultBlockState());
        var gwA =
                (NetworkGatewayBlockEntity)
                        place(
                                ox + 2,
                                oy,
                                oz,
                                GatewayFeature.BLOCK
                                        .get()
                                        .defaultBlockState()
                                        .setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT));

        // Network B (ox+3..ox+5) connects StorageBus facing WEST into Gateway A!
        place(
                ox + 3,
                oy,
                oz,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.WEST));
        place(ox + 4, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        var ctrlB = (ControllerBlockEntity) place(ox + 5, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());

        try (Transaction tx = Transaction.openRoot()) {
            fluidA.getFluidHandler().insert(0, FluidResource.of(Fluids.WATER), 4_000, tx);
            tx.commit();
        }
        gasA.getChemicalHandler().insert(0, OXYGEN, 3_000L, false);
        xpA.insertXp(250L);

        activate(ctrlA);
        activate(ctrlB);

        ResourceNetwork netB = ctrlB.getNetwork();
        check(
                netB.getMonitorFluidAmount(Identifier.parse("minecraft:water")) == 4_000L,
                "NetworkGateway EXTRACT exposes fluids across networks via StorageBus");
        check(
                netB.getMonitorChemicalAmount(OXYGEN.id()) == 3_000L,
                "NetworkGateway EXTRACT exposes gases across networks via StorageBus");
        check(
                netB.getPoolSummary(NetworkPoolType.EXPERIENCE).stored() == 250L,
                "NetworkGateway EXTRACT exposes XP pool across networks via StorageBus");

        try (Transaction tx = Transaction.openRoot()) {
            int pulled = netB.extractFluid(FluidResource.of(Fluids.WATER), 1_500, tx);
            if (pulled > 0) {
                tx.commit();
            }
            check(pulled == 1_500 && fluidA.getStoredAmount() == 2_500L, "Network B extracts fluid via Gateway A");
        }
        check(
                netB.extractChemical(OXYGEN, 1_000L, false) == 1_000L && gasA.getStoredAmount() == 2_000L,
                "Network B extracts gas via Gateway A");
        check(
                netB.extractPool(NetworkPoolType.EXPERIENCE, 100L) == 100L && xpA.getStoredXp() == 150L,
                "Network B extracts XP via Gateway A");

        // Switch Gateway A to INSERT mode and verify Network B pushes Fluid, Gas, and XP into Network A!
        level.setBlock(
                gwA.getBlockPos(), gwA.getBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.INSERT), 3);
        try (Transaction tx = Transaction.openRoot()) {
            int pushed = netB.insertFluid(FluidResource.of(Fluids.WATER), 500, tx);
            if (pushed > 0) {
                tx.commit();
            }
            check(pushed == 500 && fluidA.getStoredAmount() == 3_000L, "Network B inserts fluid via INSERT Gateway A");
        }
        check(
                netB.insertChemical(OXYGEN, 500L, false) == 500L && gasA.getStoredAmount() == 2_500L,
                "Network B inserts gas via INSERT Gateway A");
        check(
                netB.insertPool(NetworkPoolType.EXPERIENCE, 50L) == 50L && xpA.getStoredXp() == 200L,
                "Network B inserts XP via INSERT Gateway A");

        // Mutual loop check: Network B exposes Gateway B -> Network A StorageBus points at Gateway B!
        place(ox + 1, oy, oz + 2, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 1, oy, oz + 1, ModBlocks.CABLE.get().defaultBlockState());
        place(
                ox + 2,
                oy,
                oz + 2,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST));
        place(
                ox + 3,
                oy,
                oz + 2,
                GatewayFeature.BLOCK.get().defaultBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT));
        place(ox + 4, oy, oz + 2, ModBlocks.CABLE.get().defaultBlockState());
        place(ox + 4, oy, oz + 1, ModBlocks.CABLE.get().defaultBlockState());
        level.setBlock(
                gwA.getBlockPos(), gwA.getBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT), 3);
        activate(ctrlA);
        activate(ctrlB);
        check(
                ctrlA.getNetwork().getMonitorFluidAmount(Identifier.parse("minecraft:water")) == 3_000L
                        && ctrlB.getNetwork().getMonitorChemicalAmount(OXYGEN.id()) == 2_500L
                        && ctrlA.getNetwork().getPoolSummary(NetworkPoolType.EXPERIENCE).stored() == 200L,
                "mutual opposing gateways terminate cleanly with zero infinite recursion across fluids, gases, and XP");
    }

    private void universalInterfaceIntake() {
        int ox = BASE_X + 16;
        int oy = BASE_Y;
        int oz = BASE_Z + 12;
        clearBox(ox - 1, oy - 1, oz - 1, ox + 6, oy + 2, oz + 4);

        var ctrl = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        var iface = (InterfaceBlockEntity) place(ox + 2, oy, oz, ModBlocks.INTERFACE.get().defaultBlockState());
        var fluid = (FluidDrawerBlockEntity) place(ox, oy, oz + 1, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var gas = (GasDrawerBlockEntity) place(ox + 1, oy, oz + 1, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        var energy =
                (EnergyCellBlockEntity) place(ox + 1, oy, oz - 1, EnergyCellFeature.BLOCK.get().defaultBlockState());
        activate(ctrl);

        var fluidCap = level.getCapability(Capabilities.Fluid.BLOCK, iface.getBlockPos(), Direction.EAST);
        check(fluidCap != null, "Interface exposes Capabilities.Fluid.BLOCK");
        try (Transaction tx = Transaction.openRoot()) {
            int pushed = fluidCap.insert(0, FluidResource.of(Fluids.WATER), 1_250, tx);
            if (pushed > 0) {
                tx.commit();
            }
            check(
                    pushed == 1_250 && fluid.getStoredAmount() == 1_250L,
                    "Interface routes pushed fluid directly to network");
        }

        var energyCap = level.getCapability(Capabilities.Energy.BLOCK, iface.getBlockPos(), Direction.EAST);
        check(energyCap != null, "Interface exposes Capabilities.Energy.BLOCK");
        // Verify simulated energy insert leaves 0 FE committed!
        try (Transaction sim = Transaction.openRoot()) {
            int simAccepted = energyCap.insert(5_000, sim);
            check(simAccepted == 5_000, "Interface energy sink simulates capacity accurately");
        }
        check(energy.getStoredEnergy() == 0L, "rolled-back Interface energy simulation deposits 0 FE");
        try (Transaction tx = Transaction.openRoot()) {
            int accepted = energyCap.insert(5_000, tx);
            if (accepted > 0) {
                tx.commit();
            }
            check(
                    accepted == 5_000 && energy.getStoredEnergy() == 5_000L,
                    "committed Interface energy insert fills EnergyCell");
        }

        long gasPushed = iface.getChemicalHandler().insert(0, OXYGEN, 750L, false);
        check(gasPushed == 750L && gas.getStoredAmount() == 750L, "Interface routes pushed gas directly to network");
    }
}
