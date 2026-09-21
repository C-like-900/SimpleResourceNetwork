package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncActiveJobsPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Menu for the Autocraft Terminal (Монитор автокрафта).
 * Displays active and queued crafting jobs across the network and allows canceling them.
 */
public class AutocraftTerminalMenu extends AbstractContainerMenu {
    private final AutocraftTerminalBlockEntity blockEntity;
    private final Player player;
    private List<ActiveCraftRecord> clientActiveJobs = new ArrayList<>();
    private List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> clientResources = new ArrayList<>();
    private int syncTicks = 0;
    private final boolean isWireless;
    private final boolean isUniversal;

    // Client constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (AutocraftTerminalBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                extraData.readableBytes() > 0 && extraData.readBoolean(),
                extraData.readableBytes() > 0 && extraData.readBoolean());
    }

    // Server constructor (Block)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, false, false);
    }

    // Server constructor (Wireless / Universal)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity, boolean isWireless, boolean isUniversal) {
        super(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;
        this.isWireless = isWireless;
        this.isUniversal = isUniversal;

        // Player Inventory (3 rows x 9 columns) horizontally centered at startX = 74 (imageWidth = 310)
        int startX = 74;
        int startY = 153;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, startX + col * 18, startY + row * 18));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 211
        int hotbarY = 211;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * 18, hotbarY));
        }

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    public AutocraftTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public void setClientData(List<ActiveCraftRecord> jobs, List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> resources) {
        this.clientActiveJobs = jobs;
        this.clientResources = resources;
    }

    public void setClientActiveJobs(List<ActiveCraftRecord> jobs) {
        this.clientActiveJobs = jobs;
    }

    public List<ActiveCraftRecord> getActiveJobs() {
        if (this.player.level().isClientSide()) {
            return clientActiveJobs;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork().getActiveCraftJobs();
        }
        return Collections.emptyList();
    }

    public List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> getResourcesForJob(int jobId) {
        if (this.player.level().isClientSide()) {
            List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> list = new ArrayList<>();
            for (var rec : clientResources) {
                if (rec.jobId() == jobId) {
                    list.add(rec);
                }
            }
            return list;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            var job = blockEntity.getNetwork().getActiveJobsMap().get(jobId);
            if (job != null) {
                return job.getTakenResourceRecords();
            }
        }
        return Collections.emptyList();
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!this.player.level().isClientSide() && this.player instanceof ServerPlayer serverPlayer) {
            syncTicks++;
            if (syncTicks >= 4 || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(ServerPlayer serverPlayer) {
        if (this.blockEntity != null && this.blockEntity.getNetwork() != null) {
            List<ActiveCraftRecord> jobs = this.blockEntity.getNetwork().getActiveCraftJobs();
            List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> resources = this.blockEntity.getNetwork().getAllTakenResources();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncActiveJobsPayload(jobs, resources));
        }
    }

    public void handleCancelCraft(int jobId, BlockPos crafterPos, ServerPlayer serverPlayer) {
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            if (jobId == -1) {
                blockEntity.getNetwork().cancelAllJobs();
            } else if (jobId > 0) {
                blockEntity.getNetwork().cancelJob(jobId);
            } else {
                blockEntity.getNetwork().cancelCraft(crafterPos);
            }
            syncToPlayer(serverPlayer);
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            boolean started = blockEntity.getNetwork().requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            if (index < 27) {
                if (!this.moveItemStackTo(stackInSlot, 27, 36, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stackInSlot, 0, 27, false)) {
                return ItemStack.EMPTY;
            }
            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && !blockEntity.isRemoved();
    }

    public boolean isWireless() {
        return isWireless;
    }

    public boolean isUniversal() {
        return isUniversal;
    }
}
