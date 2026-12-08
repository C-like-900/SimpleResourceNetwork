package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSamples;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSnapshot;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncNetworkResourcesPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.TerminalFluidClickPayload;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.UUID;

/** Server integration checks for Stage 4: Monitor & Terminal integration of fluids, FE cells, XP, Source, and Souls. */
final class MonitorAndTerminalResourceChecks {
    private final ServerLevel level;
    private int checks;

    private MonitorAndTerminalResourceChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new MonitorAndTerminalResourceChecks(level);
        suite.monitorAndTerminalSpecializedResources();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("MonitorAndTerminalResources: " + message);
        }
    }

    private void monitorAndTerminalSpecializedResources() {
        BlockPos origin = new BlockPos(30_000, 130, 30_000);
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(10, 2, 4))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        // Build one contiguous line of all 6 specialized storage blocks + Grid + Monitor connected to Controller.
        BlockPos controllerPos = origin;
        BlockPos drawerPos = origin.east(1);
        BlockPos vaultPos = origin.east(2);
        BlockPos cellPos = origin.east(3);
        BlockPos xpPos = origin.east(4);
        BlockPos sourcePos = origin.east(5);
        BlockPos soulPos = origin.east(6);
        BlockPos gridPos = origin.east(7);
        BlockPos monitorPos = origin.east(8);

        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(drawerPos, FluidFeature.DRAWER_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(vaultPos, FluidFeature.VAULT_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(cellPos, EnergyCellFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(xpPos, XpObeliskFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(sourcePos, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(soulPos, EssenceFeature.SOUL_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(gridPos, ModBlocks.GRID.get().defaultBlockState(), 3);
        level.setBlock(
                monitorPos,
                MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.SOUTH),
                3);

        var controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        var drawer = (FluidDrawerBlockEntity) level.getBlockEntity(drawerPos);
        var vault = (FluidVaultBlockEntity) level.getBlockEntity(vaultPos);
        var cell = (EnergyCellBlockEntity) level.getBlockEntity(cellPos);
        var xp = (XpObeliskBlockEntity) level.getBlockEntity(xpPos);
        var source = (SourceVesselBlockEntity) level.getBlockEntity(sourcePos);
        var soul = (SoulPhylacteryBlockEntity) level.getBlockEntity(soulPos);
        var grid = (GridBlockEntity) level.getBlockEntity(gridPos);
        var monitor = (MonitorBlockEntity) level.getBlockEntity(monitorPos);

        NetworkGraph.rebuildNetwork(level, controllerPos, controller.getNetwork());
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        ResourceNetwork network = controller.getNetwork();
        network.setActive(true);

        // Populate every specialized storage with distinct verifiable amounts.
        FluidResource water = FluidResource.of(Fluids.WATER);
        FluidResource lava = FluidResource.of(Fluids.LAVA);
        try (Transaction tx = Transaction.openRoot()) {
            check(drawer.getFluidHandler().insert(0, water, 32_000, tx) == 32_000, "insert 32 B water into drawer");
            check(vault.getFluidHandler().insert(0, water, 16_000, tx) == 16_000, "insert 16 B water into vault");
            check(vault.getFluidHandler().insert(1, lava, 8_000, tx) == 8_000, "insert 8 B lava into vault");
            check(cell.getEnergyHandler(null).insert(1_000_000, tx) == 1_000_000, "insert 1M FE into energy cell");
            tx.commit();
        }
        check(xp.insertXp(1_395L) == 1_395L, "insert level-30 XP (1,395 points)");
        check(source.insertSource(25_000L) == 25_000L, "insert 25,000 Source");
        check(soul.insertSouls(420L) == 420L, "insert 420 Souls");

        // --- Monitor validation & live sampling ---
        MonitorSettings invalidFluid =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.FLUID, MonitorSettings.BAR, "minecraft:not_a_fluid", "")));
        check(!invalidFluid.registryValid(), "MonitorSettings rejects unknown fluid ID");

        MonitorSettings settings =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.FLUID, MonitorSettings.BAR, "minecraft:water", "", 64),
                                MonitorSettings.widget(MonitorSettings.TOTAL_ENERGY, MonitorSettings.BAR),
                                MonitorSettings.widget(MonitorSettings.EXPERIENCE, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.SOURCE, MonitorSettings.LABEL),
                                MonitorSettings.widget(MonitorSettings.SOULS, MonitorSettings.ICON)));
        check(settings.registryValid(), "MonitorSettings accepts all five new specialized resource sources");
        monitor.serverTick();
        check(
                monitor.updateSettings(settings, monitor.getSettingsRevision()),
                "real MonitorBlockEntity accepts updated settings with specialized sources");

        MonitorSnapshot snapshot = MonitorSamples.collect(network, settings);
        check(snapshot.active() && snapshot.rows().size() == 5, "MonitorSamples produces 5 active rows");

        MonitorSnapshot.Row fluidRow = snapshot.rows().get(0);
        check(
                fluidRow.value().equals("48 B")
                        && fluidRow.item().equals("fluid:minecraft:water")
                        && Math.abs(fluidRow.progress() - 0.75f) < 0.001f,
                "Monitor FLUID row aggregates drawer+vault water (48 B / 64 B target)");

        MonitorSnapshot.Row energyRow = snapshot.rows().get(1);
        check(
                energyRow.detail().contains("1,050,000") && energyRow.detail().contains("ячеек: 1"),
                "Monitor TOTAL_ENERGY combines controller (50k) + EnergyCell (1M)");

        MonitorSnapshot.Row xpRow = snapshot.rows().get(2);
        check(
                xpRow.value().startsWith("30 ур.") && xpRow.detail().contains("1,395"),
                "Monitor EXPERIENCE displays level 30 and exact 1,395 XP");

        MonitorSnapshot.Row sourceRow = snapshot.rows().get(3);
        check(
                sourceRow.value().contains("25.0k") && sourceRow.detail().contains("2.5 кувш."),
                "Monitor SOURCE displays 25k Source and 2.5 jar equivalent");

        MonitorSnapshot.Row soulRow = snapshot.rows().get(4);
        check(
                soulRow.value().startsWith("420") && soulRow.detail().contains("420 / 1,000"),
                "Monitor SOULS displays 420 / 1,000 souls");

        // --- Terminal pools, fluids, payload codecs & real bucket click ---
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "TerminalResourceTester"));
        player.setPos(gridPos.getX() + 0.5, gridPos.getY(), gridPos.getZ() + 1.5);
        GridMenu menu = new GridMenu(95, player.getInventory(), grid);
        player.containerMenu = menu;

        List<ResourceNetwork.FluidEntry> fluids = menu.getStoredFluids();
        List<ResourceNetwork.PoolSummary> pools = menu.getNetworkPools();
        check(
                fluids.size() == 2 && fluids.get(0).amount() == 48_000L && fluids.get(1).amount() == 8_000L,
                "GridMenu exposes aggregated network fluids sorted by volume");
        check(pools.size() == 4, "GridMenu exposes all 4 network pool summaries");
        check(
                pools.get(0).type() == NetworkPoolType.ENERGY && pools.get(0).stored() == 1_050_000L,
                "GridMenu ENERGY pool combines controller and energy cells");
        check(
                pools.get(1).type() == NetworkPoolType.EXPERIENCE && pools.get(1).stored() == 1_395L,
                "GridMenu EXPERIENCE pool matches XpObelisk");
        check(
                pools.get(2).type() == NetworkPoolType.SOURCE && pools.get(2).stored() == 25_000L,
                "GridMenu SOURCE pool matches SourceVessel");
        check(
                pools.get(3).type() == NetworkPoolType.SOULS && pools.get(3).stored() == 420L,
                "GridMenu SOULS pool matches SoulPhylactery");

        // Wire round-trips for both new payloads.
        SyncNetworkResourcesPayload syncPayload = new SyncNetworkResourcesPayload(95, fluids, pools);
        RegistryFriendlyByteBuf syncBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            SyncNetworkResourcesPayload.STREAM_CODEC.encode(syncBuf, syncPayload);
            SyncNetworkResourcesPayload decoded = SyncNetworkResourcesPayload.STREAM_CODEC.decode(syncBuf);
            check(
                    decoded.equals(syncPayload) && syncBuf.readableBytes() == 0,
                    "SyncNetworkResourcesPayload round-trips");
        } finally {
            syncBuf.release();
        }

        for (FluidResource target : List.of(water, FluidResource.EMPTY)) {
            TerminalFluidClickPayload clickPayload = new TerminalFluidClickPayload(95, target, 1);
            RegistryFriendlyByteBuf clickBuf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                TerminalFluidClickPayload.STREAM_CODEC.encode(clickBuf, clickPayload);
                TerminalFluidClickPayload decoded = TerminalFluidClickPayload.STREAM_CODEC.decode(clickBuf);
                check(
                        decoded.equals(clickPayload) && clickBuf.readableBytes() == 0,
                        "TerminalFluidClickPayload round-trips for " + (target.isEmpty() ? "empty" : "water"));
            } finally {
                clickBuf.release();
            }
        }

        // Fill empty bucket from network Lava via RMB click.
        menu.setCarried(new ItemStack(Items.BUCKET));
        check(menu.handleFluidClick(player, lava, 1), "RMB on lava fills carried empty bucket");
        check(
                menu.getCarried().is(Items.LAVA_BUCKET)
                        && network.getMonitorFluidAmount(Identifier.withDefaultNamespace("lava")) == 7_000L,
                "bucket refill consumes exactly 1,000 mB lava from network");

        // Deposit lava bucket back into network by clicking empty fluid grid area.
        check(menu.handleFluidClick(player, FluidResource.EMPTY, 0), "LMB on empty fluid area deposits lava bucket");
        check(
                menu.getCarried().is(Items.BUCKET)
                        && network.getMonitorFluidAmount(Identifier.withDefaultNamespace("lava")) == 8_000L,
                "bucket deposit returns exact 1,000 mB lava to network");

        // Refusing refill when fluid isn't available leaves cursor untouched.
        check(!menu.handleFluidClick(player, FluidResource.EMPTY, 1), "empty target with empty bucket safely no-ops");
        check(menu.getCarried().is(Items.BUCKET), "no-op preserves carried empty bucket");

        player.containerMenu = player.inventoryMenu;
    }
}
