package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pheromone Spawner Modulator (Феромонный модулятор спавнера): attaches to a vanilla Mob Spawner, consumes live SRN
 * resources per spawn cycle to modulate speed, pack size, spawn conditions, NoAI stasis, HP weakening, and silence, and
 * obeys redstone (integrating directly with Logic Beacons).
 */
public final class SpawnerModulatorBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {
    private static final int PLAYER_CHECK_RADIUS = 16;

    private @Nullable ResourceNetwork network;
    private SpawnControlMath.ModulatorConfig config = SpawnControlMath.ModulatorConfig.DEFAULT;
    private int cooldownTicks = 240;
    private boolean active;
    private String lastMobName = "";
    private String warningText = "";

    public SpawnerModulatorBlockEntity(BlockPos pos, BlockState state) {
        super(SpawnControlFeature.MODULATOR_ENTITY.get(), pos, state);
    }

    public SpawnControlMath.ModulatorConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return network != null && network.isActive();
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public String getLastMobName() {
        return lastMobName;
    }

    public String getWarningText() {
        return warningText;
    }

    public BlockPos getTargetSpawnerPos() {
        Direction dir =
                getBlockState().hasProperty(SpawnerModulatorBlock.FACING)
                        ? getBlockState().getValue(SpawnerModulatorBlock.FACING)
                        : Direction.NORTH;
        return worldPosition.relative(dir);
    }

    public @Nullable SpawnerBlockEntity findAttachedSpawner() {
        if (level == null) {
            return null;
        }
        BlockPos target = getTargetSpawnerPos();
        if (!level.isLoaded(target)) {
            return null;
        }
        return level.getBlockEntity(target) instanceof SpawnerBlockEntity spawner ? spawner : null;
    }

