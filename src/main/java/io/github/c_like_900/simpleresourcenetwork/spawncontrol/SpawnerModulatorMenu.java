package io.github.c_like_900.simpleresourcenetwork.spawncontrol;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Configuration menu for the Pheromone Spawner Modulator (no inventory slots). */
public final class SpawnerModulatorMenu extends AbstractContainerMenu {
    public static final int WIDTH = 332;
    public static final int HEIGHT = 232;

    private final ContainerLevelAccess access;
    private final BlockPos pos;
    private final @Nullable SpawnerModulatorBlockEntity serverBe;
    private final @Nullable ServerPlayer serverViewer;

    private SpawnControlMath.ModulatorConfig config;
    private boolean spawnerAttached;
    private String mobName;
    private boolean active;
    private boolean networkActive;
    private int cooldownTicks;
    private int cycleTicks;
    private String warningText;
    private int serial;
    private int syncTicker;

    public SpawnerModulatorMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(SpawnControlFeature.MODULATOR_MENU.get(), containerId);
        this.pos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(inv.player.level(), this.pos);
        this.serverBe = null;
        this.serverViewer = null;
        this.config = SpawnControlMath.ModulatorConfig.read(buf);
        this.spawnerAttached = buf.readBoolean();
        this.mobName = buf.readUtf(SpawnControlFeature.ModulatorStatePayload.MAX_STR);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
        this.cooldownTicks = buf.readVarInt();
        this.cycleTicks = buf.readVarInt();
        this.warningText = buf.readUtf(SpawnControlFeature.ModulatorStatePayload.MAX_STR);
    }

    public SpawnerModulatorMenu(int containerId, Inventory inv, SpawnerModulatorBlockEntity be) {
        super(SpawnControlFeature.MODULATOR_MENU.get(), containerId);
        this.pos = be.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(be.getLevel(), this.pos);
        this.serverBe = be;
        this.serverViewer = inv.player instanceof ServerPlayer sp ? sp : null;
        applyState(be.createStatePayload(containerId));
    }

    public BlockPos getPos() {
        return pos;
    }

    public SpawnControlMath.ModulatorConfig getConfig() {
        return config;
    }

    public boolean isSpawnerAttached() {
        return spawnerAttached;
    }

    public String getMobName() {
        return mobName;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public int getCycleTicks() {
        return cycleTicks;
    }

    public String getWarningText() {
        return warningText;
    }

    public int getSerial() {
        return serial;
    }

    public void receive(SpawnControlFeature.ModulatorStatePayload p) {
        if (p != null && p.pos().equals(pos)) {
            applyState(p);
            serial++;
        }
    }

    private void applyState(SpawnControlFeature.ModulatorStatePayload p) {
        this.config = p.config();
        this.spawnerAttached = p.spawnerAttached();
        this.mobName = p.mobName() == null ? "" : p.mobName();
        this.active = p.active();
        this.networkActive = p.networkActive();
        this.cooldownTicks = p.cooldownTicks();
        this.cycleTicks = Math.max(1, p.cycleTicks());
        this.warningText = p.warningText() == null ? "" : p.warningText();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (serverBe != null && serverViewer != null && serverViewer.connection != null && ++syncTicker % 10 == 0) {
            var latest = serverBe.createStatePayload(containerId);
            applyState(latest);
            PacketDistributor.sendToPlayer(serverViewer, latest);
        }
    }

    public void applyConfigFromClient(SpawnControlFeature.ModulatorConfigPayload payload, ServerPlayer player) {
        if (!payload.pos().equals(pos) || !stillValid(player)) {
            return;
        }
        if (player.level().isLoaded(pos)
                && player.level().getBlockEntity(pos) instanceof SpawnerModulatorBlockEntity be) {
            be.applyConfig(payload.config());
            var updated = be.createStatePayload(containerId);
            applyState(updated);
            if (player.connection != null) {
                PacketDistributor.sendToPlayer(player, updated);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(access, player, SpawnControlFeature.MODULATOR_BLOCK.get());
    }
}
