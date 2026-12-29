package io.github.c_like_900.simpleresourcenetwork.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Configuration-only container menu for the Redstone Beacon (no inventory slots). */
public final class RedstoneBeaconMenu extends AbstractContainerMenu {
    public static final int WIDTH = 264;
    public static final int HEIGHT = 164;

    private final ContainerLevelAccess access;
    private final BlockPos beaconPos;
    private String channel;
    private RedstoneBeaconMode mode;
    private int strength;
    private boolean active;
    private boolean networkActive;
    private int stateSerial;

    public RedstoneBeaconMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        super(RedstoneFeature.MENU.get(), containerId);
        this.beaconPos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(playerInventory.player.level(), this.beaconPos);
        this.channel =
                RedstoneBeaconBlockEntity.sanitizeChannel(buf.readUtf(RedstoneBeaconBlockEntity.MAX_CHANNEL_LENGTH));
        this.mode = RedstoneBeaconMode.byId(buf.readVarInt());
        this.strength =
                Math.clamp(
                        buf.readVarInt(),
                        RedstoneBeaconBlockEntity.MIN_STRENGTH,
                        RedstoneBeaconBlockEntity.MAX_STRENGTH);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
    }

    public RedstoneBeaconMenu(int containerId, Inventory playerInventory, RedstoneBeaconBlockEntity beacon) {
        super(RedstoneFeature.MENU.get(), containerId);
        this.beaconPos = beacon.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(beacon.getLevel(), this.beaconPos);
        applyState(beacon.createStatePayload(containerId));
    }

    public BlockPos getBeaconPos() {
        return beaconPos;
    }

    public String getChannel() {
        return channel;
    }

    public RedstoneBeaconMode getMode() {
        return mode;
    }

    public int getStrength() {
        return strength;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public int getStateSerial() {
        return stateSerial;
    }

    public void receive(RedstoneBeaconStatePayload payload) {
        if (payload == null || !payload.pos().equals(beaconPos)) {
            return;
        }
        applyState(payload);
        stateSerial++;
    }

    private void applyState(RedstoneBeaconStatePayload payload) {
        this.channel = RedstoneBeaconBlockEntity.sanitizeChannel(payload.channel());
        this.mode = RedstoneBeaconMode.byId(payload.modeId());
        this.strength =
                Math.clamp(
                        payload.strength(),
                        RedstoneBeaconBlockEntity.MIN_STRENGTH,
                        RedstoneBeaconBlockEntity.MAX_STRENGTH);
        this.active = payload.active();
        this.networkActive = payload.networkActive();
    }

    public void handleAction(RedstoneBeaconActionPayload payload, ServerPlayer player) {
        if (payload == null || !payload.pos().equals(beaconPos) || !stillValid(player)) {
            return;
        }
        if (player.level().isLoaded(beaconPos)
                && player.level().getBlockEntity(beaconPos) instanceof RedstoneBeaconBlockEntity beacon) {
            if (payload.action() == RedstoneBeaconActionPayload.ACTION_SAVE) {
                beacon.applyConfig(payload.channel(), RedstoneBeaconMode.byId(payload.modeId()), payload.strength());
            } else if (payload.action() == RedstoneBeaconActionPayload.ACTION_TOGGLE) {
                beacon.trigger();
            }
            RedstoneBeaconStatePayload updated = beacon.createStatePayload(containerId);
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
        return AbstractContainerMenu.stillValid(access, player, RedstoneFeature.BLOCK.get());
    }
}
