package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Global server-side registry &amp; NeoForge spawn event interceptor for Spawn Suppressors (zero-light natural spawn
 * blocking) and Spawner Modulators (suppressing vanilla double-spawns on modulated spawners).
 */
public final class SpawnControlRegistry {
    /** Persistent entity tag marking a mob pacified by the Spawner Modulator with full gravity &amp; water physics. */
    public static final String STASIS_NO_AI_TAG = "srn_stasis_noai";

    private static final Set<SpawnSuppressorBlockEntity> SUPPRESSORS = ConcurrentHashMap.newKeySet();
    private static final Set<SpawnerModulatorBlockEntity> MODULATORS = ConcurrentHashMap.newKeySet();
    private static boolean eventsRegistered;

    private SpawnControlRegistry() {}

    public static void registerEvents() {
        if (!eventsRegistered) {
            eventsRegistered = true;
            NeoForge.EVENT_BUS.addListener(SpawnControlRegistry::onPositionCheck);
            NeoForge.EVENT_BUS.addListener(SpawnControlRegistry::onEntityJoinLevel);
            NeoForge.EVENT_BUS.addListener(SpawnControlRegistry::onLivingChangeTarget);
            NeoForge.EVENT_BUS.addListener(SpawnControlRegistry::onEntityTickPre);
        }
    }

    /**
     * Disables a mob's AI goals, targeting, and self-movement WITHOUT setting vanilla {@code NoAI}, so native Minecraft
     * gravity, falling, water currents, pistons, and knockback still act normally.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void applyPhysicsStasisNoAi(Mob mob) {
        if (mob == null) {
            return;
        }
        mob.addTag(STASIS_NO_AI_TAG);
        mob.setNoAi(false);
        mob.setNoGravity(false);
        mob.goalSelector.removeAllGoals(g -> true);
        mob.targetSelector.removeAllGoals(g -> true);
        mob.setTarget(null);
        mob.setAggressive(false);
        mob.getNavigation().stop();
        mob.setXxa(0.0f);
        mob.setYya(0.0f);
        mob.setZza(0.0f);
        mob.setJumping(false);
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
        if (mob.level() instanceof ServerLevel sl) {
            Brain brain = mob.getBrain();
            brain.stopAll(sl, (LivingEntity) mob);
            brain.clearMemories();
        }
    }

    public static boolean isPhysicsStasisNoAi(Entity entity) {
        return entity != null && entity.entityTags().contains(STASIS_NO_AI_TAG);
    }

    private static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof Mob mob && isPhysicsStasisNoAi(mob)) {
            applyPhysicsStasisNoAi(mob);
        }
    }

    private static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (isPhysicsStasisNoAi(event.getEntity())) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        }
    }

    private static void onEntityTickPre(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Mob mob) || !isPhysicsStasisNoAi(mob)) {
            return;
        }
        mob.setNoGravity(false);
        mob.setTarget(null);
        mob.setAggressive(false);
        mob.getNavigation().stop();
        mob.setXxa(0.0f);
        mob.setYya(0.0f);
        mob.setZza(0.0f);
        mob.setJumping(false);
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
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
