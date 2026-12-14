package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlock;
import io.github.c_like_900.simpleresourcenetwork.pipe.LogisticPipeBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannel;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeChannelConfig;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEndpointMenu;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeEndpointUpdatePayload;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFaceMode;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeFeature;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeRoutingMode;
import io.github.c_like_900.simpleresourcenetwork.pipe.PipeType;
import io.github.c_like_900.simpleresourcenetwork.pipe.WrenchItem;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dedicated-server integration checks for autonomous logistic pipes, Wrench controls, Universal Pipe physical channel
 * branching across all 7 resource types, network-cable progression sync, progression locks, scaled FE drain, and
 * unpowered autonomous fallback.
 */
final class LogisticPipeChecks {
    private static final int BASE_X = 340;
    private static final int BASE_Y = 120;
    private static final int BASE_Z = 340;

    private final ServerLevel level;
    private final FakePlayer player;
    private int checks;

    private LogisticPipeChecks(ServerLevel level) {
        this.level = level;
        this.player =
                new FakePlayer(
                        level, new GameProfile(UUID.fromString("92f1e3b4-7824-4a91-b8df-4091846b9a12"), "PipeChecks"));
    }

    static int run(ServerLevel level) {
        LogisticPipeChecks suite = new LogisticPipeChecks(level);
        suite.autonomousRoutingAndFilters();
        suite.universalPipeChannelBranching();
        suite.networkCableSyncProgressionAndDrain();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("LogisticPipeChecks: " + message);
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

    private void tickPipe(LogisticPipeBlockEntity pipe, int ticks) {
        for (int i = 0; i < ticks; i++) {
            pipe.serverTick();
        }
    }

    private void autonomousRoutingAndFilters() {
        clearBox(BASE_X, BASE_Y, BASE_Z, BASE_X + 10, BASE_Y + 4, BASE_Z + 6);

        // Source barrel at (0), item pipes at (1, 2, 3), near target barrel at (1, +1z), far target barrel at (3, +1z)
        Container src = (Container) place(BASE_X, BASE_Y, BASE_Z, Blocks.BARREL.defaultBlockState());
        var p1 =
                (LogisticPipeBlockEntity)
                        place(BASE_X + 1, BASE_Y, BASE_Z, PipeFeature.ITEM_PIPE.get().defaultBlockState());
        place(BASE_X + 2, BASE_Y, BASE_Z, PipeFeature.ITEM_PIPE.get().defaultBlockState());
        place(BASE_X + 3, BASE_Y, BASE_Z, PipeFeature.ITEM_PIPE.get().defaultBlockState());
        Container nearDst = (Container) place(BASE_X + 1, BASE_Y, BASE_Z + 1, Blocks.BARREL.defaultBlockState());
        Container farDst = (Container) place(BASE_X + 3, BASE_Y, BASE_Z + 1, Blocks.BARREL.defaultBlockState());

        src.setItem(0, new ItemStack(Items.IRON_INGOT, 16));
        src.setItem(1, new ItemStack(Items.COBBLESTONE, 16));

        // Autonomous NEAREST + whitelist (only iron ingots) with 0 network / 0 FE
        PipeChannelConfig extractIron =
                PipeChannelConfig.DEFAULT
                        .withMode(PipeFaceMode.EXTRACT)
                        .withRouting(PipeRoutingMode.NEAREST)
                        .withItemFilterSlot(0, new ItemStack(Items.IRON_INGOT));
        p1.setChannelConfig(Direction.WEST, PipeChannel.ITEM, extractIron);
        check(!p1.hasActiveNetworkSync(), "autonomous pipe runs without any controller or network");

        tickPipe(p1, 20);
        check(
                nearDst.getItem(0).is(Items.IRON_INGOT) && nearDst.getItem(0).getCount() == 4 && farDst.isEmpty(),
                "autonomous base pipe transfers 4 whitelisted items every 20 ticks to NEAREST target");
        check(src.getItem(1).getCount() == 16, "whitelist filter blocks non-matching cobblestone");

        // FURTHEST routing sends to farDst
        p1.setChannelConfig(Direction.WEST, PipeChannel.ITEM, extractIron.withRouting(PipeRoutingMode.FURTHEST));
        tickPipe(p1, 20);
        check(
                farDst.getItem(0).is(Items.IRON_INGOT) && farDst.getItem(0).getCount() == 4,
                "FURTHEST routing delivers to distant container");

        // ROUND_ROBIN alternates between nearDst and farDst
        nearDst.clearContent();
        farDst.clearContent();
        p1.setChannelConfig(Direction.WEST, PipeChannel.ITEM, extractIron.withRouting(PipeRoutingMode.ROUND_ROBIN));
        tickPipe(p1, 20);
        tickPipe(p1, 20);
        check(
                nearDst.getItem(0).getCount() == 4 && farDst.getItem(0).getCount() == 4,
                "ROUND_ROBIN distributes evenly across targets");

        // Manual Wrench disconnect severs the path to farDst
        nearDst.clearContent();
        farDst.clearContent();
        src.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        var midPipe = (LogisticPipeBlockEntity) level.getBlockEntity(new BlockPos(BASE_X + 2, BASE_Y, BASE_Z));
        midPipe.setSideDisconnected(Direction.EAST, true);
        p1.setChannelConfig(Direction.WEST, PipeChannel.ITEM, extractIron.withRouting(PipeRoutingMode.FURTHEST));
        tickPipe(p1, 20);
        check(
                nearDst.getItem(0).getCount() == 4 && farDst.isEmpty(),
                "disconnecting a pipe seam blocks traversal to severed branch");

        // Verify full NBT save & reload preserves sparse 9-slot ghost filters and disconnected faces cleanly
        var savedTag = p1.saveCustomOnly(level.registryAccess());
        var reloaded = new LogisticPipeBlockEntity(p1.getBlockPos(), p1.getBlockState());
        reloaded.setLevel(level);
        reloaded.loadWithComponents(
                net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
        PipeChannelConfig restoredCfg = reloaded.getChannelConfig(Direction.WEST, PipeChannel.ITEM);
        check(
                restoredCfg.mode() == PipeFaceMode.EXTRACT
                        && restoredCfg.routing() == PipeRoutingMode.FURTHEST
                        && restoredCfg.itemFilterSlot(0).is(Items.IRON_INGOT)
                        && restoredCfg.itemFilterSlot(1).isEmpty(),
                "sparse item filter and endpoint settings persist cleanly across NBT save/reload");
    }

    private void universalPipeChannelBranching() {
        int ox = BASE_X;
        int oy = BASE_Y;
        int oz = BASE_Z + 12;
        clearBox(ox, oy, oz - 2, ox + 10, oy + 4, oz + 4);

        // Universal pipe spine (ox+2, oy, oz) and (ox+3, oy, oz) splits into 3 specialized pipes:
        // North (oz-1): Item Pipe -> Barrel
        // South (oz+1): Fluid Pipe -> FluidDrawer
        // East (ox+4): Energy Pipe -> EnergyCell
        var u1 = (LogisticPipeBlockEntity) place(ox + 2, oy, oz, PipeFeature.UNIVERSAL_PIPE.get().defaultBlockState());
        var u2 = (LogisticPipeBlockEntity) place(ox + 3, oy, oz, PipeFeature.UNIVERSAL_PIPE.get().defaultBlockState());

        // Specialized branches off u2
        var itemBranch =
                (LogisticPipeBlockEntity) place(ox + 3, oy, oz - 1, PipeFeature.ITEM_PIPE.get().defaultBlockState());
        var fluidBranch =
                (LogisticPipeBlockEntity) place(ox + 3, oy, oz + 1, PipeFeature.FLUID_PIPE.get().defaultBlockState());
        var energyBranch =
                (LogisticPipeBlockEntity) place(ox + 4, oy, oz, PipeFeature.ENERGY_PIPE.get().defaultBlockState());

        // Verify specialized pipes don't connect to each other while Universal connects to all
        check(
                u2.getPipeType().connectsTo(itemBranch.getPipeType())
                        && u2.getPipeType().connectsTo(fluidBranch.getPipeType())
                        && u2.getPipeType().connectsTo(energyBranch.getPipeType())
                        && !itemBranch.getPipeType().connectsTo(fluidBranch.getPipeType()),
                "universal pipe connects to all specialized branches while specialized pipes stay isolated");

        // Sources attached to u1 (West = Barrel, Up = FluidDrawer, Down = CreativeEnergySource)
        Container srcBarrel = (Container) place(ox + 1, oy, oz, Blocks.BARREL.defaultBlockState());
        var srcFluid =
                (FluidDrawerBlockEntity) place(ox + 2, oy + 1, oz, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        place(ox + 2, oy - 1, oz, CreativeEnergyFeature.BLOCK.get().defaultBlockState());

        // Destinations attached to the 3 specialized branches
        Container dstBarrel = (Container) place(ox + 3, oy, oz - 2, Blocks.BARREL.defaultBlockState());
        var dstFluid =
                (FluidDrawerBlockEntity) place(ox + 3, oy, oz + 2, FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var dstEnergy =
                (EnergyCellBlockEntity) place(ox + 5, oy, oz, EnergyCellFeature.BLOCK.get().defaultBlockState());

        srcBarrel.setItem(0, new ItemStack(Items.DIAMOND, 10));
        try (Transaction tx = Transaction.openRoot()) {
            srcFluid.getFluidHandler().insert(0, FluidResource.of(Fluids.WATER), 1_000, tx);
            tx.commit();
        }

        // Configure 3 distinct channels simultaneously on Universal Pipe u1!
        u1.setChannelConfig(Direction.WEST, PipeChannel.ITEM, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        u1.setChannelConfig(Direction.UP, PipeChannel.FLUID, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        u1.setChannelConfig(
                Direction.DOWN, PipeChannel.ENERGY, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));

        tickPipe(u1, 20);
        check(
                dstBarrel.getItem(0).is(Items.DIAMOND) && dstBarrel.getItem(0).getCount() == 4,
                "universal -> item_pipe branch delivers items exclusively");
        check(
                dstFluid.getStoredAmount() == 250L && srcFluid.getStoredAmount() == 750L,
                "universal -> fluid_pipe branch delivers fluids exclusively");
        check(dstEnergy.getStoredEnergy() == 512L, "universal -> energy_pipe branch delivers FE energy exclusively");

        // Also exercise Gas, XP, Source, and Soul dedicated pipes directly!
        clearBox(ox, oy, oz + 6, ox + 10, oy + 2, oz + 12);
        var gSrc = (GasDrawerBlockEntity) place(ox, oy, oz + 6, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        var gPipe = (LogisticPipeBlockEntity) place(ox + 1, oy, oz + 6, PipeFeature.GAS_PIPE.get().defaultBlockState());
        var gDst = (GasDrawerBlockEntity) place(ox + 2, oy, oz + 6, GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        gSrc.getChemicalHandler().insert(0, new ChemicalResource(Identifier.parse("mekanism:oxygen")), 1_000L, false);
        gPipe.setChannelConfig(
                Direction.WEST, PipeChannel.GAS, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        tickPipe(gPipe, 20);
        check(gDst.getStoredAmount() == 250L, "gas pipe transfers chemical millibuckets");

        var xpSrc = (XpObeliskBlockEntity) place(ox, oy, oz + 8, XpObeliskFeature.BLOCK.get().defaultBlockState());
        var xpPipe = (LogisticPipeBlockEntity) place(ox + 1, oy, oz + 8, PipeFeature.XP_PIPE.get().defaultBlockState());
        var xpDst = (XpObeliskBlockEntity) place(ox + 2, oy, oz + 8, XpObeliskFeature.BLOCK.get().defaultBlockState());
        xpSrc.insertXp(200L);
        xpPipe.setChannelConfig(
                Direction.WEST, PipeChannel.EXPERIENCE, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        tickPipe(xpPipe, 20);
        check(xpDst.getStoredXp() == 25L, "xp pipe transfers experience points");

        var sSrc =
                (SourceVesselBlockEntity) place(ox, oy, oz + 10, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
        var sPipe =
                (LogisticPipeBlockEntity) place(ox + 1, oy, oz + 10, PipeFeature.SOURCE_PIPE.get().defaultBlockState());
        var sDst =
                (SourceVesselBlockEntity)
                        place(ox + 2, oy, oz + 10, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState());
        sSrc.insertSource(200L);
        sPipe.setChannelConfig(
                Direction.WEST, PipeChannel.SOURCE, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        tickPipe(sPipe, 20);
        check(sDst.getStoredSource() == 25L, "source pipe transfers Ars Nouveau source");

        var soulSrc =
                (SoulPhylacteryBlockEntity) place(ox, oy, oz + 12, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());
        var soulPipe =
                (LogisticPipeBlockEntity) place(ox + 1, oy, oz + 12, PipeFeature.SOUL_PIPE.get().defaultBlockState());
        var soulDst =
                (SoulPhylacteryBlockEntity)
                        place(ox + 2, oy, oz + 12, EssenceFeature.SOUL_BLOCK.get().defaultBlockState());
        soulSrc.insertSouls(10L);
        soulPipe.setChannelConfig(
                Direction.WEST, PipeChannel.SOUL, PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.EXTRACT));
        tickPipe(soulPipe, 20);
        check(soulDst.getStoredSouls() == 1L, "soul pipe transfers spectral souls");
    }

    private void networkCableSyncProgressionAndDrain() {
        int ox = BASE_X + 20;
        int oy = BASE_Y;
        int oz = BASE_Z;
        clearBox(ox - 1, oy, oz - 2, ox + 10, oy + 3, oz + 4);

        var controller = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        // Pipe branch touches cable at (ox+2, oy, oz) — Universal touching specialized Item Pipe!
        var uPipe =
                (LogisticPipeBlockEntity) place(ox + 2, oy, oz, PipeFeature.UNIVERSAL_PIPE.get().defaultBlockState());
        var iPipe = (LogisticPipeBlockEntity) place(ox + 3, oy, oz, PipeFeature.ITEM_PIPE.get().defaultBlockState());
        Container srcA = (Container) place(ox + 3, oy, oz - 1, Blocks.BARREL.defaultBlockState());
        Container srcB = (Container) place(ox + 3, oy, oz + 1, Blocks.BARREL.defaultBlockState());
        Container pullTarget = (Container) place(ox + 4, oy, oz, Blocks.BARREL.defaultBlockState());

        srcA.setItem(0, new ItemStack(Items.GOLD_INGOT, 32));
        srcB.setItem(0, new ItemStack(Items.EMERALD, 32));

        controller.getEnergyStorage().setEnergyDirectly(20_000);
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);

        // Verify sync propagated through Universal -> Item Pipe, while pipe barrels stay isolated from network storage!
        check(
                uPipe.hasActiveNetworkSync() && iPipe.hasActiveNetworkSync(),
                "touching network cable at one point syncs the entire connected pipe assembly");
        check(
                controller.getNetwork().getAllStoredItems().isEmpty(),
                "containers attached to logistic pipes never leak into network terminal storage");
        check(
                controller.getUpgradeDeviceHubCounts().get(UpgradeDeviceHub.PIPES.ordinal()) == 2,
                "controller hub count reports both synced logistic pipe segments");
        check(controller.getNetwork().getPipeDrain() == 0, "synced pipe branch with 0 pipe upgrades drains 0 FE/t");

        // Verify RMB endpoint config requires Wrench AND a connected functional block, while Ctrl+RMB toggles seams
        // symmetrically between adjacent pipes
        player.setPos(ox + 3.5, oy, oz + 1.5);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(
                !WrenchItem.tryOpenPipeEndpointMenu(player, iPipe.getBlockPos(), Direction.EAST),
                "config rejects opening without SRN Wrench in hand");
        check(
                !WrenchItem.tryTogglePipeSeam(player, uPipe.getBlockPos(), Direction.EAST),
                "Ctrl+RMB seam toggle rejects without SRN Wrench in hand");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(PipeFeature.WRENCH.get()));
        check(
                !LogisticPipeBlock.isConfigurableEndpoint(
                        level, uPipe.getBlockPos(), Direction.WEST, PipeType.UNIVERSAL),
                "pipe face touching network cable is not configurable");
        check(
                !LogisticPipeBlock.isConfigurableEndpoint(level, iPipe.getBlockPos(), Direction.WEST, PipeType.ITEM),
                "pipe face touching another logistic pipe is not configurable");
        check(
                !LogisticPipeBlock.isConfigurableEndpoint(level, iPipe.getBlockPos(), Direction.UP, PipeType.ITEM),
                "pipe face touching air is not configurable");
        check(
                !WrenchItem.tryOpenPipeEndpointMenu(player, iPipe.getBlockPos(), Direction.UP),
                "RMB config refuses face not connected to a functional block");
        check(
                LogisticPipeBlock.isConfigurableEndpoint(level, iPipe.getBlockPos(), Direction.EAST, PipeType.ITEM),
                "pipe face connected to a functional barrel is configurable");
        check(
                WrenchItem.tryTogglePipeSeam(player, uPipe.getBlockPos(), Direction.EAST)
                        && uPipe.isSideDisconnected(Direction.EAST)
                        && iPipe.isSideDisconnected(Direction.WEST),
                "Ctrl+RMB seam toggle symmetrically disconnects two adjacent pipes");
        check(
                WrenchItem.tryTogglePipeSeam(player, uPipe.getBlockPos(), Direction.EAST)
                        && !uPipe.isSideDisconnected(Direction.EAST)
                        && !iPipe.isSideDisconnected(Direction.WEST),
                "Ctrl+RMB seam toggle symmetrically reconnects two adjacent pipes");
        iPipe.setSideDisconnected(Direction.EAST, true);
        check(
                !LogisticPipeBlock.isConfigurableEndpoint(level, iPipe.getBlockPos(), Direction.EAST, PipeType.ITEM),
                "disconnected face is not configurable");
        iPipe.setSideDisconnected(Direction.EAST, false);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // Verify server-side progression locks reject forged Pull / Priority updates before unlocking!
        player.setGameMode(GameType.CREATIVE);
        player.setPos(ox + 3.5, oy, oz + 1.5);
        PipeEndpointMenu menu = new PipeEndpointMenu(77, player.getInventory(), iPipe, Direction.EAST);
        player.containerMenu = menu;
        check(
                !menu.handleUpdate(
                        player,
                        new PipeEndpointUpdatePayload(
                                77,
                                PipeChannel.ITEM.ordinal(),
                                PipeEndpointUpdatePayload.ACTION_DELTA_PRIORITY,
                                1,
                                ItemStack.EMPTY,
                                "")),
                "server rejects priority change before smart logistics upgrade is purchased");

        // Unlock Speed lv5, Throughput lv5, Pull mode, and Smart Logistics on the Controller!
        controller.setTerminalFilters(
                List.of(
                        new TerminalFilter(
                                UUID.randomUUID().toString(),
                                "Золото",
                                "minecraft:gold_ingot",
                                0,
                                List.of(
                                        new TerminalFilter.Rule(
                                                TerminalFilter.RuleType.ITEM, "minecraft:gold_ingot", false)),
                                Optional.empty())));
        String filterId = controller.getTerminalFilters().getFirst().id();

        var ctrlMenu =
                (io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu)
                        controller.createMenu(78, player.getInventory(), player);
        player.setPos(ox + 0.5, oy, oz + 1.5);
        player.containerMenu = ctrlMenu;
        for (int lv = 0; lv < 5; lv++) {
            controller.purchaseDevelopment(DevelopmentAttribute.PIPE_SPEED, lv, player);
            controller.purchaseDevelopment(DevelopmentAttribute.PIPE_THROUGHPUT, lv, player);
        }
        controller.purchaseDevelopment(DevelopmentAttribute.PIPE_PULL_MODE, 0, player);
        controller.purchaseDevelopment(DevelopmentAttribute.PIPE_SMART_LOGISTICS, 0, player);
        player.containerMenu = player.inventoryMenu;

        // Configure PULL mode + Network TerminalFilter ("Золото") on pullTarget face (EAST of iPipe)
        iPipe.setChannelConfig(
                Direction.EAST,
                PipeChannel.ITEM,
                PipeChannelConfig.DEFAULT.withMode(PipeFaceMode.PULL).withNetworkFilterId(filterId));
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());

        int upgradedDrain = controller.getNetwork().getPipeDrain();
        check(upgradedDrain > 0, "upgraded synced pipe branch adds positive scaled FE/t drain: " + upgradedDrain);

        // At speed lv5 (1 tick) and throughput lv5 (64 items), a single tick pulls ALL 32 gold ingots (and 0 emeralds!)
        tickPipe(iPipe, 1);
        check(
                pullTarget.getItem(0).is(Items.GOLD_INGOT)
                        && pullTarget.getItem(0).getCount() == 32
                        && srcA.isEmpty()
                        && srcB.getItem(0).getCount() == 32,
                "upgraded PULL mode + network TerminalFilter sucks matching gold ingots in 1 tick while leaving"
                        + " emeralds");

        // When Controller loses power, pipe gracefully drops back to autonomous mode (PULL pauses!)
        srcA.setItem(0, new ItemStack(Items.GOLD_INGOT, 8));
        controller.getNetwork().setActive(false);
        check(!iPipe.isPullModeUnlocked(), "unpowered network disables controller-gated Pull mode");
        tickPipe(iPipe, 25);
        check(
                srcA.getItem(0).getCount() == 8,
                "unpowered network cleanly pauses Pull mode without crashing or losing items");
    }
}
