package io.github.c_like_900.simpleresourcenetwork.anchor;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Telemetry and overlay-toggle container menu for the Network Anchor (no inventory slots). */
public class NetworkAnchorMenu extends AbstractContainerMenu {
    public static final int WIDTH = 256;
    public static final int HEIGHT = 186;

    private final ContainerLevelAccess access;
    private final BlockPos anchorPos;
    private AnchorStatus status;
    private int loadedChunksTotal;
    private int networkChunksTotal;
    private int loadedChunksInDim;
    private int loadedChunksOtherDims;
    private int maxChunks;
    private int anchorRawDrain;
    private int anchorEffectiveDrain;
    private int networkTotalDrain;
    private boolean overlayEnabled;

    public NetworkAnchorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        super(AnchorFeature.MENU.get(), containerId);
        this.anchorPos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), this.anchorPos);
        this.status = AnchorStatus.byCode(buf.readVarInt());
        this.loadedChunksTotal = buf.readVarInt();
        this.networkChunksTotal = buf.readVarInt();
        this.loadedChunksInDim = buf.readVarInt();
        this.loadedChunksOtherDims = buf.readVarInt();
        this.maxChunks = buf.readVarInt();
        this.anchorRawDrain = buf.readVarInt();
        this.anchorEffectiveDrain = buf.readVarInt();
        this.networkTotalDrain = buf.readVarInt();
        this.overlayEnabled = buf.readBoolean();
    }

    public NetworkAnchorMenu(int containerId, Inventory playerInventory, NetworkAnchorBlockEntity anchor) {
        super(AnchorFeature.MENU.get(), containerId);
        this.anchorPos = anchor.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(anchor.getLevel(), this.anchorPos);
        applyState(anchor.createStatePayload(containerId));
    }

    public BlockPos getAnchorPos() {
        return anchorPos;
    }

    public AnchorStatus getStatus() {
        return status;
    }

    public int getLoadedChunksTotal() {
        return loadedChunksTotal;
    }

    public int getNetworkChunksTotal() {
        return networkChunksTotal;
    }

    public int getLoadedChunksInDim() {
        return loadedChunksInDim;
    }

    public int getLoadedChunksOtherDims() {
        return loadedChunksOtherDims;
    }

    public int getMaxChunks() {
        return maxChunks;
    }

    public int getAnchorRawDrain() {
        return anchorRawDrain;
    }

    public int getAnchorEffectiveDrain() {
        return anchorEffectiveDrain;
    }

    public int getNetworkTotalDrain() {
        return networkTotalDrain;
    }

    public boolean isOverlayEnabled() {
        return overlayEnabled;
    }

    public void receive(AnchorStatePayload payload) {
        if (payload == null || !payload.anchorPos().equals(anchorPos)) {
            return;
        }
        applyState(payload);
    }

    private void applyState(AnchorStatePayload payload) {
        this.status = AnchorStatus.byCode(payload.statusCode());
        this.loadedChunksTotal = payload.loadedChunksTotal();
        this.networkChunksTotal = payload.networkChunksTotal();
        this.loadedChunksInDim = payload.loadedChunksInDim();
        this.loadedChunksOtherDims = payload.loadedChunksOtherDims();
        this.maxChunks = payload.maxChunks();
        this.anchorRawDrain = payload.anchorRawDrain();
        this.anchorEffectiveDrain = payload.anchorEffectiveDrain();
        this.networkTotalDrain = payload.networkTotalDrain();
        this.overlayEnabled = payload.overlayEnabled();
    }

    public void handleToggleOverlay(AnchorToggleOverlayPayload payload, ServerPlayer player) {
        if (payload == null || !payload.anchorPos().equals(anchorPos) || !stillValid(player)) {
            return;
        }
        if (player.level().isLoaded(anchorPos)
                && player.level().getBlockEntity(anchorPos) instanceof NetworkAnchorBlockEntity anchor) {
            anchor.toggleOverlay();
            AnchorStatePayload updated = anchor.createStatePayload(containerId);
            applyState(updated);
            if (player.connection != null) {
                PacketDistributor.sendToPlayer(player, updated);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return AbstractContainerMenu.stillValid(access, player, AnchorFeature.BLOCK.get());
    }
}
