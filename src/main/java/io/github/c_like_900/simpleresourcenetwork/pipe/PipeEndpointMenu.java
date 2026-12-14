package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Server-authoritative container menu for configuring a single face of any LogisticPipeBlockEntity. */
public final class PipeEndpointMenu extends AbstractContainerMenu {
    public static final int WIDTH = 228;
    public static final int HEIGHT = 244;
    public static final int PLAYER_X = 33;
    public static final int PLAYER_Y = 162;
    public static final int HOTBAR_Y = 220;
    public static final int SLOT_SPACING = 18;

    private final @Nullable LogisticPipeBlockEntity blockEntity;
    private final Player owner;
    private final Direction face;

    private PipeType clientPipeType = PipeType.ITEM;
    private int clientSupportedMask;
    private boolean clientSyncedActive;
    private int clientSpeedLevel;
    private int clientThroughputLevel;
    private boolean clientPullUnlocked;
    private boolean clientSmartUnlocked;
    private int clientBranchDrain;
    private final PipeChannelConfig[] clientConfigs = new PipeChannelConfig[PipeChannel.COUNT];
    private List<PipeEndpointSnapshotPayload.FilterOption> clientNetworkFilters = List.of();
    private int lastSyncedRevision = -1;

    public PipeEndpointMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                resolvePipe(inventory, extra.readBlockPos()),
                Direction.values()[Math.clamp(extra.readByte(), 0, Direction.values().length - 1)]);
    }

    private static @Nullable LogisticPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        return inventory.player.level().getBlockEntity(pos) instanceof LogisticPipeBlockEntity pipe ? pipe : null;
    }

    public PipeEndpointMenu(int id, Inventory inventory, @Nullable LogisticPipeBlockEntity pipe, Direction face) {
        super(PipeFeature.ENDPOINT_MENU.get(), id);
        this.owner = inventory.player;
        this.blockEntity = pipe;
        this.face = face == null ? Direction.NORTH : face;
        Arrays.fill(clientConfigs, PipeChannelConfig.DEFAULT);
        if (pipe != null) {
            applySnapshot(buildSnapshot());
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(
                        new Slot(
                                inventory,
                                col + row * 9 + 9,
                                PLAYER_X + col * SLOT_SPACING,
                                PLAYER_Y + row * SLOT_SPACING));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, PLAYER_X + col * SLOT_SPACING, HOTBAR_Y));
        }
    }

    public @Nullable LogisticPipeBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public Direction getFace() {
        return face;
    }

    public PipeType getPipeType() {
        return blockEntity != null && !owner.level().isClientSide() ? blockEntity.getPipeType() : clientPipeType;
    }

    public int getSupportedChannelMask() {
        return clientSupportedMask;
    }

    public boolean isSyncedActive() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.hasActiveNetworkSync()
                : clientSyncedActive;
    }

    public int getSpeedLevel() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getEffectiveSpeedLevel()
                : clientSpeedLevel;
    }

    public int getThroughputLevel() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.getEffectiveThroughputLevel()
                : clientThroughputLevel;
    }

    public boolean isPullUnlocked() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.isPullModeUnlocked()
                : clientPullUnlocked;
    }

    public boolean isSmartUnlocked() {
        return blockEntity != null && !owner.level().isClientSide()
                ? blockEntity.isSmartLogisticsUnlocked()
                : clientSmartUnlocked;
    }

    public int getBranchDrainPerTick() {
        return clientBranchDrain;
    }

    public PipeChannelConfig getChannelConfig(PipeChannel channel) {
        if (blockEntity != null && !owner.level().isClientSide()) {
            return blockEntity.getChannelConfig(face, channel);
        }
        return clientConfigs[channel.ordinal()];
    }

    public List<PipeEndpointSnapshotPayload.FilterOption> getNetworkFilters() {
        return clientNetworkFilters;
    }

    public String getNetworkFilterLabel(String id) {
        if (id == null || id.isEmpty()) {
            return "Нет";
        }
        for (var opt : clientNetworkFilters) {
            if (opt.id().equals(id)) {
                return opt.name();
            }
        }
        return "Фильтр";
    }

    public void applySnapshot(PipeEndpointSnapshotPayload snapshot) {
        if (snapshot.containerId() != containerId) {
            return;
        }
        clientPipeType = PipeType.byOrdinal(snapshot.pipeTypeOrdinal());
        clientSupportedMask = snapshot.supportedChannelMask();
        clientSyncedActive = snapshot.syncedActive();
        clientSpeedLevel = snapshot.speedLevel();
        clientThroughputLevel = snapshot.throughputLevel();
        clientPullUnlocked = snapshot.pullUnlocked();
        clientSmartUnlocked = snapshot.smartUnlocked();
        clientBranchDrain = snapshot.branchDrainPerTick();
        Arrays.fill(clientConfigs, PipeChannelConfig.DEFAULT);
        for (int i = 0; i < Math.min(PipeChannel.COUNT, snapshot.configs().size()); i++) {
            clientConfigs[i] = snapshot.configs().get(i);
        }
        clientNetworkFilters = snapshot.networkFilters();
    }

    private PipeEndpointSnapshotPayload buildSnapshot() {
        PipeType type = blockEntity == null ? PipeType.ITEM : blockEntity.getPipeType();
        int supported =
                blockEntity != null && blockEntity.getLevel() != null
                        ? PipeResourceAdapter.supportedMask(
                                blockEntity.getLevel(),
                                blockEntity.getBlockPos().relative(face),
                                face.getOpposite(),
                                type)
                        : 0;
        boolean synced = blockEntity != null && blockEntity.hasActiveNetworkSync();
        int speed = blockEntity != null ? blockEntity.getEffectiveSpeedLevel() : 0;
        int throughput = blockEntity != null ? blockEntity.getEffectiveThroughputLevel() : 0;
        boolean pull = blockEntity != null && blockEntity.isPullModeUnlocked();
        boolean smart = blockEntity != null && blockEntity.isSmartLogisticsUnlocked();
        int drain = 0;
        if (synced && blockEntity != null && blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide()) {
            var branch =
                    PipeGraph.collectSyncBranch(blockEntity.getLevel(), blockEntity.getBlockPos(), new HashSet<>());
            drain =
                    PipeEnergyCalculator.branchDrain(
                            speed, throughput, pull ? 1 : 0, smart ? 1 : 0, branch.activeEndpoints());
        }
        List<PipeChannelConfig> list = new ArrayList<>(PipeChannel.COUNT);
        for (PipeChannel channel : PipeChannel.values()) {
            list.add(blockEntity == null ? PipeChannelConfig.DEFAULT : blockEntity.getChannelConfig(face, channel));
        }
        List<PipeEndpointSnapshotPayload.FilterOption> filterOptions = new ArrayList<>();
        if (blockEntity != null) {
            ControllerBlockEntity controller = blockEntity.getSyncedController();
            if (controller != null) {
                for (TerminalFilter tf : controller.getTerminalFilters()) {
                    filterOptions.add(new PipeEndpointSnapshotPayload.FilterOption(tf.id(), tf.name()));
                }
            }
        }
        return new PipeEndpointSnapshotPayload(
                containerId,
                type.ordinal(),
                face.ordinal(),
                supported,
                synced,
                speed,
                throughput,
                pull,
                smart,
                drain,
                List.copyOf(list),
                List.copyOf(filterOptions));
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null && owner instanceof ServerPlayer serverPlayer) {
            int rev = blockEntity.getRevision();
            if (rev != lastSyncedRevision) {
                lastSyncedRevision = rev;
                sendSnapshot(serverPlayer);
            }
        }
    }

    public void sendSnapshot(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, buildSnapshot());
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != owner) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        return blockEntity != null
                && blockEntity.canPlayerUse(player)
                && LogisticPipeBlock.isConfigurableEndpoint(
                        blockEntity.getLevel(), blockEntity.getBlockPos(), face, blockEntity.getPipeType());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public boolean handleUpdate(ServerPlayer player, PipeEndpointUpdatePayload payload) {
        if (player != owner
                || player.containerMenu != this
                || !stillValid(player)
                || blockEntity == null
                || player.level().getServer() == null
                || !player.level().getServer().isSameThread()) {
            return false;
        }
        PipeChannel channel = PipeChannel.byOrdinal(payload.channelOrdinal());
        if (!blockEntity.getPipeType().supports(channel)) {
            return false;
        }
        PipeChannelConfig current = blockEntity.getChannelConfig(face, channel);
        boolean pullUnlocked = blockEntity.isPullModeUnlocked();
        boolean smartUnlocked = blockEntity.isSmartLogisticsUnlocked();
        PipeChannelConfig updated = current;

        switch (payload.action()) {
            case PipeEndpointUpdatePayload.ACTION_CYCLE_MODE ->
                    updated = current.withMode(current.mode().next(pullUnlocked));
            case PipeEndpointUpdatePayload.ACTION_CYCLE_ROUTING ->
                    updated = current.withRouting(current.routing().next());
            case PipeEndpointUpdatePayload.ACTION_CYCLE_REDSTONE ->
                    updated = current.withRedstone(current.redstone().next());
            case PipeEndpointUpdatePayload.ACTION_DELTA_PRIORITY -> {
                if (!smartUnlocked) {
                    return false;
                }
                int delta = Math.clamp(payload.argument(), -5, 5);
                updated = current.withPriority(current.priority() + delta);
            }
            case PipeEndpointUpdatePayload.ACTION_TOGGLE_BLACKLIST ->
                    updated = current.withBlacklist(!current.blacklist());
            case PipeEndpointUpdatePayload.ACTION_TOGGLE_MATCH_COMPONENTS -> {
                if (channel == PipeChannel.ITEM) {
                    updated = current.withMatchComponents(!current.matchComponents());
                }
            }
            case PipeEndpointUpdatePayload.ACTION_CLICK_FILTER_SLOT -> {
                int slot = payload.argument();
                if (slot < 0 || slot >= PipeChannelConfig.FILTER_SLOTS) {
                    return false;
                }
                ItemStack carried = getCarried();
                if (channel == PipeChannel.ITEM) {
                    ItemStack sample = !carried.isEmpty() ? carried : payload.ghostStack();
                    updated = current.withItemFilterSlot(slot, sample.isEmpty() ? ItemStack.EMPTY : sample);
                } else if (channel == PipeChannel.FLUID) {
                    String fluidId = resolveCarriedFluidId(player, payload.resourceId());
                    updated = current.withResourceFilterSlot(slot, fluidId);
                } else if (channel == PipeChannel.GAS) {
                    String gasId = resolveCarriedGasId(carried, payload.resourceId());
                    updated = current.withResourceFilterSlot(slot, gasId);
                }
            }
            case PipeEndpointUpdatePayload.ACTION_CYCLE_NETWORK_FILTER -> {
                if (channel != PipeChannel.ITEM || !smartUnlocked) {
                    return false;
                }
                ControllerBlockEntity controller = blockEntity.getSyncedController();
                List<TerminalFilter> filters = controller == null ? List.of() : controller.getTerminalFilters();
                if (filters.isEmpty()) {
                    updated = current.withNetworkFilterId("");
                } else {
                    int currentIdx = -1;
                    for (int i = 0; i < filters.size(); i++) {
                        if (filters.get(i).id().equals(current.networkFilterId())) {
                            currentIdx = i;
                            break;
                        }
                    }
                    String nextId = currentIdx + 1 < filters.size() ? filters.get(currentIdx + 1).id() : "";
                    updated = current.withNetworkFilterId(nextId);
                }
            }
            case PipeEndpointUpdatePayload.ACTION_CLEAR_FILTER -> {
                PipeChannelConfig cleared = current.withNetworkFilterId("");
                for (int i = 0; i < PipeChannelConfig.FILTER_SLOTS; i++) {
                    cleared = cleared.withItemFilterSlot(i, ItemStack.EMPTY).withResourceFilterSlot(i, "");
                }
                updated = cleared;
            }
            default -> {
                return false;
            }
        }

        blockEntity.setChannelConfig(face, channel, updated);
        lastSyncedRevision = blockEntity.getRevision();
        sendSnapshot(player);
        return true;
    }

    private String resolveCarriedFluidId(ServerPlayer player, String explicitId) {
        if (!getCarried().isEmpty()) {
            ItemAccess cursorAccess = ItemAccess.forPlayerCursor(player, this).oneByOne();
            ResourceHandler<FluidResource> handler = cursorAccess.getCapability(Capabilities.Fluid.ITEM);
            if (handler != null) {
                for (int i = 0, size = handler.size(); i < size; i++) {
                    FluidResource res = handler.getResource(i);
                    if (res != null && !res.isEmpty() && handler.getAmountAsLong(i) > 0L) {
                        Identifier key = BuiltInRegistries.FLUID.getKey(res.getFluid());
                        return key == null ? "" : key.toString();
                    }
                }
            }
            return "";
        }
        return explicitId != null && Identifier.tryParse(explicitId) != null ? explicitId : "";
    }

    private String resolveCarriedGasId(ItemStack carried, String explicitId) {
        if (!carried.isEmpty()) {
            ChemicalResource chem = MekanismChemicalBridge.getFirstContainedChemical(carried);
            if (chem != null && !chem.isEmpty()) {
                return chem.id().toString();
            }
            return "";
        }
        return explicitId != null && Identifier.tryParse(explicitId) != null ? explicitId : "";
    }
}
