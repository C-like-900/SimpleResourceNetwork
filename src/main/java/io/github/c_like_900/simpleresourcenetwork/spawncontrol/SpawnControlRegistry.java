package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Global server-side registry &amp; NeoForge spawn event interceptor for Spawn Suppressors (zero-light natural spawn
 * blocking) and Spawner Modulators (suppressing vanilla double-spawns on modulated spawners).
 */
public final class SpawnControlRegistry {
    private static final Set<SpawnSuppressorBlockEntity> SUPPRESSORS = ConcurrentHashMap.newKeySet();
    private static final Set<SpawnerModulatorBlockEntity> MODULATORS = ConcurrentHashMap.newKeySet();
    private static boolean eventsRegistered;

    private SpawnControlRegistry() {}

    public static void registerEvents() {
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(SpawnControlRegistry::onPositionCheck);
        }
    }

    public static void registerSuppressor(SpawnSuppressorBlockEntity be) {
        if (be != null) {
            SUPPRESSORS.add(be);
        }
    }

    public static void unregisterSuppressor(SpawnSuppressorBlockEntity be) {
        if (be != null) {
            SUPPRESSORS.remove(be);
        }
    }

    public static void registerModulator(SpawnerModulatorBlockEntity be) {
        if (be != null) {
            MODULATORS.add(be);
        }
    }

    public static void unregisterModulator(SpawnerModulatorBlockEntity be) {
        if (be != null) {
            MODULATORS.remove(be);
        }
    }

    /** Direct helper also usable by server integration tests to test natural spawn suppression deterministically. */
    public static boolean isNaturalSpawnBlocked(Level level, Vec3 pos, boolean isHostile, boolean isPhantom) {
        if (level == null || SUPPRESSORS.isEmpty()) {
            return false;
        }
        ResourceKey<Level> dim = level.dimension();
        for (SpawnSuppressorBlockEntity sup : SUPPRESSORS) {
            if (sup.isRemoved() || sup.getLevel() == null || !sup.getLevel().dimension().equals(dim)) {
                if (sup.isRemoved()) {
                    SUPPRESSORS.remove(sup);
                }
                continue;
            }
            if (!sup.isSuppressionActive()) {
                continue;
            }
            SpawnControlMath.SuppressorConfig cfg = sup.getConfig();
            if (!SpawnControlMath.shouldSuppressMob(cfg.filterMode(), isHostile, isPhantom)) {
                continue;
            }
            BlockPos bp = sup.getBlockPos();
            if (SpawnControlMath.insideCubeRadius(
                    bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, pos.x, pos.y, pos.z, cfg.radius())) {
                sup.recordBlockedSpawn();
                return true;
            }
        }
        return false;
    }

    private static void onPositionCheck(MobSpawnEvent.PositionCheck event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        EntitySpawnReason reason = event.getSpawnType();

        // 1. Suppress vanilla duplicate spawns for any spawner currently owned by an attached Spawner Modulator
        if (reason == EntitySpawnReason.SPAWNER && event.getSpawner() != null && !MODULATORS.isEmpty()) {
            var ownerEither = event.getSpawner().getOwner();
            BlockEntity spawnerBe = ownerEither.left().orElse(null);
            if (spawnerBe != null && spawnerBe.getLevel() != null) {
                ResourceKey<Level> dim = spawnerBe.getLevel().dimension();
                BlockPos spawnerPos = spawnerBe.getBlockPos();
                for (SpawnerModulatorBlockEntity mod : MODULATORS) {
                    if (mod.isRemoved() || mod.getLevel() == null) {
                        if (mod.isRemoved()) {
                            MODULATORS.remove(mod);
                        }
                        continue;
                    }
                    if (mod.getLevel().dimension().equals(dim) && spawnerPos.equals(mod.getTargetSpawnerPos())) {
                        event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
                        return;
                    }
                }
            }
        }

        // 2. Natural & patrol spawn suppression inside any active Spawn Suppressor radius (zero light sources!)
        if ((reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.PATROL) && !SUPPRESSORS.isEmpty()) {
            Entity entity = event.getEntity();
            if (entity != null && entity.level() != null) {
                boolean isHostile = entity.getType().getCategory() == MobCategory.MONSTER;
                boolean isPhantom = entity instanceof Phantom;
                if (isNaturalSpawnBlocked(entity.level(), entity.position(), isHostile, isPhantom)) {
                    event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
                }
            }
        }
    }
}
