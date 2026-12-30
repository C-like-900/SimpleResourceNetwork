package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlMath;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlRegistry;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlock;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;

/**
 * Dedicated-server integration checks for Stage IV (Spawn Control): verifies zero-light natural spawn suppression in
 * radius and Pheromone Spawner Modulator consuming live SRN Sugar, Rotten Flesh, Redstone, Ender Pearl (NoAI), and
 * Spider Eye to spawn silent, NoAI, 1-heart Creepers cleanly.
 */
final class SpawnControlChecks {
    private static final BlockPos ORIGIN = new BlockPos(34_000, 120, 34_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new SpawnControlChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-4, -2, -4), ORIGIN.offset(8, 6, 8))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        // Solid stone floor beneath spawner area so spawned creepers have safe open space
        for (int x = -3; x <= 7; x++) {
            for (int z = -3; z <= 7; z++) {
                level.setBlock(ORIGIN.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }

        BlockPos ctrlPos = ORIGIN;
        BlockPos bulkPos = ORIGIN.offset(1, 0, 0);
        BlockPos supPos = ORIGIN.offset(2, 0, 0);
        BlockPos modPos = ORIGIN.offset(3, 0, 0);
        BlockPos spawnerPos = ORIGIN.offset(3, 0, 1);

        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(supPos, SpawnControlFeature.SUPPRESSOR_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(
                modPos,
                SpawnControlFeature.MODULATOR_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(SpawnerModulatorBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(spawnerPos, Blocks.SPAWNER.defaultBlockState(), 3);

        EntityType<?> creeperType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("creeper"));
        var spawnerBe = (SpawnerBlockEntity) level.getBlockEntity(spawnerPos);
        spawnerBe.setEntityId(creeperType, level.getRandom());

        // Fill Bulk Storage with consumables for a fully boosted NoAI + Weakened + Silent + Ignore-Conditions spawn!
        var bulk = (BulkStorageBlockEntity) level.getBlockEntity(bulkPos);
        try (Transaction tx = Transaction.openRoot()) {
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.SUGAR)), 16, tx);
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.ROTTEN_FLESH)), 32, tx);
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.REDSTONE)), 16, tx);
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.ENDER_PEARL)), 8, tx);
            bulk.getItemHandler().insert(ItemResource.of(new ItemStack(Items.SPIDER_EYE)), 8, tx);
            tx.commit();
        }

        var ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        ctrl.getEnergyStorage().setEnergyDirectly(100_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, ctrl.getNetwork());
        ctrl.serverTick();

        // 1. Spawn Suppressor tests (blocks natural hostiles inside 24-block radius without light, allows outside)
        var sup = (SpawnSuppressorBlockEntity) level.getBlockEntity(supPos);
        sup.applyConfig(
                new SpawnControlMath.SuppressorConfig(
                        24, SpawnControlMath.FILTER_HOSTILE, SpawnControlMath.RS_ALWAYS, false));
        check(sup.isSuppressionActive(), "Spawn Suppressor activates when connected to powered network");
        check(
                SpawnControlRegistry.isNaturalSpawnBlocked(
                        level, Vec3.atCenterOf(supPos.offset(10, 0, 10)), true, false),
                "natural hostile spawn inside 24-block radius is suppressed");
        check(
                !SpawnControlRegistry.isNaturalSpawnBlocked(
                        level, Vec3.atCenterOf(supPos.offset(10, 0, 10)), false, false),
                "passive animal spawn is not blocked by HOSTILE filter");
        check(
                !SpawnControlRegistry.isNaturalSpawnBlocked(
                        level, Vec3.atCenterOf(supPos.offset(40, 0, 0)), true, false),
                "natural hostile spawn outside 24-block radius is untouched");
        check(sup.getBlockedCount() == 1L, "blocked spawn counter increments accurately");

        // 2. Spawner Modulator tests (real Creeper spawning with NoAI, Silent, 2 HP & real resource consumption!)
        var mod = (SpawnerModulatorBlockEntity) level.getBlockEntity(modPos);
        check(mod.findAttachedSpawner() == spawnerBe, "Modulator detects attached vanilla Creeper spawner");
        mod.applyConfig(new SpawnControlMath.ModulatorConfig(2, 1, true, true, true, true, SpawnControlMath.RS_ALWAYS));
        int spawned = mod.executeModulatedSpawnCycle(level, spawnerBe, creeperType);
        check(spawned >= 1 && spawned <= 3, "Modulator spawned real Creepers (" + spawned + ")");

        List<Creeper> creepers =
                level.getEntitiesOfClass(Creeper.class, new AABB(spawnerPos).inflate(8.0), Creeper::isAlive);
        check(creepers.size() == spawned, "all spawned Creepers exist live in world");
        for (Creeper c : creepers) {
            check(
                    SpawnControlRegistry.isPhysicsStasisNoAi(c),
                    "Physics-preserving NoAI stasis tag applied cleanly to spawned Creeper");
            check(!c.isNoAi(), "vanilla NoAI flag stays false so gravity & water physics still work");
            // Lift Creeper 4 blocks in the air and tick it — must fall cleanly under gravity!
            double startY = spawnerPos.getY() + 4.0;
            c.snapTo(spawnerPos.getX() + 0.5, startY, spawnerPos.getZ() + 2.5, 0.0f, 0.0f);
            for (int t = 0; t < 10; t++) {
                c.tick();
            }
            check(
                    c.getY() < startY - 0.5,
                    "NoAI Creeper falls under real gravity instead of floating (startY="
                            + startY
                            + ", afterY="
                            + c.getY()
                            + ")");
            check(c.getTarget() == null, "NoAI Creeper never acquires a target");
            check(c.isSilent(), "Silent modifier applied cleanly to spawned Creeper");
            check(
                    c.getHealth() <= 2.01f,
                    "Weakened modifier lowered Creeper health to 1 heart (got " + c.getHealth() + ")");
            c.discard();
        }
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.SUGAR)) == 14,
                "speedLevel 2 consumed exactly 2 Sugar from network");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.ROTTEN_FLESH)) == 30,
                "extraMobs 1 consumed exactly 2 Rotten Flesh from network");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.REDSTONE)) == 14,
                "ignoreConditions consumed exactly 2 Redstone from network");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.ENDER_PEARL)) == 7,
                "NoAI fallback consumed 1 Ender Pearl when no XP Obelisk present");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.SPIDER_EYE)) == 7,
                "Weakened consumed 1 Spider Eye from network");

        // Cleanup entities & blocks
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-4, -2, -4), ORIGIN.offset(8, 6, 8))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("SpawnControlChecks: " + msg);
        }
    }
}
