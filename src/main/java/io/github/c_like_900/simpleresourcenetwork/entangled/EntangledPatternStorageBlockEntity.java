package io.github.c_like_900.simpleresourcenetwork.entangled;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannelSource;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEndpoint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One ordinary network planner/reservation owner, with many ordered green output attachments. */
public final class EntangledPatternStorageBlockEntity extends CrafterBlockEntity implements RelayChannelSource {
    public static final int PATTERN_SLOTS = 108;
    private static final int RESCAN_INTERVAL = 20;
    private List<ProviderAddress> providerOrder = List.of();
    // Retired numbers stay bound to their old positions until a deliberate reorder rebinds them.
    private List<ProviderAddress> providerTargets = List.of();
    private Map<ProviderAddress, ProcessingEndpoint> discovered = Map.of();
    private List<ProviderAddress> clientConnected = List.of();
    private long nextScan;

    public EntangledPatternStorageBlockEntity(BlockPos pos, BlockState state) {
        super(EntangledFeature.STORAGE_ENTITY.get(), pos, state, PATTERN_SLOTS);
    }

    @Override
    public int getActivePatternSlots() {
        return PATTERN_SLOTS;
    }

    @Override
    public RelayChannel relayChannel() {
        return RelayChannel.ENTANGLED;
    }

    @Override
    public Direction relayOutputDirection() {
        return getBlockState().getValue(CrafterBlock.FACING);
    }

    @Override
    public boolean canConnectOnSide(Direction side) {
        return side != relayOutputDirection();
    }

    @Override
    public List<ReferencedPatternRecord> getReferencedPatternRecords() {
        return List.of();
    }

    @Override
    public List<PatternData> getReferencedPatterns() {
        return List.of();
    }

    @Override
    protected boolean usesDistributedProcessing() {
        return true;
    }

    @Override
    protected List<ProcessingEndpoint> getProcessingEndpoints() {
        return orderedEndpoints();
    }

    public List<ProcessingEndpoint> orderedEndpoints() {
        if (!(level instanceof ServerLevel server)) {
            return List.of();
        }
        if (server.getGameTime() >= nextScan) {
            refreshProviders();
        }
        var ordered = new ArrayList<ProcessingEndpoint>();
        for (int orderIndex = 0; orderIndex < providerOrder.size(); orderIndex++) {
            ProviderAddress address = providerOrder.get(orderIndex);
            ProcessingEndpoint endpoint = discovered.get(address);
            // Revalidate immediately: a cached scan must never load a chunk or route to a removed attachment.
            if (endpoint == null || !endpoint.level().isLoaded(endpoint.providerPos())) {
                continue;
            }
            Direction facing =
                    EntangledTopology.providerFacing(endpoint.level().getBlockEntity(endpoint.providerPos()));
            if (facing == null) {
                continue;
            }
            BlockPos target = endpoint.providerPos().relative(facing);
            if (endpoint.level().isLoaded(target)) {
                int targetId = providerTargets.indexOf(address);
                ordered.add(
                        new ProcessingEndpoint(
                                endpoint.level(),
                                endpoint.providerPos(),
                                target,
                                facing.getOpposite(),
                                targetId >= 0 ? targetId : ProviderOrder.MAX_PROVIDERS + orderIndex));
            }
        }
        return List.copyOf(ordered);
    }

    public List<ProviderAddress> providerRows() {
        return providerOrder;
    }

    /** Zero denotes an automatic-only endpoint until the user deliberately rebinds a full target registry. */
    public int providerTargetNumber(ProviderAddress address) {
        return providerTargets.indexOf(address) + 1;
    }

    public boolean isProviderConnected(ProviderAddress address) {
        return level != null && level.isClientSide()
                ? clientConnected.contains(address)
                : discovered.containsKey(address);
    }

    public boolean moveProvider(int index, int delta) {
        List<ProviderAddress> moved = ProviderOrder.move(providerOrder, index, delta);
        if (moved.equals(providerOrder)) {
            return false;
        }
        providerOrder = moved;
        providerTargets = moved;
        syncProviders();
        return true;
    }

    public void refreshProviders() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        var scanned = EntangledTopology.scan(server, worldPosition, relayOutputDirection());
        var retained = providerOrder.stream().filter(address -> !confirmedRemoved(server, address)).toList();
        var order = ProviderOrder.reconcile(retained, List.copyOf(scanned.keySet()));
        var targets = ProviderOrder.reconcile(providerTargets, order);
        boolean changed =
                !order.equals(providerOrder)
                        || !targets.equals(providerTargets)
                        || !scanned.keySet().equals(discovered.keySet());
        discovered = scanned;
        providerOrder = order;
        providerTargets = targets;
        nextScan = server.getGameTime() + RESCAN_INTERVAL;
        if (changed) {
            syncProviders();
        }
    }

    private static boolean confirmedRemoved(ServerLevel source, ProviderAddress address) {
        ServerLevel world = source.getServer().getLevel(address.dimension());
        return world != null
                && world.isLoaded(address.pos())
                && EntangledTopology.providerFacing(world.getBlockEntity(address.pos())) == null;
    }

    private void syncProviders() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void serverTick() {
        if (level != null && level.getGameTime() >= nextScan) {
            refreshProviders();
        }
        super.serverTick();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.simple_resource_network.entangled_pattern_storage");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new EntangledPatternStorageMenu(id, inventory, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("EntangledProviderOrder", ProviderAddress.LIST_CODEC, providerOrder);
        output.store("EntangledProviderTargets", ProviderAddress.LIST_CODEC, providerTargets);
        output.store("EntangledConnected", ProviderAddress.LIST_CODEC, List.copyOf(discovered.keySet()));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        providerOrder =
                ProviderOrder.reconcile(
                        input.read("EntangledProviderOrder", ProviderAddress.LIST_CODEC).orElse(List.of()), List.of());
        providerTargets =
                ProviderOrder.reconcile(
                        input.read("EntangledProviderTargets", ProviderAddress.LIST_CODEC).orElse(providerOrder),
                        providerOrder);
        clientConnected = input.read("EntangledConnected", ProviderAddress.LIST_CODEC).orElse(List.of());
        discovered = Map.of();
        nextScan = 0;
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
