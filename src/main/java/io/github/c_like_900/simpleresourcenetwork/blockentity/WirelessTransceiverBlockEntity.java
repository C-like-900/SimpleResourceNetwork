package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Block Entity for Wireless & Dimensional Network Transceivers.
 * Directly links to another transceiver using the Network Linker tool.
 * Tier 1 (Wireless): Range <= 16 blocks in same dimension.
 * Tier 2 (Dimensional): Infinite range and cross-dimensional.
 */
public class WirelessTransceiverBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {

    private ResourceNetwork network;
    @Nullable private ResourceKey<Level> targetDim;
    @Nullable private BlockPos targetPos;
    @Nullable private ResourceKey<Level> incomingDim;
    @Nullable private BlockPos incomingPos;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> getConnectionStatus();
                case 1 -> getDistance();
                case 2 -> getEnergyDrain();
                case 3 -> targetPos != null ? targetPos.getX() : 0;
                case 4 -> targetPos != null ? targetPos.getY() : 0;
                case 5 -> targetPos != null ? targetPos.getZ() : 0;
                case 6 -> isDimensional() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 7;
        }
    };

    public WirelessTransceiverBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.WIRELESS_TRANSCEIVER.get(), pos, state);
    }

    public WirelessTransceiverBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public boolean isDimensional() {
        return false;
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }

    @Override
    public BlockPos getBlockPos() {
        return this.worldPosition;
    }

    @Nullable
    @Override
    public ResourceNetwork getNetwork() {
        return network;
    }

    @Override
    public void setNetwork(@Nullable ResourceNetwork network) {
        this.network = network;
    }

    public void linkTo(ResourceKey<Level> dim, BlockPos pos) {
        this.targetDim = dim;
        this.targetPos = pos;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    public void unlink() {
        this.targetDim = null;
        this.targetPos = null;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            NetworkGraph.findControllerAndRebuild(level, worldPosition);
        }
    }

    public void setIncomingLink(ResourceKey<Level> dim, BlockPos pos) {
        this.incomingDim = dim;
        this.incomingPos = pos;
    }

    @Nullable
    public ResourceKey<Level> getIncomingDim() {
        return incomingDim;
    }

    @Nullable
    public BlockPos getIncomingPos() {
        return incomingPos;
    }

    @Nullable
    public BlockPos getTargetPos() {
        return targetPos;
    }

    @Nullable
    public ResourceKey<Level> getTargetDim() {
        return targetDim;
    }

    public String getTargetDimension() {
        return targetDim != null ? targetDim.identifier().toString() : "";
    }

    @Nullable
    public WirelessTarget resolveTarget(MinecraftServer server) {
        if (level == null || targetPos == null || targetDim == null) return null;

        boolean sameDim = level.dimension().equals(targetDim);
        if (!sameDim && !isDimensional()) {
            return null; // Tier 1 cannot cross dimensions
        }

        if (!isDimensional() && worldPosition.distSqr(targetPos) > 16.0 * 16.0) {
            return null; // Tier 1 cannot exceed 16 blocks
        }

        Level targetLevel = sameDim ? level : (server != null ? server.getLevel(targetDim) : null);
        if (targetLevel == null) return null;

        return new WirelessTarget(targetLevel, targetPos, sameDim);
    }

    public int getDistance() {
        if (targetPos == null) return -1;
        if (level != null && targetDim != null && !level.dimension().equals(targetDim)) {
            return -1; // Different dimension
        }
        return (int) Math.round(Math.sqrt(worldPosition.distSqr(targetPos)));
    }

    /**
     * Returns the FE/t energy drain of this wireless link.
     */
    public int getEnergyDrain() {
        if (!isLinkedAndActive()) return 0;
        if (isDimensional()) {
            return 1000; // High fixed drain for dimensional links
        }
        int dist = getDistance();
        if (dist < 0) return 0;
        return 50 + (dist / 2); // Base 50 FE/t + 1 FE/t per 2 blocks
    }

    /**
     * 0: Not linked
     * 1: Connected and operational
     * 2: Dimension mismatch
     * 3: Out of range (> 16 blocks for Tier 1)
     * 4: Target chunk unloaded or target block missing
     */
    public int getConnectionStatus() {
        if (targetPos == null || targetDim == null) return 0;

        if (level != null && !level.dimension().equals(targetDim)) {
            if (!isDimensional()) {
                return 2; // Dimension mismatch
            }
        }

        if (!isDimensional() && getDistance() > 16) {
            return 3; // Out of range
        }

        if (level == null) return 0;
        MinecraftServer server = level.getServer();
        WirelessTarget resolved = resolveTarget(server);
        if (resolved == null) return isDimensional() ? 4 : 2;

        if (!resolved.level().isLoaded(resolved.pos())) {
            return 4;
        }

        BlockEntity targetBe = resolved.level().getBlockEntity(resolved.pos());
        if (targetBe instanceof WirelessTransceiverBlockEntity) {
            return 1; // Connected
        }
        return 4;
    }

    public boolean isLinkedAndActive() {
        if (level == null) return false;
        if (level.isClientSide()) {
            return targetPos != null && (isDimensional() || (targetDim != null && targetDim.equals(level.dimension()) && worldPosition.distSqr(targetPos) <= 16.0 * 16.0));
        }
        WirelessTarget target = resolveTarget(level.getServer());
        if (target == null) return false;
        if (!target.level().isLoaded(target.pos())) return false;
        BlockEntity targetBe = target.level().getBlockEntity(target.pos());
        return targetBe instanceof WirelessTransceiverBlockEntity;
    }

    @Override
    public Component getDisplayName() {
        return isDimensional()
                ? Component.translatable("block.simple_resource_network.dimensional_transceiver")
                : Component.translatable("block.simple_resource_network.wireless_transceiver");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WirelessTransceiverMenu(containerId, playerInventory, this, dataAccess);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (targetDim != null && targetPos != null) {
            output.putString("TargetDim", targetDim.identifier().toString());
            output.putInt("TargetX", targetPos.getX());
            output.putInt("TargetY", targetPos.getY());
            output.putInt("TargetZ", targetPos.getZ());
        }
        if (incomingDim != null && incomingPos != null) {
            output.putString("IncomingDim", incomingDim.identifier().toString());
            output.putInt("IncomingX", incomingPos.getX());
            output.putInt("IncomingY", incomingPos.getY());
            output.putInt("IncomingZ", incomingPos.getZ());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String tDim = input.getStringOr("TargetDim", "");
        if (!tDim.isEmpty()) {
            Identifier loc = Identifier.tryParse(tDim);
            if (loc != null) {
                targetDim = ResourceKey.create(Registries.DIMENSION, loc);
                targetPos = new BlockPos(input.getIntOr("TargetX", 0), input.getIntOr("TargetY", 0), input.getIntOr("TargetZ", 0));
            }
        } else {
            targetDim = null;
            targetPos = null;
        }
        String inDim = input.getStringOr("IncomingDim", "");
        if (!inDim.isEmpty()) {
            Identifier loc = Identifier.tryParse(inDim);
            if (loc != null) {
                incomingDim = ResourceKey.create(Registries.DIMENSION, loc);
                incomingPos = new BlockPos(input.getIntOr("IncomingX", 0), input.getIntOr("IncomingY", 0), input.getIntOr("IncomingZ", 0));
            }
        } else {
            incomingDim = null;
            incomingPos = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
