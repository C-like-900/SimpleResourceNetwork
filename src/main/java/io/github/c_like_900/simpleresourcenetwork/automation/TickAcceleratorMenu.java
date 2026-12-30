package io.github.c_like_900.simpleresourcenetwork.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Container menu for the Tick Accelerator ({@code tick_accelerator}). */
public final class TickAcceleratorMenu extends AbstractContainerMenu {
    public static final int WIDTH = 248;
    public static final int HEIGHT = 148;

    private final @Nullable TickAcceleratorBlockEntity blockEntity;
    private final @Nullable Player owner;
    private final BlockPos pos;

    private AutomationMath.TickAcceleratorConfig config;
    private boolean active;
    private boolean networkActive;
    private String targetLabel;
    private String statusText;
    private int syncTicks;

    public TickAcceleratorMenu(int containerId, Inventory inv, TickAcceleratorBlockEntity be) {
        super(AutomationFeature.TICK_ACCELERATOR_MENU.get(), containerId);
        this.blockEntity = be;
        this.owner = inv.player;
        this.pos = be.getBlockPos();
        this.config = be.getConfig();
        this.active = be.isActive();
        this.networkActive = be.isNetworkActive();
        this.targetLabel = be.getTargetLabel();
        this.statusText = be.getStatusText();
    }

    public TickAcceleratorMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(AutomationFeature.TICK_ACCELERATOR_MENU.get(), containerId);
        this.blockEntity = null;
        this.owner = null;
        this.pos = buf.readBlockPos();
        this.config = AutomationMath.TickAcceleratorConfig.read(buf);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
        this.targetLabel = buf.readUtf(AutomationFeature.MAX_STR);
        this.statusText = buf.readUtf(AutomationFeature.MAX_STR);
    }

    public BlockPos getPos() {
        return pos;
    }

    public AutomationMath.TickAcceleratorConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public String getTargetLabel() {
        return targetLabel;
    }

    public String getStatusText() {
        return statusText;
    }

    public void handleConfigUpdate(AutomationMath.TickAcceleratorConfig next) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return;
        }
        blockEntity.applyConfig(next);
        this.config = blockEntity.getConfig();
        pushState();
    }

    public void applyState(AutomationFeature.AcceleratorStatePayload p) {
        this.config = p.config();
        this.active = p.active();
        this.networkActive = p.networkActive();
        this.targetLabel = p.targetLabel();
        this.statusText = p.statusText();
    }

    private void pushState() {
        if (blockEntity != null && owner instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, blockEntity.createStatePayload(containerId));
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null && !blockEntity.isRemoved()) {
            syncTicks++;
            if (syncTicks >= 10) {
                syncTicks = 0;
                pushState();
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (blockEntity == null) {
            return true;
        }
        return !blockEntity.isRemoved()
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }
}
