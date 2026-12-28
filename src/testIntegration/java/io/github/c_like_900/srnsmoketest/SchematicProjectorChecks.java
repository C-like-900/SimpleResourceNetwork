package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintTransform;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicContent;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicNbtCodec;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.UUID;

/**
 * Dedicated-server integration checks for the Holographic Blueprint &amp; Matter Projector system:
 *
 * <ul>
 *   <li>Real world region capture + `.nbt` StructureTemplate round-trip + strict Survival BE NBT sanitization (strips
 *       chest inventories, preserves sign text).
 *   <li>Single 1×1×1 build from Resource Network storage with exact item &amp; FE consumption, double-slab 2× cost,
 *       2-pass placement order (support blocks before torches/doors).
 *   <li>3D Pattern Tiling gating: strictly locked at lv 0, unlocked via {@code PROJECTOR_TILING} lv 1..3 bounded by
 *       total schematic size &amp; volume, negative-gap ({@code gap = -1}) shared corner pillar overlap deduplication!
 *   <li>{@code PROJECTOR_SMART_BUILD}: {@code DISMANTLE} replace mode returns removed blocks straight into network
 *       storage without ever breaking unbreakable Bedrock, and 1-click missing-material autocraft ordering works.
 *   <li>NBT persistence of MatterProjectorBlockEntity across save/reload.
 * </ul>
 */
final class SchematicProjectorChecks {
    private static final BlockPos ORIGIN = new BlockPos(26_000, 120, 26_000);

    private final ServerLevel level;
    private int checks;

