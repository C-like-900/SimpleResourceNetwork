package io.github.c_like_900.simpleresourcenetwork.relay;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** Prices and availability are synchronized by vanilla slots/data; clients never supply material lists or levels. */
public final class RelayMenu extends AbstractContainerMenu {
    public static final int WIDTH = 330, HEIGHT = 104;
    private final WirelessTransceiverBlockEntity relay;
    private final Player owner;
    private final SimpleContainer prices = new SimpleContainer(9);
    private final SimpleContainerData data = new SimpleContainerData(17);
    private int ticks;

    public RelayMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof WirelessTransceiverBlockEntity found
                        ? found
                        : null);
    }

    public RelayMenu(int id, Inventory inventory, WirelessTransceiverBlockEntity relay) {
        super(RelayFeature.MENU.get(), id);
        this.relay = relay;
        owner = inventory.player;
        addDataSlots(data);
        if (owner instanceof ServerPlayer serverPlayer && relay != null) {
            refresh(serverPlayer);
        }
    }

    public int level() {
        return data.get(0);
    }

    public int capacity() {
        return data.get(1);
    }

    public int channel() {
        return data.get(2);
    }

    public int priceCount() {
        return data.get(3);
    }

    public boolean affordable() {
        return data.get(4) != 0;
    }

    public boolean creative() {
        return data.get(5) != 0;
    }

    public boolean validPrice() {
        return data.get(6) != 0;
    }

    public int connections() {
        return data.get(7);
    }

    public int available(int row) {
        return row >= 0 && row < 9 ? data.get(8 + row) : 0;
    }

    public ItemStack price(int row) {
        return row >= 0 && row < 9 ? prices.getItem(row) : ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        return player == owner
                && player.isAlive()
                && !player.isSpectator()
                && relay != null
                && !relay.isRemoved()
                && relay.getLevel() == player.level()
                && player.level().isLoaded(relay.getBlockPos())
                && player.level().getBlockEntity(relay.getBlockPos()) == relay
                && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(relay.getBlockPos())) <= 64;
    }

    private ResourceNetwork paymentNetwork() {
        var net = relay.getNetwork();
        return net != null && net.isActive() ? net : null;
    }

    private void refresh(ServerPlayer player) {
        data.set(0, relay.getUpgradeLevel());
        data.set(1, relay.getLinkCapacity());
        data.set(2, relay.getRelayChannel().ordinal());
        data.set(3, 0);
        data.set(4, 0);
        data.set(5, player.isCreative() ? 1 : 0);
        data.set(6, 0);
        data.set(7, relay.getConnectionCount());
        prices.clearContent();
        for (int i = 0; i < 9; i++) {
            data.set(8 + i, 0);
        }
    }

    @Override
    public void broadcastChanges() {
        if (owner instanceof ServerPlayer player && stillValid(player) && (++ticks == 1 || ticks % 20 == 0)) {
            refresh(player);
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        // Old menu packets cannot buy per-block upgrades after migration to controller development.
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
