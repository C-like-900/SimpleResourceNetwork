package io.github.c_like_900.simpleresourcenetwork.automation;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/** Container menu for the Block Breaker ({@code block_breaker}) with player inventory for filter assignment. */
public final class BlockBreakerMenu extends AbstractContainerMenu {
    public static final int WIDTH = 264;
    public static final int HEIGHT = 250;
    public static final int INV_X = 51;
    public static final int INV_Y = 166;

    private final @Nullable BlockBreakerBlockEntity blockEntity;
    private final @Nullable Player owner;
    private final BlockPos pos;

    private AutomationMath.BreakerConfig config;
    private ItemStack filterTemplate;
    private boolean active;
    private boolean networkActive;
    private String statusText;
    private int syncTicks;

    public BlockBreakerMenu(int containerId, Inventory inv, BlockBreakerBlockEntity be) {
        super(AutomationFeature.BLOCK_BREAKER_MENU.get(), containerId);
        this.blockEntity = be;
        this.owner = inv.player;
        this.pos = be.getBlockPos();
        this.config = be.getConfig();
        this.filterTemplate = be.getFilterTemplate().copy();
        this.active = be.isActive();
        this.networkActive = be.isNetworkActive();
        this.statusText = be.getStatusText();
        addPlayerSlots(inv);
    }

    public BlockBreakerMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(AutomationFeature.BLOCK_BREAKER_MENU.get(), containerId);
        this.blockEntity = null;
        this.owner = null;
        this.pos = buf.readBlockPos();
        this.config = AutomationMath.BreakerConfig.read(buf);
        this.filterTemplate = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
        this.statusText = buf.readUtf(AutomationFeature.MAX_STR);
        addPlayerSlots(inv);
    }

    private void addPlayerSlots(Inventory inv) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    public BlockPos getPos() {
        return pos;
    }

    public AutomationMath.BreakerConfig getConfig() {
        return config;
    }

    public ItemStack getFilterTemplate() {
        return filterTemplate;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public String getStatusText() {
        return statusText;
    }

    public void handleConfigUpdate(AutomationMath.BreakerConfig next) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return;
        }
        blockEntity.applyConfig(next);
        this.config = blockEntity.getConfig();
        pushState();
    }

    public void handleFilterUpdate(ItemStack sample) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return;
        }
        blockEntity.setFilterTemplate(sample);
        this.filterTemplate = blockEntity.getFilterTemplate().copy();
        pushState();
    }

    public void applyState(AutomationFeature.BreakerStatePayload p) {
        this.config = p.config();
        this.filterTemplate = p.filter().copy();
        this.active = p.active();
        this.networkActive = p.networkActive();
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
