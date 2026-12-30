package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.capsule.CapsuleFeature;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleData;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleItem;
import io.github.c_like_900.simpleresourcenetwork.capsule.QuantumCapsuleSerializer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Dedicated-server integration checks for Stage V (Quantum Capsule): captures a live 5×3×5 vault containing a Chest
 * with 12 Diamonds, a Creeper Mob Spawner, End Portal Frames with Eyes, and an adjacent Bedrock block; verifies Bedrock
 * stays untouched, zero duplicate item drops occur, rotated 90° deployment restores every block &amp; BlockEntity
 * faithfully, collision checks block overwriting solid terrain, and nested-capsule protection rejects packing a filled
 * capsule inside a chest.
 */
final class QuantumCapsuleChecks {
    private static final BlockPos SRC_ORIGIN = new BlockPos(36_000, 120, 36_000);
    private static final BlockPos DST_ORIGIN = new BlockPos(36_020, 120, 36_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new QuantumCapsuleChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        clearArea(level, SRC_ORIGIN, 8);
        clearArea(level, DST_ORIGIN, 8);

        // Build a 5x2x5 test structure at SRC_ORIGIN:
        // - End Portal Frames with EYE=true along the North rim (facing SOUTH)
        // - Chest with 12 Diamonds at (1, 0, 1)
        // - Creeper Spawner at (2, 0, 2)
        // - Bedrock at (4, 0, 4) -> MUST NOT be captured!
        BlockPos framePos = SRC_ORIGIN.offset(1, 0, 0);
        BlockPos chestPos = SRC_ORIGIN.offset(1, 0, 1);
        BlockPos spawnerPos = SRC_ORIGIN.offset(2, 0, 2);
        BlockPos bedrockPos = SRC_ORIGIN.offset(4, 0, 4);

        level.setBlock(
                framePos,
                Blocks.END_PORTAL_FRAME
                        .defaultBlockState()
                        .setValue(EndPortalFrameBlock.FACING, Direction.SOUTH)
                        .setValue(EndPortalFrameBlock.HAS_EYE, true),
                3);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 12));
        chest.setChanged();

        level.setBlock(spawnerPos, Blocks.SPAWNER.defaultBlockState(), 3);
        var spawner = (SpawnerBlockEntity) level.getBlockEntity(spawnerPos);
        EntityType<?> creeperType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("creeper"));
        spawner.setEntityId(creeperType, level.getRandom());
        spawner.setChanged();

        level.setBlock(bedrockPos, Blocks.BEDROCK.defaultBlockState(), 3);

        // 0. Verify 3 distinct capsule tiers (3x3, 9x9, 15x15) & strict tier-size enforcement
        check(CapsuleFeature.CAPSULE_SMALL.get().getMaxSide() == 3, "Small Quantum Capsule maxSide = 3");
        check(CapsuleFeature.CAPSULE_ITEM.get().getMaxSide() == 9, "Medium Quantum Capsule maxSide = 9");
        check(CapsuleFeature.CAPSULE_LARGE.get().getMaxSide() == 15, "Large Quantum Capsule maxSide = 15");
        QuantumCapsuleSerializer.CaptureResult oversizeSmall =
                QuantumCapsuleSerializer.captureBounds(
                        level,
                        SRC_ORIGIN,
                        SRC_ORIGIN.offset(4, 0, 4),
                        CapsuleFeature.CAPSULE_SMALL.get().getMaxSide(),
                        CapsuleFeature.CAPSULE_SMALL.get().getMaxEnergy(),
                        QuantumCapsuleData.fresh(25_000),
                        true,
                        0,
                        null);
        check(!oversizeSmall.success(), "Small 3x3 capsule strictly rejects capturing a 5x1x5 selection");

        // 1. Capture the drag-selected 5x5x5 cube using the Medium (9x9) capsule
        QuantumCapsuleData initial = QuantumCapsuleData.FRESH;
        QuantumCapsuleSerializer.CaptureResult capRes =
                QuantumCapsuleSerializer.captureBounds(
                        level,
                        SRC_ORIGIN,
                        SRC_ORIGIN.offset(4, 4, 4),
                        CapsuleFeature.CAPSULE_ITEM.get().getMaxSide(),
                        CapsuleFeature.CAPSULE_ITEM.get().getMaxEnergy(),
                        initial,
                        false,
                        0,
                        null);
        check(capRes.success() && capRes.data() != null, "capture succeeded cleanly: " + capRes.message());
        check(capRes.capturedCount() == 3, "captured exactly 3 allowed blocks (excluding Bedrock)");
        check(capRes.data().blockEntityCount() == 2, "recorded 2 BlockEntities (Chest + Spawner)");
        check(capRes.energyUsed() == 750, "charged 3 * 250 = 750 FE from capsule buffer");
        check(capRes.data().storedEnergy() == initial.storedEnergy() - 750, "internal energy deducted accurately");

        // Verify source world state: captured blocks are AIR, Bedrock remained untouched, ZERO dropped diamonds!
        check(level.getBlockState(framePos).isAir(), "source End Portal Frame removed");
        check(level.getBlockState(chestPos).isAir(), "source Chest removed");
        check(level.getBlockState(spawnerPos).isAir(), "source Spawner removed");
        check(level.getBlockState(bedrockPos).is(Blocks.BEDROCK), "Bedrock remained strictly untouched in world");
        List<ItemEntity> drops =
                level.getEntitiesOfClass(ItemEntity.class, new AABB(SRC_ORIGIN).inflate(8.0), ItemEntity::isAlive);
        check(drops.isEmpty(), "ZERO duplicate item drops left on floor when cutting Chest");

        // 2. Verify collision safety: placing an obstacle stone refuses deployment cleanly
        QuantumCapsuleData rotatedData = capRes.data().withRotationSteps(1); // CLOCKWISE_90
        // Original tight bbox: x=[1..2] -> sizeX=2, y=[0..0] -> sizeY=1, z=[0..2] -> sizeZ=3.
        // Local coords before rotation: frame=(0,0,0), chest=(0,0,1), spawner=(1,0,2).
        // Under CLOCKWISE_90 (nx = sizeZ-1-z, nz = x):
        // frame -> (2,0,0), chest -> (1,0,0), spawner -> (0,0,1)!
        BlockPos expectedFramePos = DST_ORIGIN.offset(2, 0, 0);
        BlockPos expectedChestPos = DST_ORIGIN.offset(1, 0, 0);
        BlockPos expectedSpawnerPos = DST_ORIGIN.offset(0, 0, 1);

        level.setBlock(expectedChestPos, Blocks.STONE.defaultBlockState(), 3);
        QuantumCapsuleSerializer.DeployResult blockedDeploy =
                QuantumCapsuleSerializer.deployRegion(level, DST_ORIGIN, rotatedData);
        check(!blockedDeploy.success() && blockedDeploy.obstructedCount() == 1, "obstructed deploy rejected cleanly");
        check(level.getBlockState(expectedChestPos).is(Blocks.STONE), "existing Stone block not overwritten");
        level.setBlock(expectedChestPos, Blocks.AIR.defaultBlockState(), 3);

        // 3. Deploy rotated 90° to DST_ORIGIN and verify every block + BlockEntity!
        QuantumCapsuleSerializer.DeployResult deployRes =
                QuantumCapsuleSerializer.deployRegion(level, DST_ORIGIN, rotatedData);
        check(deployRes.success() && deployRes.deployedCount() == 3, "rotated 90° deploy succeeded");

        BlockState deployedFrame = level.getBlockState(expectedFramePos);
        check(deployedFrame.is(Blocks.END_PORTAL_FRAME), "End Portal Frame deployed at exact rotated coordinates");
        check(deployedFrame.getValue(EndPortalFrameBlock.HAS_EYE), "End Portal Frame preserved HAS_EYE=true");
        check(
                deployedFrame.getValue(EndPortalFrameBlock.FACING) == Direction.WEST,
                "End Portal Frame rotated cleanly from SOUTH -> WEST under CLOCKWISE_90");

        check(level.getBlockState(expectedChestPos).is(Blocks.CHEST), "Chest deployed at exact rotated coordinates");
        var deployedChest = (ChestBlockEntity) level.getBlockEntity(expectedChestPos);
        check(deployedChest != null, "deployed Chest has BlockEntity");
        ItemStack diamonds = deployedChest.getItem(0);
        check(
                diamonds.is(Items.DIAMOND) && diamonds.getCount() == 12,
                "deployed Chest retained exact 12 Diamonds (got " + diamonds + ")");

        check(
                level.getBlockState(expectedSpawnerPos).is(Blocks.SPAWNER),
                "Spawner deployed at exact rotated coordinates");
        var deployedSpawner = (SpawnerBlockEntity) level.getBlockEntity(expectedSpawnerPos);
        check(deployedSpawner != null, "deployed Spawner has BlockEntity");
        var displayEnt = deployedSpawner.getSpawner().getOrCreateDisplayEntity(level, expectedSpawnerPos);
        check(
                displayEnt != null && displayEnt.getType() == creeperType,
                "deployed Spawner preserved exact Creeper mob type");

        // 4. Nested-capsule protection: put a filled Quantum Capsule inside the deployed chest and try to capture it!
        ItemStack filledStack = new ItemStack(CapsuleFeature.CAPSULE_ITEM.get());
        QuantumCapsuleItem.setData(filledStack, capRes.data());
        deployedChest.setItem(1, filledStack);
        deployedChest.setChanged();

        QuantumCapsuleSerializer.CaptureResult nestedRes =
                QuantumCapsuleSerializer.captureRegion(level, DST_ORIGIN, 3, QuantumCapsuleData.FRESH, true, 0, null);
        check(!nestedRes.success(), "nested filled Quantum Capsule inside Chest is strictly rejected");
        check(level.getBlockState(expectedChestPos).is(Blocks.CHEST), "chest left untouched after nested rejection");

        // Cleanup
        clearArea(level, SRC_ORIGIN, 8);
        clearArea(level, DST_ORIGIN, 8);
    }

    private static void clearArea(ServerLevel level, BlockPos origin, int radius) {
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(radius, 5, radius))) {
            level.getChunkAt(p);
            if (level.getBlockEntity(p) != null) {
                level.removeBlockEntity(p);
            }
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("QuantumCapsuleChecks: " + msg);
        }
    }
}
