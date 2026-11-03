package io.github.c_like_900.simpleresourcenetwork.relay;

import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;

/** Prices and availability are synchronized by vanilla slots/data; clients never supply material lists or levels. */
public final class RelayMenu extends AbstractContainerMenu {
    public static final int WIDTH = 330, HEIGHT = 258;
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
        for (int i = 0; i < 9; i++) {
            addSlot(
                    new Slot(prices, i, 12, 48 + 18 * i) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public boolean mayPickup(Player player) {
                            return false;
                        }
                    });
        }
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
        if (level() >= RelayProgression.MAX_LEVEL) {
            return;
        }
        try {
            List<ItemStack> costs = RelayConfig.cost(level() + 1);
            ResourceNetwork network = paymentNetwork();
            data.set(3, costs.size());
            data.set(6, 1);
            for (int i = 0; i < costs.size(); i++) {
                prices.setItem(i, costs.get(i).copy());
                data.set(
                        8 + i,
                        Math.min(
                                32767,
                                UpgradeResourcePayment.countAvailable(network, player, ItemResource.of(costs.get(i)))));
            }
            data.set(4, player.isCreative() || UpgradeResourcePayment.canAfford(costs, network, player) ? 1 : 0);
        } catch (IllegalArgumentException invalid) {
            /* invalid server configuration disables the button */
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
        if (!(player instanceof ServerPlayer serverPlayer)
                || player.containerMenu != this
                || !stillValid(player)
                || button != 100 + relay.getUpgradeLevel()
                || relay.getUpgradeLevel() >= RelayProgression.MAX_LEVEL
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return false;
        }
        int previous = relay.getUpgradeLevel();
        boolean creative = player.isCreative();
        ResourceNetwork network = paymentNetwork();
        final List<ItemStack> costs;
        try {
            costs = RelayConfig.cost(previous + 1);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                if (!creative && !UpgradeResourcePayment.consume(costs, network, serverPlayer, transaction)) {
                    return false;
                }
                if (!stillValid(player)
                        || player.containerMenu != this
                        || player.isCreative() != creative
                        || relay.getUpgradeLevel() != previous
                        || paymentNetwork() != network) {
                    return false;
                }
                var journal =
                        new SnapshotJournal<Integer>() {
                            @Override
                            protected Integer createSnapshot() {
                                return relay.getUpgradeLevel();
                            }

                            @Override
                            protected void revertToSnapshot(Integer snapshot) {
                                relay.setUpgradeLevel(snapshot);
                            }
                        };
                journal.updateSnapshots(transaction);
                relay.setUpgradeLevel(previous + 1);
                if (!stillValid(player)
                        || player.containerMenu != this
                        || player.isCreative() != creative
                        || relay.getUpgradeLevel() != previous + 1
                        || paymentNetwork() != network) {
                    return false;
                }
            } catch (RuntimeException unavailable) {
                return false;
            }
            transaction.commit();
        }
        relay.notifyUpgradeChanged();
        player.getInventory().setChanged();
        refresh(serverPlayer);
        super.broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