    public void applyConfig(SpawnControlMath.ModulatorConfig next) {
        if (next == null) {
            return;
        }
        this.config = next;
        int maxInterval = SpawnControlMath.cycleIntervalTicks(next.speedLevel());
        if (cooldownTicks > maxInterval) {
            cooldownTicks = maxInterval;
        }
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel serverLevel) || isRemoved()) {
            return;
        }
        SpawnControlRegistry.registerModulator(this);
        SpawnerBlockEntity spawner = findAttachedSpawner();
        boolean hasRs = serverLevel.hasNeighborSignal(worldPosition);
        boolean rsOk = SpawnControlMath.redstoneAllows(config.redstoneMode(), hasRs);
        boolean netOk = isNetworkActive();

        boolean nextActive = spawner != null && rsOk && netOk;
        if (nextActive != active) {
            active = nextActive;
            BlockState st = getBlockState();
            if (st.hasProperty(SpawnerModulatorBlock.ACTIVE)
                    && st.getValue(SpawnerModulatorBlock.ACTIVE) != nextActive) {
                serverLevel.setBlock(
                        worldPosition, st.setValue(SpawnerModulatorBlock.ACTIVE, nextActive), Block.UPDATE_ALL);
            }
        }

        if (spawner == null) {
            lastMobName = "";
            warningText = "Не подключён к рассаднику монстров";
            return;
        }
        Entity display = spawner.getSpawner().getOrCreateDisplayEntity(serverLevel, spawner.getBlockPos());
        if (display == null) {
            lastMobName = "Пустой спавнер";
            warningText = "В рассаднике нет моба";
            return;
        }
        lastMobName = display.getType().getDescription().getString();

        if (!netOk) {
            warningText = "Нет питания сети";
            return;
        }
        if (!rsOk) {
            warningText = "Отключён сигналом редстоуна";
            return;
        }

        if (cooldownTicks > 0) {
            cooldownTicks--;
        }
        if (cooldownTicks <= 0) {
            executeModulatedSpawnCycle(serverLevel, spawner, display.getType());
        }
    }

    /** Executes one resource-paid modulated spawn cycle. Exposed for server integration tests. */
    public int executeModulatedSpawnCycle(ServerLevel serverLevel, SpawnerBlockEntity spawner, EntityType<?> mobType) {
        if (network == null || !network.isActive()) {
            cooldownTicks = 40;
            return 0;
        }
        ControllerBlockEntity controller = network.getController();
        if (controller == null || controller.isRemoved()) {
            cooldownTicks = 40;
            return 0;
        }

        List<String> missing = new ArrayList<>();

        // 1. Speed modifier (Sugar)
        int effSpeed = config.speedLevel();
        if (effSpeed > 0 && !tryConsumeItem(network, Items.SUGAR, effSpeed)) {
            effSpeed = 0;
            missing.add("Сахар");
        }
        cooldownTicks = SpawnControlMath.cycleIntervalTicks(effSpeed);

        // 2. Ignore conditions (Redstone)
        boolean effIgnore = config.ignoreConditions();
        if (effIgnore && !tryConsumeItem(network, Items.REDSTONE, SpawnControlMath.redstoneCost(config))) {
            effIgnore = false;
            missing.add("Кр. пыль");
        }

        BlockPos spPos = spawner.getBlockPos();
        if (!effIgnore) {
            boolean playerNear =
                    serverLevel.hasNearbyAlivePlayer(
                            spPos.getX() + 0.5, spPos.getY() + 0.5, spPos.getZ() + 0.5, PLAYER_CHECK_RADIUS);
            if (!playerNear) {
                warningText = "Нет игрока рядом (≤16 бл.)";
                return 0;
            }
        }

        // 3. Base energy check
        int feCost = SpawnControlMath.cycleEnergyCost(config);
        if (controller.getEnergyStorage().getEnergyStored() < feCost) {
            warningText = "Не хватает энергии (" + feCost + " FE)";
            return 0;
        }
        controller.getEnergyStorage().extractEnergy(feCost, false);

        // 4. Pack size modifier (Rotten Flesh)
        int effExtra = config.extraMobs();
        if (effExtra > 0 && !tryConsumeItem(network, Items.ROTTEN_FLESH, SpawnControlMath.rottenFleshCost(config))) {
            effExtra = 0;
            missing.add("Гнил. плоть");
        }
        int desiredCount = SpawnControlMath.totalMobsPerCycle(effExtra);

        // Entity density cap to protect server TPS
        AABB capBox = new AABB(spPos).inflate(10.0);
        int nearbySame = serverLevel.getEntities(mobType, capBox, Entity::isAlive).size();
        int maxCap = 10 + effExtra * 2;
        if (nearbySame >= maxCap) {
            warningText = "Лимит мобов рядом (" + nearbySame + "/" + maxCap + ")";
            return 0;
        }
        int spawnBudget = Math.min(desiredCount, maxCap - nearbySame);

        // 5. NoAI Stasis modifier (XP from XP Obelisk OR 1 Ender Pearl fallback)
        boolean effNoAi = config.noAi();
        if (effNoAi) {
            int xpNeed = SpawnControlMath.noAiXpCost(config, spawnBudget);
            long xpAvail = network.getPoolSummary(NetworkPoolType.EXPERIENCE).stored();
            if (xpAvail >= xpNeed) {
                network.extractPool(NetworkPoolType.EXPERIENCE, xpNeed);
            } else if (!tryConsumeItem(network, Items.ENDER_PEARL, 1)) {
                effNoAi = false;
                missing.add("XP/Жемчуг");
            }
        }

        // 6. Weakened 1-heart modifier (Spider Eye)
        boolean effWeak = config.weakened();
        if (effWeak && !tryConsumeItem(network, Items.SPIDER_EYE, SpawnControlMath.spiderEyeCost(config))) {
            effWeak = false;
            missing.add("Паучий глаз");
        }

        boolean effSilent = config.silent();

        // 7. Spawn real mobs around the spawner with requested pheromone parameters
        var rand = serverLevel.getRandom();
        int spawned = 0;
        for (int i = 0; i < spawnBudget; i++) {
            double sx = spPos.getX() + (rand.nextDouble() - rand.nextDouble()) * 3.5 + 0.5;
            double sy = spPos.getY() + rand.nextInt(3) - 1;
            double sz = spPos.getZ() + (rand.nextDouble() - rand.nextDouble()) * 3.5 + 0.5;
            BlockPos candidate = BlockPos.containing(sx, sy, sz);
            if (!serverLevel.getBlockState(candidate).getCollisionShape(serverLevel, candidate).isEmpty()) {
                candidate = spPos.above();
                sx = candidate.getX() + 0.5;
                sy = candidate.getY();
                sz = candidate.getZ() + 0.5;
            }
            Entity created = mobType.create(serverLevel, EntitySpawnReason.SPAWNER);
            if (created == null) {
                break;
            }
            created.snapTo(sx, sy, sz, rand.nextFloat() * 360.0f, 0.0f);
            if (!serverLevel.noCollision(created)) {
                continue;
            }
            if (created instanceof Mob mob) {
                if (effNoAi) {
                    SpawnControlRegistry.applyPhysicsStasisNoAi(mob);
                }
                if (effSilent) {
                    mob.setSilent(true);
                }
                if (effWeak) {
                    mob.setHealth(Math.min(2.0f, mob.getMaxHealth()));
                }
            }
            if (serverLevel.addFreshEntity(created)) {
                spawned++;
            }
        }
        if (spawned > 0) {
            serverLevel.levelEvent(2004, spPos, 0);
        }
        warningText = missing.isEmpty() ? "" : ("Нет: " + String.join(", ", missing));
        return spawned;
    }

    private static boolean tryConsumeItem(ResourceNetwork net, Item item, int count) {
        if (count <= 0) {
            return true;
        }
        ItemStack probe = new ItemStack(item);
        if (net.getStoredCount(probe) < count) {
            return false;
        }
        ItemStack extracted = net.extractItem(probe, count, false);
        return extracted.getCount() >= count;
    }

    public void writeOpeningData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(worldPosition);
        config.write(buf);
        buf.writeBoolean(findAttachedSpawner() != null);
        buf.writeUtf(lastMobName == null ? "" : lastMobName, SpawnControlFeature.ModulatorStatePayload.MAX_STR);
        buf.writeBoolean(active);
        buf.writeBoolean(isNetworkActive());
        buf.writeVarInt(cooldownTicks);
        buf.writeVarInt(SpawnControlMath.cycleIntervalTicks(config.speedLevel()));
        buf.writeUtf(warningText == null ? "" : warningText, SpawnControlFeature.ModulatorStatePayload.MAX_STR);
    }

    public SpawnControlFeature.ModulatorStatePayload createStatePayload(int containerId) {
        return new SpawnControlFeature.ModulatorStatePayload(
                containerId,
                worldPosition,
                config,
                findAttachedSpawner() != null,
                lastMobName == null ? "" : lastMobName,
                active,
                isNetworkActive(),
                cooldownTicks,
                SpawnControlMath.cycleIntervalTicks(config.speedLevel()),
                warningText == null ? "" : warningText);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) {
            SpawnControlRegistry.registerModulator(this);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        SpawnControlRegistry.unregisterModulator(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        SpawnControlRegistry.unregisterModulator(this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.simple_resource_network.spawner_modulator");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inv, Player player) {
        return new SpawnerModulatorMenu(containerId, inv, this);
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return worldPosition;
    }

    @Override
    public @Nullable ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
        if (level != null && !level.isClientSide() && !isRemoved()) {
            SpawnControlRegistry.registerModulator(this);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("SpeedLevel", config.speedLevel());
        output.putInt("ExtraMobs", config.extraMobs());
        output.putBoolean("IgnoreConditions", config.ignoreConditions());
        output.putBoolean("NoAi", config.noAi());
        output.putBoolean("Weakened", config.weakened());
        output.putBoolean("Silent", config.silent());
        output.putInt("RedstoneMode", config.redstoneMode());
        output.putInt("Cooldown", cooldownTicks);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        config =
                new SpawnControlMath.ModulatorConfig(
                        input.getIntOr("SpeedLevel", 0),
                        input.getIntOr("ExtraMobs", 0),
                        input.getBooleanOr("IgnoreConditions", false),
                        input.getBooleanOr("NoAi", false),
                        input.getBooleanOr("Weakened", false),
                        input.getBooleanOr("Silent", false),
                        input.getIntOr("RedstoneMode", SpawnControlMath.RS_ALWAYS));
        cooldownTicks = Math.max(0, input.getIntOr("Cooldown", 240));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
