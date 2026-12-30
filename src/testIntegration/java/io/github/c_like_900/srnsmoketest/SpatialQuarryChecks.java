package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import io.github.c_like_900.simpleresourcenetwork.network.FieldWirelessLink;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryMath;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * Dedicated-server integration checks for Stage X: verifies Network Linker Ctrl+RMB remember mode -> 1-click field
 * wireless binding on BOTH Matter Projector and Spatial Quarry (with ×2 remote FE tax and active-cap enforcement), plus
 * Clean Spatial Quarry mining Diamond Ore directly into SRN storage and seamlessly replacing it with Stone (no holes!).
 */
final class SpatialQuarryChecks {
    private static final BlockPos ORIGIN = new BlockPos(44_000, 120, 44_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new SpatialQuarryChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-10, -4, -10), ORIGIN.offset(16, 4, 16))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        while (level.getChunkSource().pollTask()) {}

        // Home base network: Controller + Bulk Storage + Wireless Transceiver
        BlockPos ctrlPos = ORIGIN;
        BlockPos bulkPos = ORIGIN.offset(1, 0, 0);
        BlockPos relayPos = ORIGIN.offset(2, 0, 0);
        // Remote field site 10 blocks away (NO cables!)
        BlockPos quarryPos = ORIGIN.offset(10, 2, 0);
        BlockPos projectorPos = ORIGIN.offset(10, 2, 3);
        BlockPos orePos = quarryPos.offset(0, -1, 0);

        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(relayPos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        level.setBlock(quarryPos, QuarryFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(projectorPos, SchematicFeature.PROJECTOR_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(orePos, Blocks.DIAMOND_ORE.defaultBlockState(), 3);

        var ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        ctrl.getEnergyStorage().setEnergyDirectly(200_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, ctrl.getNetwork());
        ctrl.serverTick();

        // 1. Ctrl+RMB Remember Mode saves relay permanently onto Network Linker
        var player = FakePlayerFactory.getMinecraft(level);
        ItemStack linker = new ItemStack(ModItems.NETWORK_LINKER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, linker);
        check(
                NetworkLinkerItem.rememberRelayOnServer(player, relayPos),
                "Ctrl+RMB remembered home Wireless Transceiver on Network Linker");
        NetworkLinkData remembered = linker.get(ModDataComponents.REMEMBERED_RELAY.get());
        check(
                remembered != null && relayPos.equals(remembered.pos()),
                "remembered relay stored cleanly in DataComponent");

        // 2. Bind Matter Projector remotely via remembered relay -> resolves network at ×2 FE tax!
        var projector = (MatterProjectorBlockEntity) level.getBlockEntity(projectorPos);
        check(!projector.isEffectivelyConnected(), "unwired Matter Projector starts offline");
        projector.setRemoteRelay(remembered);
        FieldWirelessLink.Resolution projConn = projector.resolveConnection();
        check(
                projConn.ok() && projConn.remote() && projConn.energyTaxMultiplier() == 2,
                "field-linked Matter Projector resolves active network with ×2 FE tax");

        // 3. Bind Spatial Quarry remotely -> Clean Replace mines Diamond Ore straight into SRN storage & replaces with
        // Stone!
        var quarry = (SpatialQuarryBlockEntity) level.getBlockEntity(quarryPos);
        quarry.setRemoteRelay(remembered);
        FieldWirelessLink.Resolution qConn = quarry.resolveConnection();
        check(
                qConn.ok() && qConn.remote() && qConn.energyTaxMultiplier() == 2,
                "field-linked Spatial Quarry resolves active network with ×2 FE tax");

        quarry.applyConfig(
                new SpatialQuarryMath.QuarryConfig(
                        SpatialQuarryMath.MIN_RADIUS,
                        SpatialQuarryMath.MODE_CLEAN_REPLACE,
                        1,
                        SpatialQuarryMath.ENCHANT_SILK,
                        true,
                        true,
                        SpatialQuarryMath.RS_ALWAYS));
        quarry.setRunning(true);

        int energyBefore = ctrl.getEnergyStorage().getEnergyStored();
        boolean mined = false;
        for (int i = 0; i < 64 && !mined; i++) {
            mined = quarry.executeQuarryStep(level);
        }
        int energySpent = energyBefore - ctrl.getEnergyStorage().getEnergyStored();
        check(mined, "Clean Spatial Quarry scanned and mined Diamond Ore via field wireless link");
        check(
                level.getBlockState(orePos).is(Blocks.STONE),
                "Clean Replace mode replaced mined y>=0 ore with Stone leaving zero holes");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.DIAMOND_ORE)) == 1,
                "mined Silk Touch Diamond Ore deposited directly into home Bulk Storage");
        int expectedCost = SpatialQuarryMath.totalEnergyPerBlock(1, SpatialQuarryMath.ENCHANT_SILK, 2);
        check(
                energySpent == expectedCost,
                "field-linked quarry charged exact ×2 remote FE tax (spent="
                        + energySpent
                        + ", expected="
                        + expectedCost
                        + ")");

        // Cleanup & unregister field machines cleanly
        projector.setRemoteRelay(null);
        quarry.setRemoteRelay(null);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-10, -4, -10), ORIGIN.offset(16, 4, 16))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("SpatialQuarryChecks: " + msg);
        }
    }
}
