package io.github.c_like_900.simpleresourcenetwork.quarry;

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

/** Container menu for the Clean Spatial Quarry ({@code spatial_quarry}). */
public final class SpatialQuarryMenu extends AbstractContainerMenu {
    public static final int WIDTH = 276;
    public static final int HEIGHT = 276;
    public static final int INV_X = 57;
    public static final int INV_Y = 192;

    private final @Nullable SpatialQuarryBlockEntity blockEntity;
    private final @Nullable Player owner;
    private final BlockPos pos;

    private SpatialQuarryMath.QuarryConfig config;
    private ItemStack filterTemplate;
    private boolean running;
    private boolean connected;
    private int scanY;
    private long minedCount;
    private int energyTax;
    private String connectionLabel;
    private String statusText;
    private int syncTicks;

    public SpatialQuarryMenu(int containerId, Inventory inv, SpatialQuarryBlockEntity be) {
        super(QuarryFeature.MENU.get(), containerId);
        this.blockEntity = be;
        this.owner = inv.player;
        this.pos = be.getBlockPos();
        var conn = be.resolveConnection();
        this.config = be.getConfig();
        this.filterTemplate = be.getFilterTemplate().copy();
        this.running = be.isRunning();
        this.connected = conn.ok();
        this.scanY = be.getCurrentScanY();
        this.minedCount = be.getMinedCount();
        this.energyTax = conn.energyTaxMultiplier();
        this.connectionLabel = conn.label();
        this.statusText = be.getStatusText();
        addPlayerSlots(inv);
    }

    public SpatialQuarryMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(QuarryFeature.MENU.get(), containerId);
        this.blockEntity = null;
        this.owner = null;
        this.pos = buf.readBlockPos();
        this.config = SpatialQuarryMath.QuarryConfig.read(buf);
        this.filterTemplate = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        this.running = buf.readBoolean();
        this.connected = buf.readBoolean();
        this.scanY = buf.readVarInt();
        this.minedCount = buf.readVarLong();
        this.energyTax = buf.readVarInt();
        this.connectionLabel = buf.readUtf(QuarryFeature.MAX_STR);
        this.statusText = buf.readUtf(QuarryFeature.MAX_STR);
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

    public SpatialQuarryMath.QuarryConfig getConfig() {
        return config;
    }

    public ItemStack getFilterTemplate() {
        return filterTemplate;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isConnected() {
        return connected;
    }

    public int getScanY() {
        return scanY;
    }

    public long getMinedCount() {
        return minedCount;
    }

    public int getEnergyTax() {
        return Math.max(1, energyTax);
    }

    public String getConnectionLabel() {
        return connectionLabel;
    }

    public String getStatusText() {
        return statusText;
    }

    public void handleConfigUpdate(SpatialQuarryMath.QuarryConfig next) {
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

    public void handleAction(int action) {
        if (blockEntity == null || blockEntity.isRemoved()) {
            return;
        }
        if (action == QuarryFeature.ACTION_TOGGLE_RUN) {
            blockEntity.toggleRunning();
        } else if (action == QuarryFeature.ACTION_RESET) {
            blockEntity.resetScan();
        }
        pushState();
    }

    public void applyState(QuarryFeature.QuarryStatePayload p) {
        this.config = p.config();
        this.filterTemplate = p.filter().copy();
        this.running = p.running();
        this.connected = p.connected();
        this.scanY = p.scanY();
        this.minedCount = p.minedCount();
        this.energyTax = p.energyTax();
        this.connectionLabel = p.connectionLabel();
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
