package io.github.c_like_900.simpleresourcenetwork.blockentity;

import io.github.c_like_900.simpleresourcenetwork.init.ModBlockEntities;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkCardItem;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.menu.WirelessTransceiverMenu;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Block Entity for Wireless Network Transceiver.
 * Holds a Network Card bound to another transceiver, bridging the network wirelessly.
 */
public class WirelessTransceiverBlockEntity extends BlockEntity implements INetworkNode, MenuProvider {

    public record ResolvedTarget(Level level, BlockPos pos, boolean sameDim) {}

    protected final ItemStackHandler cardInventory = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof NetworkCardItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide()) {
                NetworkGraph.findControllerAndRebuild(level, worldPosition);
            }
        }
    };

    private ResourceNetwork network;
    private ResourceKey<Level> incomingDim;
    private BlockPos incomingPos;

    public final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> getConnectionStatus();
                case 1 -> getDistance();
                case 2 -> getEnergyDrain();
                case 3 -> getTargetPos() != null ? getTargetPos().getX() : 0;
                case 4 -> getTargetPos() != null ? getTargetPos().getY() : 0;
                case 5 -> getTargetPos() != null ? getTargetPos().getZ() : 0;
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

    public ItemStackHandler getCardInventory() {
        return cardInventory;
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

    public void setIncomingLink(ResourceKey<Level> dim, BlockPos pos) {
        this.incomingDim = dim;
        this.incomingPos = pos;
    }

    public ResourceKey<Level> getIncomingDim() {
        return incomingDim;
    }

    public BlockPos getIncomingPos() {
        return incomingPos;
    }

    public NetworkLinkData getLinkData() {
        ItemStack card = cardInventory.getStackInSlot(0);
        if (card.isEmpty()) return null;
        return card.get(ModDataComponents.NETWORK_LINK.get());
    }

    public BlockPos getTargetPos() {
        NetworkLinkData data = getLinkData();
        return data != null ? data.pos() : null;
    }

    public String getTargetDimension() {
        NetworkLinkData data = getLinkData();
        return data != null ? data.dimension() : "";
    }

    @Nullable
    public ResolvedTarget resolveTarget(MinecraftServer server) {
        if (level == null) return null;
        NetworkLinkData data = getLinkData();
        if (data == null) return null;

        Identifier dimLoc = Identifier.tryParse(data.dimension());
        if (dimLoc == null) return null;
        ResourceKey<Level> targetDimKey = ResourceKey.create(Registries.DIMENSION, dimLoc);

        boolean sameDim = level.dimension().equals(targetDimKey);
        if (!sameDim && !isDimensional()) {
            return null; // Tier 1 cannot cross dimensions
        }

        Level targetLevel = sameDim ? level : (server != null ? server.getLevel(targetDimKey) : null);
        if (targetLevel == null) return null;

        return new ResolvedTarget(targetLevel, data.pos(), sameDim);
    }

    public int getDistance() {
        NetworkLinkData data = getLinkData();
        if (data == null) return -1;
        if (level != null && !data.dimension().equals(level.dimension().identifier().toString())) {
            return -1; // Different dimension
        }
        return (int) Math.round(Math.sqrt(worldPosition.distSqr(data.pos())));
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
     * 0: No card / Not bound
     * 1: Connected and operational
     * 2: Dimension mismatch (requires Dimensional Transceiver)
     * 3: Target chunk unloaded or target block missing
     */
    public int getConnectionStatus() {
        ItemStack card = cardInventory.getStackInSlot(0);
        if (card.isEmpty()) return 0;
        NetworkLinkData data = card.get(ModDataComponents.NETWORK_LINK.get());
        if (data == null) return 0;

        if (level != null && !level.dimension().identifier().toString().equals(data.dimension())) {
            if (!isDimensional()) {
                return 2; // Dimension mismatch
            }
        }

        if (level == null) return 0;
        MinecraftServer server = level.getServer();
        ResolvedTarget resolved = resolveTarget(server);
        if (resolved == null) return isDimensional() ? 3 : 2;

        if (!resolved.level().isLoaded(resolved.pos())) {
            return 3;
        }

        BlockEntity targetBe = resolved.level().getBlockEntity(resolved.pos());
        if (targetBe instanceof WirelessTransceiverBlockEntity) {
            return 1; // Connected
        }
        return 3;
    }

    public boolean isLinkedAndActive() {
        if (level == null || level.isClientSide()) return false;
        ResolvedTarget target = resolveTarget(level.getServer());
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
        ItemStack card = cardInventory.getStackInSlot(0);
        if (!card.isEmpty()) {
            output.store("Card", ItemStack.CODEC, card);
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
        ItemStack card = input.read("Card", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        cardInventory.setStackInSlot(0, card);

        String inDim = input.getStringOr("IncomingDim", "");
        if (!inDim.isEmpty()) {
            Identifier loc = Identifier.tryParse(inDim);
            if (loc != null) {
                incomingDim = ResourceKey.create(Registries.DIMENSION, loc);
                incomingPos = new BlockPos(input.getIntOr("IncomingX", 0), input.getIntOr("IncomingY", 0), input.getIntOr("IncomingZ", 0));
            }
        }
    }
}