    private SchematicProjectorChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new SchematicProjectorChecks(level);
        try {
            suite.runAll();
        } catch (Exception e) {
            throw new RuntimeException("SchematicProjectorChecks failed", e);
        }
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("SchematicProjectorChecks: " + message);
        }
    }

    private void runAll() throws Exception {
        // Clear clean arena
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-4, -1, -4), ORIGIN.offset(40, 12, 24))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        // 1. Build a realistic 3x3x3 test module to scan (stone bricks corner pillars, oak stairs, double slab, torch,
        //    oak door, chest with diamonds to verify inventory stripping, and oak sign with custom text).
        BlockPos scanMin = ORIGIN.offset(0, 0, 0);
        BlockPos scanMax = ORIGIN.offset(2, 2, 2);
        level.setBlock(scanMin.offset(0, 0, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(scanMin.offset(2, 0, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(scanMin.offset(0, 1, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(scanMin.offset(2, 1, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        level.setBlock(
                scanMin.offset(1, 0, 0),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH),
                3);
        level.setBlock(
                scanMin.offset(0, 0, 1),
                Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE),
                3);
        level.setBlock(scanMin.offset(0, 2, 0), Blocks.TORCH.defaultBlockState(), 3);
        // Chest filled with diamonds (must NEVER dupe via schematic BE NBT!)
        BlockPos chestPos = scanMin.offset(1, 0, 1);
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND_BLOCK, 64));
        }
        // Sign with cosmetic text (preserved!)
        BlockPos signPos = scanMin.offset(2, 0, 1);
        level.setBlock(signPos, Blocks.OAK_SIGN.defaultBlockState(), 3);
        if (level.getBlockEntity(signPos) instanceof SignBlockEntity sign) {
            SignText text = sign.getFrontText().setMessage(0, Component.literal("SRN Test"));
            sign.setText(text, true);
        }
        // 2-block-tall oak door (requires only 1 oak_door item, upper half skipped in material map)
        BlockPos doorBottom = scanMin.offset(1, 0, 2);
        level.setBlock(
                doorBottom,
                Blocks.OAK_DOOR
                        .defaultBlockState()
                        .setValue(DoorBlock.FACING, Direction.SOUTH)
                        .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER),
                3);
        level.setBlock(
                doorBottom.above(),
                Blocks.OAK_DOOR
                        .defaultBlockState()
                        .setValue(DoorBlock.FACING, Direction.SOUTH)
                        .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER),
                3);

        // Capture & encode to `.nbt`, persist to server cache, re-parse
        SchematicContent captured = SchematicNbtCodec.captureRegion(level, scanMin, scanMax, false);
        check(
                captured.sizeX() == 3 && captured.sizeY() == 3 && captured.sizeZ() == 3,
                "captured schematic dimensions are 3x3x3");
        byte[] nbtBytes = captured.compressedNbt();
        String sha256 = captured.sha256();
        SchematicStorage.saveServerSchematic(level.getServer(), nbtBytes, level.registryAccess());
        SchematicContent reloaded =
                SchematicStorage.loadServerSchematic(level.getServer(), sha256, level.registryAccess());
        check(
                reloaded != null && reloaded.blocks().size() == captured.blocks().size(),
                "server schematic cache round-trips");

        // Verify chest NBT was stripped while sign front_text survived!
        boolean sawChest = false;
        boolean sawSign = false;
        for (SchematicContent.BlockEntry entry : reloaded.blocks()) {
            BlockState s = reloaded.stateAt(entry.paletteIndex());
            if (s.is(Blocks.CHEST)) {
                sawChest = true;
                check(
                        entry.safeNbt() == null || !entry.safeNbt().contains("Items"),
                        "chest inventory NBT is stripped to prevent Survival item duping");
            } else if (s.is(Blocks.OAK_SIGN)) {
                sawSign = true;
                check(
                        entry.safeNbt() != null && entry.safeNbt().contains("front_text"),
                        "cosmetic sign front_text survives sanitization");
            }
        }
        check(sawChest && sawSign, "captured schematic contains both chest and sign entries");

        // 2. Build a real network: Controller + Cable + MatterProjector + StorageDrawers + Crafter
        BlockPos controllerPos = ORIGIN.offset(10, 0, 0);
        BlockPos projectorPos = ORIGIN.offset(11, 0, 0);
        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(projectorPos, SchematicFeature.PROJECTOR_BLOCK.get().defaultBlockState(), 3);
        ControllerBlockEntity controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        MatterProjectorBlockEntity projector = (MatterProjectorBlockEntity) level.getBlockEntity(projectorPos);

        // Add 8 drawers along z = 1..8 connected via cables
        StorageDrawerBlockEntity[] drawers = new StorageDrawerBlockEntity[8];
        for (int i = 0; i < 8; i++) {
            BlockPos dPos = controllerPos.offset(0, 0, i + 1);
            level.setBlock(dPos, ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), 3);
            drawers[i] = (StorageDrawerBlockEntity) level.getBlockEntity(dPos);
        }
        // Add a Pattern Provider facing WEST into a vanilla Crafter for autocraft order test, plus a BulkStorage for
        // crafted outputs and dismantled drops
        BlockPos crafterPos = controllerPos.west();
        level.setBlock(
                crafterPos,
                ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.WEST),
                3);
        level.setBlock(crafterPos.west(), Blocks.CRAFTER.defaultBlockState(), 3);
        level.setBlock(controllerPos.north(), BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        CrafterBlockEntity crafter = (CrafterBlockEntity) level.getBlockEntity(crafterPos);
        ItemStack planksPattern = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(
                planksPattern,
                new PatternData(List.of(new ItemStack(Items.OAK_LOG)), new ItemStack(Items.OAK_PLANKS, 4)));
        crafter.getPatternInventory().setStackInSlot(0, planksPattern);

        NetworkGraph.rebuildNetwork(level, controllerPos, controller.getNetwork());
        controller.getEnergyStorage().setEnergyDirectly(500_000);
        controller.getNetwork().setActive(true);

        // Verify Matter Projector device hub gating in Controller!
        check(
                controller.getUpgradeDeviceHubCounts().get(UpgradeDeviceHub.MATTER_PROJECTOR.ordinal()) == 1,
                "network counts connected MatterProjector in UpgradeDeviceHub.MATTER_PROJECTOR");
        check(
                controller.isAttributeDeviceUnlocked(DevelopmentAttribute.PROJECTOR_TILING)
                        && controller.isAttributeDeviceUnlocked(DevelopmentAttribute.PROJECTOR_SMART_BUILD),
                "connecting MatterProjector unlocks its Controller upgrade hub");

        // Stock exact materials for single 1x1x1 build:
        // 4 stone_bricks, 1 oak_stairs, 2 stone_brick_slab (double slab!), 1 torch, 1 chest, 1 oak_sign, 1 oak_door
        insertDrawer(drawers[0], Items.STONE_BRICKS, 40);
        insertDrawer(drawers[1], Items.OAK_STAIRS, 16);
        insertDrawer(drawers[2], Items.STONE_BRICK_SLAB, 20);
        insertDrawer(drawers[3], Items.TORCH, 16);
        insertDrawer(drawers[4], Items.CHEST, 16);
        insertDrawer(drawers[5], Items.OAK_SIGN, 16);
        insertDrawer(drawers[6], Items.OAK_DOOR, 16);
        insertDrawer(drawers[7], Items.OAK_LOG, 16);

        // 3. Single 1x1x1 build at PROJECTOR_TILING == 0 -> must succeed!
        BlockPos build1Anchor = ORIGIN.offset(14, 0, 0);
        BlueprintData singleData =
                new BlueprintData(
                        "module_test",
                        sha256,
                        3,
                        3,
                        3,
                        reloaded.blocks().size(),
                        true,
                        build1Anchor,
                        BlueprintTransform.IDENTITY,
                        -1);
        ItemStack bpStack = new ItemStack(SchematicFeature.BLUEPRINT.get());
        bpStack.set(SchematicFeature.BLUEPRINT_DATA.get(), singleData);
        projector.getBlueprintInventory().setStackInSlot(0, bpStack);

        int energyBefore = controller.getEnergyStorage().getEnergyStored();
        projector.startBuilding();
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_BUILDING,
                "single 1x1x1 blueprint starts building at tiling level 0");
        for (int t = 0; t < 200 && projector.getStatus() != MatterProjectorBlockEntity.STATUS_COMPLETED; t++) {
            projector.serverTick();
        }
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_COMPLETED,
                "single 1x1x1 blueprint finishes building with STATUS_COMPLETED (actual="
                        + projector.getStatus()
                        + ")");
        check(
                level.getBlockState(build1Anchor.offset(0, 0, 0)).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(build1Anchor.offset(0, 2, 0)).is(Blocks.TORCH)
                        && level.getBlockState(build1Anchor.offset(0, 0, 1)).getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                        && level.getBlockState(build1Anchor.offset(1, 0, 2)).is(Blocks.OAK_DOOR)
                        && level.getBlockState(build1Anchor.offset(1, 1, 2)).is(Blocks.OAK_DOOR)
                        && level.getBlockState(build1Anchor.offset(1, 1, 2)).getValue(DoorBlock.HALF)
                                == DoubleBlockHalf.UPPER,
                "single build placed pillars, double slab, torch on top of pillar, and full 2-block oak door");
        // Verify built chest is EMPTY (zero item dupe!) and sign text was restored
        ChestBlockEntity builtChest = (ChestBlockEntity) level.getBlockEntity(build1Anchor.offset(1, 0, 1));
        check(builtChest != null && builtChest.getItem(0).isEmpty(), "materialized chest is completely empty");
        SignBlockEntity builtSign = (SignBlockEntity) level.getBlockEntity(build1Anchor.offset(2, 0, 1));
        check(
                builtSign != null && builtSign.getFrontText().getMessage(0, false).getString().equals("SRN Test"),
                "materialized sign retains cosmetic front_text");
        // Verify exact Survival consumption: 4 stone_bricks, 2 stone_brick_slab, 1 oak_door, and FE spent
        check(
                drawers[0].getStoredCount() == 36,
                "consumed exactly 4 stone_bricks (left=" + drawers[0].getStoredCount() + ")");
        check(
                drawers[2].getStoredCount() == 18,
                "double slab consumed exactly 2 slabs (left=" + drawers[2].getStoredCount() + ")");
        check(drawers[6].getStoredCount() == 15, "2-block oak door consumed exactly 1 oak_door item");
        check(
                controller.getEnergyStorage().getEnergyStored() < energyBefore,
                "projector consumed FE energy from connected network");

        // 4. 3D Pattern Tiling locked at level 0 -> blocked with STATUS_TILING_LOCKED!
        BlockPos build2Anchor = ORIGIN.offset(20, 0, 0);
        // 2 tiles along +X with gap = -1 (shares the stone-brick pillar between tile 0 x=2 and tile 1 x=0!)
        BlueprintTransform tiledOverlap = new BlueprintTransform(0, 0, 0, 1, 0, 0, 0, 0, -1, 0, 0, false, false);
        BlueprintData tiledData = singleData.withPlacement(build2Anchor, true).withTransform(tiledOverlap);
        bpStack.set(SchematicFeature.BLUEPRINT_DATA.get(), tiledData);
        projector.getBlueprintInventory().setStackInSlot(0, bpStack.copy());
        projector.startBuilding();
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_TILING_LOCKED,
                "3D-tiled blueprint is strictly blocked at PROJECTOR_TILING == 0");

        // 5. Unlock PROJECTOR_TILING lv 1 & PROJECTOR_SPEED lv 5 in Controller -> tiled build with gap=-1 succeeds!
        FakePlayer admin = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ProjectorAdmin"));
        admin.setPos(controllerPos.getX() + 0.5, controllerPos.getY(), controllerPos.getZ() + 1.5);
        develop(controller, admin, DevelopmentAttribute.PROJECTOR_TILING, 1);
        develop(controller, admin, DevelopmentAttribute.PROJECTOR_SPEED, 5);
        check(
                controller.getProjectorTilingLevel() == 1 && controller.getProjectorSpeedLevel() == 5,
                "Controller unlocked PROJECTOR_TILING lv 1 and PROJECTOR_SPEED lv 5");

        int bricksBeforeTiled = drawers[0].getStoredCount();
        projector.startBuilding();
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_BUILDING,
                "tiled 2x1x1 blueprint starts after unlocking PROJECTOR_TILING lv 1");
        for (int t = 0; t < 40 && projector.getStatus() != MatterProjectorBlockEntity.STATUS_COMPLETED; t++) {
            projector.serverTick();
        }
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_COMPLETED,
                "tiled 2x1x1 blueprint with gap=-1 completes cleanly");
        // Verify overlap deduplication: each module has 4 stone_bricks (2 left + 2 right); sharing the middle column
        // means 2 tiles consume 6 stone_bricks instead of 8!
        int bricksSpentTiled = bricksBeforeTiled - drawers[0].getStoredCount();
        check(
                bricksSpentTiled == 6,
                "gap=-1 shared pillar deduplicated stone_bricks cost to 6 instead of 8 (spent="
                        + bricksSpentTiled
                        + ")");
        check(
                level.getBlockState(build2Anchor.offset(4, 0, 0)).is(Blocks.STONE_BRICKS)
                        && level.getBlockState(build2Anchor.offset(2, 0, 0)).is(Blocks.STONE_BRICKS),
                "tiled second module materialized at shared-pillar offset");

        // 6. Test PROJECTOR_SMART_BUILD: DISMANTLE obstructing stone back into network (and NEVER break Bedrock!)
        //    plus 1-click autocraft ordering for missing Oak Planks!
        BlockPos scan2Pos = ORIGIN.offset(0, 5, 0);
        level.setBlock(scan2Pos, Blocks.OAK_PLANKS.defaultBlockState(), 3);
        level.setBlock(scan2Pos.east(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        SchematicContent mini = SchematicNbtCodec.captureRegion(level, scan2Pos, scan2Pos.east(), false);
        byte[] miniBytes = mini.compressedNbt();
        String miniHash = mini.sha256();
        SchematicStorage.saveServerSchematic(level.getServer(), miniBytes, level.registryAccess());

        BlockPos build3Anchor = ORIGIN.offset(14, 0, 8);
        // Place obstructing cobblestone at build3Anchor.east() and Bedrock at build3Anchor (to test unbreakable safety)
        level.setBlock(build3Anchor.east(), Blocks.COBBLESTONE.defaultBlockState(), 3);
        BlueprintData miniBp =
                new BlueprintData("mini", miniHash, 2, 1, 1, 2, true, build3Anchor, BlueprintTransform.IDENTITY, -1);
        ItemStack miniStack = new ItemStack(SchematicFeature.BLUEPRINT.get());
        miniStack.set(SchematicFeature.BLUEPRINT_DATA.get(), miniBp);
        projector.getBlueprintInventory().setStackInSlot(0, miniStack);

        // Before unlocking PROJECTOR_SMART_BUILD, cycleReplaceMode cannot enter DISMANTLE and orderAllMissing returns 0
        projector.cycleReplaceMode(); // SOFT_BLOCKS
        projector.cycleReplaceMode(); // wraps back to AIR_ONLY (DISMANTLE locked!)
        check(
                projector.getReplaceMode() == MatterProjectorBlockEntity.ReplaceMode.AIR_ONLY,
                "DISMANTLE replace mode stays locked until PROJECTOR_SMART_BUILD is purchased");
        check(
                projector.orderAllMissingMaterials() == 0,
                "1-click autocraft ordering stays locked until PROJECTOR_SMART_BUILD is purchased");

        // Unlock PROJECTOR_SMART_BUILD
        develop(controller, admin, DevelopmentAttribute.PROJECTOR_SMART_BUILD, 1);
        projector.cycleReplaceMode(); // SOFT_BLOCKS
        projector.cycleReplaceMode(); // DISMANTLE!
        check(
                projector.getReplaceMode() == MatterProjectorBlockEntity.ReplaceMode.DISMANTLE,
                "DISMANTLE replace mode unlocks after PROJECTOR_SMART_BUILD");

        // Order missing Oak Planks via 1-click autocraft!
        int logsBeforeOrder = drawers[7].getStoredCount();
        int ordered = projector.orderAllMissingMaterials();
        check(ordered == 1, "orderAllMissingMaterials submits autocraft job for missing oak_planks");
        check(
                controller.getNetwork().getInFlightCraftCount(new ItemStack(Items.OAK_PLANKS)) >= 4
                        && controller.getNetwork().getActiveJobsMap().size() == 1,
                "network scheduled active autocraft job for oak_planks requested by MatterProjector");
        check(
                drawers[7].getStoredCount() == logsBeforeOrder - 1,
                "autocraft job reserved oak_log from network storage");
        // Provide crafted oak planks in network storage so we can immediately test DISMANTLE + build completion
        controller.getNetwork().cancelAllJobs();
        controller.getNetwork().insertItem(new ItemStack(Items.OAK_PLANKS, 4), false);
        check(
                controller.getNetwork().getStoredCount(new ItemStack(Items.OAK_PLANKS)) == 4,
                "network BulkStorage holds 4 oak_planks ready for MatterProjector");

        // Run projector: should dismantle obstructing cobblestone into network storage AND place both target blocks!
        projector.startBuilding();
        for (int t = 0; t < 30 && projector.getStatus() != MatterProjectorBlockEntity.STATUS_COMPLETED; t++) {
            projector.serverTick();
        }
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_COMPLETED
                        && level.getBlockState(build3Anchor).is(Blocks.OAK_PLANKS)
                        && level.getBlockState(build3Anchor.east()).is(Blocks.STONE_BRICKS),
                "DISMANTLE cleared obstructing cobblestone and built both target blocks (status="
                        + projector.getStatus()
                        + ", detail="
                        + projector.getStatusDetail()
                        + ")");
        check(
                controller.getNetwork().getStoredCount(new ItemStack(Items.COBBLESTONE)) >= 1,
                "dismantled cobblestone drop was inserted straight back into Resource Network storage");

        // Verify Bedrock is NEVER broken even in DISMANTLE mode
        BlockPos bedrockAnchor = ORIGIN.offset(14, 0, 12);
        level.setBlock(bedrockAnchor, Blocks.BEDROCK.defaultBlockState(), 3);
        ItemStack bedrockBpStack = new ItemStack(SchematicFeature.BLUEPRINT.get());
        bedrockBpStack.set(SchematicFeature.BLUEPRINT_DATA.get(), miniBp.withPlacement(bedrockAnchor, true));
        projector.getBlueprintInventory().setStackInSlot(0, bedrockBpStack);
        projector.startBuilding();
        for (int t = 0; t < 20; t++) {
            projector.serverTick();
        }
        check(level.getBlockState(bedrockAnchor).is(Blocks.BEDROCK), "DISMANTLE never breaks unbreakable Bedrock");

        // 7. Verify MatterProjectorBlockEntity NBT save & reload persistence
        CompoundTag savedTag = projector.saveWithFullMetadata(level.registryAccess());
        MatterProjectorBlockEntity restored =
                new MatterProjectorBlockEntity(
                        projectorPos, SchematicFeature.PROJECTOR_BLOCK.get().defaultBlockState());
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
        check(
                restored.getReplaceMode() == MatterProjectorBlockEntity.ReplaceMode.DISMANTLE
                        && restored.getBlueprintData().hasSchematic()
                        && restored.getBlueprintData().contentHash().equals(miniHash),
                "MatterProjectorBlockEntity preserves replaceMode and blueprint data across NBT save/reload");
        check(
                SchematicLimits.projectionRange(controller.getProjectorRangeLevel()) == 32,
                "base projection range is 32 blocks");

        // 8. Regression test for user-reported backward progress bug (74 -> 73 -> 72):
        //    A schematic containing GRASS_BLOCK directly beneath a solid SPRUCE_LOG must stay 100% completed even
        //    after Minecraft random ticks turn the covered grass_block into dirt, AND an unreplaceable obstruction in
        //    AIR_ONLY mode must pause cleanly with an explanatory status instead of spinning forever.
        BlockPos grassSrc = ORIGIN.offset(4, 5, 0);
        level.setBlock(grassSrc, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(grassSrc.above(), Blocks.SPRUCE_LOG.defaultBlockState(), 3);
        SchematicContent grassWall = SchematicNbtCodec.captureRegion(level, grassSrc, grassSrc.above(), false);
        SchematicStorage.saveServerSchematic(level.getServer(), grassWall.compressedNbt(), level.registryAccess());

        BlockPos grassBuild = ORIGIN.offset(18, 0, 12);
        level.setBlock(grassBuild, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        level.setBlock(grassBuild.above(), Blocks.AIR.defaultBlockState(), 3);
        controller.getNetwork().insertItem(new ItemStack(Items.SPRUCE_LOG, 16), false);
        projector.setReplaceMode(MatterProjectorBlockEntity.ReplaceMode.AIR_ONLY);
        BlueprintData grassBp =
                new BlueprintData(
                        "grass_log_test",
                        grassWall.sha256(),
                        1,
                        2,
                        1,
                        2,
                        true,
                        grassBuild,
                        BlueprintTransform.IDENTITY,
                        -1);
        ItemStack grassBpStack = new ItemStack(SchematicFeature.BLUEPRINT.get());
        grassBpStack.set(SchematicFeature.BLUEPRINT_DATA.get(), grassBp);
        projector.getBlueprintInventory().setStackInSlot(0, grassBpStack);
        projector.startBuilding();
        for (int t = 0; t < 20 && projector.getStatus() != MatterProjectorBlockEntity.STATUS_COMPLETED; t++) {
            projector.serverTick();
        }
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_COMPLETED && projector.getPlacedCount() == 2,
                "grass+spruce_log build completes cleanly at 2/2");

        // Simulate vanilla random tick turning covered grass_block into dirt beneath the placed spruce_log!
        level.setBlock(grassBuild, Blocks.DIRT.defaultBlockState(), 3);
        check(
                projector.computeMaterialRows(level).isEmpty() && projector.getPlacedCount() == 2,
                "covered grass_block decayed to dirt under spruce_log still counts as 2/2 with 0 missing materials");
        projector.startBuilding();
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_COMPLETED && projector.getPlacedCount() == 2,
                "re-starting projector after grass-to-dirt decay stays STATUS_COMPLETED (never counts backwards)");

        // Verify AIR_ONLY obstruction pauses cleanly instead of infinite-looping in STATUS_BUILDING
        BlockPos blockedBuild = ORIGIN.offset(22, 0, 12);
        level.setBlock(blockedBuild, Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(blockedBuild.above(), Blocks.AIR.defaultBlockState(), 3);
        ItemStack blockedBpStack = new ItemStack(SchematicFeature.BLUEPRINT.get());
        blockedBpStack.set(SchematicFeature.BLUEPRINT_DATA.get(), grassBp.withPlacement(blockedBuild, true));
        projector.getBlueprintInventory().setStackInSlot(0, blockedBpStack);
        projector.startBuilding();
        for (int t = 0; t < 20; t++) {
            projector.serverTick();
        }
        check(
                projector.getStatus() == MatterProjectorBlockEntity.STATUS_PAUSED
                        && projector.getPlacedCount() == 1
                        && !projector.getStatusDetail().isEmpty(),
                "AIR_ONLY mode builds clear blocks and pauses cleanly with obstruction status instead of spinning"
                        + " forever (status="
                        + projector.getStatus()
                        + ", detail="
                        + projector.getStatusDetail()
                        + ")");
    }

    private void insertDrawer(StorageDrawerBlockEntity drawer, net.minecraft.world.item.Item item, int count) {
        try (Transaction tx = Transaction.openRoot()) {
            drawer.getItemHandler().insert(0, ItemResource.of(item), count, tx);
            tx.commit();
        }
    }

    private void develop(
            ControllerBlockEntity controller, FakePlayer player, DevelopmentAttribute attr, int targetLevel) {
        player.setGameMode(GameType.CREATIVE);
        var menu = new ControllerMenu(96, player.getInventory(), controller);
        player.containerMenu = menu;
        for (int cur = controller.getDevelopmentLevel(attr); cur < targetLevel; cur++) {
            check(
                    menu.clickMenuButton(player, attr.ordinal() + ControllerMenu.UPGRADE_STRIDE * cur),
                    "purchased " + attr + " lv " + (cur + 1));
        }
        player.containerMenu = player.inventoryMenu;
        player.setGameMode(GameType.SURVIVAL);
    }
}
