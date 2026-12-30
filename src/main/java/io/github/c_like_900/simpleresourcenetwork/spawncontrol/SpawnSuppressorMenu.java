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

/** Configuration menu for the Spawn Suppressor (no inventory slots). */
public final class SpawnSuppressorMenu extends AbstractContainerMenu {
    public static final int WIDTH = 276;
    public static final int HEIGHT = 186;

    private final ContainerLevelAccess access;
    private final BlockPos pos;
    private final @Nullable SpawnSuppressorBlockEntity serverBe;
    private final @Nullable ServerPlayer serverViewer;

    private SpawnControlMath.SuppressorConfig config;
    private boolean active;
    private boolean networkActive;
    private int drainPerTick;
    private long blockedCount;
    private int serial;
    private int syncTicker;

    public SpawnSuppressorMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(SpawnControlFeature.SUPPRESSOR_MENU.get(), containerId);
        this.pos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(inv.player.level(), this.pos);
        this.serverBe = null;
        this.serverViewer = null;
        this.config = SpawnControlMath.SuppressorConfig.read(buf);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
        this.drainPerTick = buf.readVarInt();
        this.blockedCount = buf.readVarLong();
    }

    public SpawnSuppressorMenu(int containerId, Inventory inv, SpawnSuppressorBlockEntity be) {
        super(SpawnControlFeature.SUPPRESSOR_MENU.get(), containerId);
        this.pos = be.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(be.getLevel(), this.pos);
        this.serverBe = be;
        this.serverViewer = inv.player instanceof ServerPlayer sp ? sp : null;
        applyState(be.createStatePayload(containerId));
    }

    public BlockPos getPos() {
        return pos;
    }

    public SpawnControlMath.SuppressorConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public int getDrainPerTick() {
        return drainPerTick;
    }

    public long getBlockedCount() {
        return blockedCount;
    }

    public int getSerial() {
        return serial;
    }

    public void receive(SpawnControlFeature.SuppressorStatePayload payload) {
        if (payload != null && payload.pos().equals(pos)) {
            applyState(payload);
            serial++;
        }
    }

    private void applyState(SpawnControlFeature.SuppressorStatePayload p) {
        this.config = p.config();
        this.active = p.active();
        this.networkActive = p.networkActive();
        this.drainPerTick = p.drainPerTick();
        this.blockedCount = p.blockedCount();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (serverBe != null && serverViewer != null && serverViewer.connection != null && ++syncTicker % 15 == 0) {
            var latest = serverBe.createStatePayload(containerId);
            if (latest.active() != active
                    || latest.networkActive() != networkActive
                    || latest.blockedCount() != blockedCount) {
                applyState(latest);
                PacketDistributor.sendToPlayer(serverViewer, latest);
            }
        }
    }

    public void applyConfigFromClient(SpawnControlFeature.SuppressorConfigPayload payload, ServerPlayer player) {
        if (!payload.pos().equals(pos) || !stillValid(player)) {
            return;
        }
        if (player.level().isLoaded(pos)
                && player.level().getBlockEntity(pos) instanceof SpawnSuppressorBlockEntity be) {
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
        return AbstractContainerMenu.stillValid(access, player, SpawnControlFeature.SUPPRESSOR_BLOCK.get());
    }
}
