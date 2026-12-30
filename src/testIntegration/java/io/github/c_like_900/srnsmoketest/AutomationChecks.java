package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockPlacerBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockPlacerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Dedicated-server integration checks for Stage IX (Automation Trio): verifies full farm automation loop — Tick
 * Accelerator grows wheat &amp; rejects self-acceleration, Block Breaker refuses immature wheat and harvests mature
 * wheat directly into SRN storage, and Block Placer replants wheat seeds straight from SRN storage onto farmland.
 */
final class AutomationChecks {
    private static final BlockPos ORIGIN = new BlockPos(42_000, 120, 42_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new AutomationChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -2, -2), ORIGIN.offset(8, 5, 6))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        while (level.getChunkSource().pollTask()) {}

        // Build full network ring around a single crop cell at cropPos = ORIGIN.offset(2, 1, 2)
        BlockPos ctrlPos = ORIGIN;
        BlockPos bulkPos = ORIGIN.offset(1, 0, 0);
        BlockPos farmPos = ORIGIN.offset(2, 0, 2);
        BlockPos cropPos = ORIGIN.offset(2, 1, 2);
        BlockPos accelPos = ORIGIN.offset(2, 1, 1); // facing SOUTH -> cropPos
        BlockPos breakerPos = ORIGIN.offset(3, 1, 2); // facing WEST -> cropPos
        BlockPos placerPos = ORIGIN.offset(1, 1, 2); // facing EAST -> cropPos
        BlockPos selfAccelPos = ORIGIN.offset(2, 1, 0); // facing SOUTH -> accelPos (must be rejected!)

        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        // Cables linking everything cleanly
        for (BlockPos cable :
                new BlockPos[] {
                    ORIGIN.offset(2, 0, 0),
                    ORIGIN.offset(2, 0, 1),
                    ORIGIN.offset(1, 0, 1),
                    ORIGIN.offset(1, 0, 2),
                    ORIGIN.offset(3, 0, 1),
                    ORIGIN.offset(3, 0, 2)
                }) {
            level.setBlock(cable, ModBlocks.CABLE.get().defaultBlockState(), 3);
        }
        // Hydrated farmland + light above so wheat grows reliably via randomTick
        level.setBlock(farmPos, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7), 3);
        level.setBlock(cropPos.above(2), Blocks.GLOWSTONE.defaultBlockState(), 3);
        level.setBlock(
                accelPos,
                AutomationFeature.TICK_ACCELERATOR_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(TickAcceleratorBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(
                selfAccelPos,
                AutomationFeature.TICK_ACCELERATOR_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(TickAcceleratorBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(
                breakerPos,
                AutomationFeature.BLOCK_BREAKER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(BlockBreakerBlock.FACING, Direction.WEST),
                3);
        level.setBlock(
                placerPos,
                AutomationFeature.BLOCK_PLACER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(BlockPlacerBlock.FACING, Direction.EAST),
                3);

        var bulk = (BulkStorageBlockEntity) level.getBlockEntity(bulkPos);
        try (Transaction tx = Transaction.openRoot()) {
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.WHEAT_SEEDS)), 8, tx);
            tx.commit();
        }

        var ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        ctrl.getEnergyStorage().setEnergyDirectly(200_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, ctrl.getNetwork());
        ctrl.serverTick();

        var accel = (TickAcceleratorBlockEntity) level.getBlockEntity(accelPos);
        var selfAccel = (TickAcceleratorBlockEntity) level.getBlockEntity(selfAccelPos);
        var breaker = (BlockBreakerBlockEntity) level.getBlockEntity(breakerPos);
        var placer = (BlockPlacerBlockEntity) level.getBlockEntity(placerPos);

        // 1. Block Placer plants Wheat Seeds from SRN storage onto farmland
        check(placer.setFilterTemplate(new ItemStack(Items.WHEAT_SEEDS)), "placer accepts wheat seeds filter");
        check(placer.executePlacementCycle(level), "placer planted wheat onto hydrated farmland");
        check(level.getBlockState(cropPos).is(Blocks.WHEAT), "wheat block exists at cropPos");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.WHEAT_SEEDS)) == 7,
                "placer consumed exactly 1 seed from SRN storage");

        // 2. Block Breaker in Mature-Crops-Only mode MUST refuse breaking immature wheat (age 0)
        breaker.applyConfig(
                new AutomationMath.BreakerConfig(
                        20, true, AutomationMath.ENCHANT_NORMAL, true, AutomationMath.RS_ALWAYS));
        check(!breaker.executeBreakCycle(level), "breaker refused breaking immature wheat");
        check(level.getBlockState(cropPos).is(Blocks.WHEAT), "immature wheat preserved untouched");

        // 3. Tick Accelerator MUST refuse accelerating another Tick Accelerator (anti-exploit!)
        check(
                selfAccel.executeAccelerationTick(level) == 0,
                "tick accelerator rejected accelerating another accelerator");

        // 4. Tick Accelerator grows wheat to full maturity via real randomTick bursts
        accel.applyConfig(new AutomationMath.TickAcceleratorConfig(3, AutomationMath.RS_ALWAYS));
        CropBlock wheatBlock = (CropBlock) Blocks.WHEAT;
        for (int i = 0; i < 400 && !wheatBlock.isMaxAge(level.getBlockState(cropPos)); i++) {
            accel.executeAccelerationTick(level);
        }
        check(wheatBlock.isMaxAge(level.getBlockState(cropPos)), "tick accelerator grew wheat to max maturity");

        // 5. Block Breaker now harvests mature wheat directly into SRN storage!
        check(breaker.executeBreakCycle(level), "breaker harvested mature wheat cleanly");
        check(level.getBlockState(cropPos).isAir(), "crop cell cleared after harvest");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.WHEAT)) >= 1,
                "harvested wheat landed directly inside SRN network storage");

        // 6. Block Breaker with Silk Touch extracts Diamond Ore block intact into network
        level.setBlock(cropPos, Blocks.DIAMOND_ORE.defaultBlockState(), 3);
        breaker.applyConfig(
                new AutomationMath.BreakerConfig(
                        20, false, AutomationMath.ENCHANT_SILK, true, AutomationMath.RS_ALWAYS));
        check(breaker.executeBreakCycle(level), "silk touch breaker mined diamond ore");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.DIAMOND_ORE)) == 1,
                "silk touch dropped intact Diamond Ore directly into SRN storage");

        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -2, -2), ORIGIN.offset(8, 5, 6))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("AutomationChecks: " + msg);
        }
    }
}
