package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncActiveJobsPayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Menu for the Autocraft Terminal (Монитор автокрафта). Displays active and queued crafting jobs across the network and
 * allows canceling them.
 */
public class AutocraftTerminalMenu extends AbstractContainerMenu {
    private static final int JOB_SYNC_THRESHOLD_TICKS = 4;

    private final AutocraftTerminalBlockEntity blockEntity;
    private final Player player;
    private List<ActiveCraftRecord> clientActiveJobs = new ArrayList<>();
    private List<CraftResourceRecord> clientResources = new ArrayList<>();
    private int syncTicks = 0;
    private final boolean isWireless;
    private WirelessTerminalSession wirelessSession;
    private TerminalData clientTerminalData = TerminalData.LEGACY;

    private static AutocraftTerminalBlockEntity clientEntity(Inventory inventory, RegistryFriendlyByteBuf buf) {
        var entity = inventory.player.level().getBlockEntity(buf.readBlockPos());
        return entity instanceof AutocraftTerminalBlockEntity terminal ? terminal : null;
    }

    // Client constructor
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                clientEntity(playerInventory, extraData),
                extraData.readableBytes() > 0 && extraData.readBoolean());
        if (isWireless) {
            clientTerminalData = TerminalData.STREAM_CODEC.decode(extraData);
        }
    }

    // Server constructor (Block)
    public AutocraftTerminalMenu(int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, false);
    }

    // Server constructor (Wireless)
    public AutocraftTerminalMenu(
            int containerId, Inventory playerInventory, AutocraftTerminalBlockEntity blockEntity, boolean isWireless) {
        this(containerId, playerInventory, blockEntity, isWireless, null);
    }

    private AutocraftTerminalMenu(
            int containerId,
            Inventory playerInventory,
            AutocraftTerminalBlockEntity blockEntity,
            boolean isWireless,
            WirelessTerminalSession session) {
        super(ModMenuTypes.AUTOCRAFT_TERMINAL_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.player = playerInventory.player;
        this.isWireless = isWireless;
        this.wirelessSession =
                session != null
                        ? session
                        : isWireless && blockEntity != null && !player.level().isClientSide()
                                ? WirelessTerminalSession.capture(
                                        player, blockEntity.getLevel(), blockEntity.getBlockPos())
                                : null;

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    public AutocraftTerminalMenu(
            int containerId,
            Inventory inventory,
            BlockPos controllerPos,
            net.minecraft.server.level.ServerLevel level) {
        this(containerId, inventory, (AutocraftTerminalBlockEntity) null, true);
        this.wirelessSession = WirelessTerminalSession.capture(player, level, controllerPos);
        if (player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    public AutocraftTerminalMenu(
            int containerId,
            Inventory inventory,
            BlockPos pos,
            net.minecraft.server.level.ServerLevel level,
            WirelessTerminalSession session) {
        this(containerId, inventory, (AutocraftTerminalBlockEntity) null, true, session);
    }

    public ResourceNetwork getNetwork() {
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(2)
                    ? wirelessSession.network()
                    : null;
        }
        return blockEntity == null ? null : blockEntity.getNetwork();
    }

    public AutocraftTerminalBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public void setClientData(List<ActiveCraftRecord> jobs, List<CraftResourceRecord> resources) {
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

    public List<CraftResourceRecord> getResourcesForJob(int jobId) {
        if (this.player.level().isClientSide()) {
            List<CraftResourceRecord> list = new ArrayList<>();
            for (var resourceRecord : clientResources) {
                if (resourceRecord.jobId() == jobId) {
                    list.add(resourceRecord);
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
            if (syncTicks >= JOB_SYNC_THRESHOLD_TICKS || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(ServerPlayer serverPlayer) {
        if (getNetwork() != null) {
            List<ActiveCraftRecord> jobs = getNetwork().getActiveCraftJobs();
            List<CraftResourceRecord> resources = getNetwork().getAllTakenResources();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncActiveJobsPayload(containerId, jobs, resources));
        }
    }

    public void handleCancelCraft(int jobId, BlockPos crafterPos, ServerPlayer serverPlayer) {
        if (serverPlayer != player || serverPlayer.containerMenu != this || !stillValid(serverPlayer)) {
            return;
        }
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
        if (serverPlayer != player || serverPlayer.containerMenu != this || !stillValid(serverPlayer)) {
            return;
        }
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
        if (player != this.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player) && wirelessSession.canMode(2);
        }
        return blockEntity != null
                && !blockEntity.isRemoved()
                && blockEntity.getLevel() == player.level()
                && player.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(
                        net.minecraft.world.inventory.ContainerLevelAccess.create(
                                blockEntity.getLevel(), blockEntity.getBlockPos()),
                        player,
                        ModBlocks.AUTOCRAFT_TERMINAL.get());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return player.containerMenu == this
                && stillValid(player)
                && wirelessSession != null
                && wirelessSession.switchMode(player, id);
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return player.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null
                        ? isWireless ? TerminalData.FRESH : TerminalData.LEGACY
                        : wirelessSession.getTerminalData();
    }
}
