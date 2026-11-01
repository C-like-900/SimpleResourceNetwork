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
    private WirelessTerminalSession wirelessSession;
    private static AutocraftTerminalBlockEntity clientEntity(Inventory inventory, RegistryFriendlyByteBuf buf) {
        var entity=inventory.player.level().getBlockEntity(buf.readBlockPos());
        return entity instanceof AutocraftTerminalBlockEntity terminal ? terminal : null;
    }

    // Client constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                clientEntity(playerInventory,extraData),
                extraData.readableBytes() > 0 && extraData.readBoolean());
    }

    // Server constructor (Block)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, false);
    }

    // Server constructor (Wireless)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity, boolean isWireless) {
        super(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;
        this.isWireless = isWireless;
        this.wirelessSession=isWireless && blockEntity!=null && !player.level().isClientSide()
                ? WirelessTerminalSession.capture(player,blockEntity.getLevel(),blockEntity.getBlockPos()) : null;

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    public AutocraftTerminalMenu(int containerId, Inventory inventory, BlockPos controllerPos, net.minecraft.server.level.ServerLevel level) {
        this(containerId,inventory,(AutocraftTerminalBlockEntity)null,true);
        this.wirelessSession=WirelessTerminalSession.capture(player,level,controllerPos);
        if(player instanceof ServerPlayer serverPlayer) syncToPlayer(serverPlayer);
    }

    public AutocraftTerminalMenu(int containerId, Inventory inventory, BlockPos pos, net.minecraft.server.level.ServerLevel level, WirelessTerminalSession session) {
        this(containerId,inventory,pos,level);
        this.wirelessSession=session;
    }

    public io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork getNetwork() {
        if(isWireless) return wirelessSession!=null && wirelessSession.valid(player) ? wirelessSession.network() : null;
        return blockEntity==null ? null : blockEntity.getNetwork();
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
        if (getNetwork() != null) {
            return getNetwork().getActiveCraftJobs();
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
        if (getNetwork() != null) {
            var job = getNetwork().getActiveJobsMap().get(jobId);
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
        if (getNetwork() != null) {
            List<ActiveCraftRecord> jobs = getNetwork().getActiveCraftJobs();
            List<io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord> resources = getNetwork().getAllTakenResources();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncActiveJobsPayload(jobs, resources));
        }
    }

    public void handleCancelCraft(int jobId, BlockPos crafterPos, ServerPlayer serverPlayer) {
        if(serverPlayer!=player || !stillValid(serverPlayer)) return;
        if (getNetwork() != null) {
            if (jobId == -1) {
                getNetwork().cancelAllJobs();
            } else if (jobId > 0) {
                getNetwork().cancelJob(jobId);
            } else {
                getNetwork().cancelCraft(crafterPos);
            }
            syncToPlayer(serverPlayer);
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        if(serverPlayer!=player || !stillValid(serverPlayer)) return;
        if (getNetwork() != null) {
            boolean started = getNetwork().requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if(player!=this.player) return false;
        if(isWireless) return player.level().isClientSide() || wirelessSession!=null && wirelessSession.valid(player);
        return blockEntity!=null && !blockEntity.isRemoved() && stillValid(
                net.minecraft.world.inventory.ContainerLevelAccess.create(blockEntity.getLevel(),blockEntity.getBlockPos()),
                player,io.github.c_like_900.simpleresourcenetwork.init.ModBlocks.AUTOCRAFT_TERMINAL.get());
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        return wirelessSession!=null && wirelessSession.switchMode(player,id);
    }

    public boolean isWireless() {
        return isWireless;
    }
}
