package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Map;
import java.util.WeakHashMap;

/** Pick-block works through an owned wireless terminal without opening a menu or trusting a client item stack. */
public final class WirelessBlockPick {
    private static final int MAIN_INVENTORY_SIZE = 36;
    private static final double VANILLA_REACH_TOLERANCE = 1.0;
    private static final Map<ServerPlayer, Integer> LAST_REQUEST_TICK = new WeakHashMap<>();

    public enum Result {
        INVENTORY,
        NETWORK,
        NO_TERMINAL,
        UNAVAILABLE,
        MISSING,
        FULL,
        REJECTED
    }

    private WirelessBlockPick() {}

    /** One request per server tick prevents duplicate input and unbounded packet-driven inventory scans. */
    public static void handle(ServerPlayer player, BlockPos pos) {
        var server = player.level().getServer();
        if (server == null || !server.isSameThread()) {
            return;
        }
        int tick = server.getTickCount();
        Integer previous = LAST_REQUEST_TICK.put(player, tick);
        if (previous != null && previous == tick) {
            return;
        }
        Result result = pickBlock(player, pos);
        String message =
                switch (result) {
                    case UNAVAILABLE -> "Нет связи: проверьте привязку, энергию и дальность.";
                    case MISSING -> "В доступной сети нет этого блока.";
                    case FULL -> "Освободите место в инвентаре для блока из сети.";
                    default -> "";
                };
        if (!message.isEmpty()) {
            player.sendOverlayMessage(Component.literal(message));
        }
    }

    public static Result pickBlock(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        if (level.getServer() == null
                || !level.getServer().isSameThread()
                || !player.isAlive()
                || player.isSpectator()
                || player.hasInfiniteMaterials()
                || pos == null
                || player.containerMenu != player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty()
                || !player.isWithinBlockInteractionRange(pos, VANILLA_REACH_TOLERANCE)
                || !level.isLoaded(pos)) {
            return Result.REJECTED;
        }
        var state = level.getBlockState(pos);
        if (state.isAir()) {
            return Result.REJECTED;
        }
        ItemStack sample = state.getCloneItemStack(pos, level, false, player);
        if (sample.isEmpty() || !sample.isItemEnabled(level.enabledFeatures())) {
            return Result.REJECTED;
        }
        sample = sample.copyWithCount(1);
        Inventory inventory = player.getInventory();
        int existing = inventory.findSlotMatchingItem(sample);
        if (existing >= 0) {
            selectAndSync(player, existing);
            return Result.INVENTORY;
        }

        boolean hasTerminal = false;
        boolean hasNetwork = false;
        // Main inventory and offhand are visible player slots; nested containers and armour are not searched.
        for (int index = 0; index <= MAIN_INVENTORY_SIZE; index++) {
            ItemStack terminal = index == MAIN_INVENTORY_SIZE ? player.getOffhandItem() : inventory.getItem(index);
            if (!(terminal.getItem() instanceof WirelessTerminalItem)) {
                continue;
            }
            hasTerminal = true;
            ResourceNetwork network = accessibleNetwork(player, terminal);
            if (network == null) {
                continue;
            }
            hasNetwork = true;
            int destination = inventory.getFreeSlot();
            if (destination < 0) {
                return Result.FULL;
            }
            boolean moved = false;
            try (Transaction transaction = Transaction.openRoot()) {
                try {
                    ItemStack extracted = network.extractItem(sample, sample.getMaxStackSize(), transaction);
                    if (extracted.isEmpty()) {
                        continue;
                    }
                    int inserted =
                            VanillaContainerWrapper.of(inventory)
                                    .insert(destination, ItemResource.of(extracted), extracted.getCount(), transaction);
                    ItemStack current =
                            index == MAIN_INVENTORY_SIZE ? player.getOffhandItem() : inventory.getItem(index);
                    if (inserted != extracted.getCount()
                            || current != terminal
                            || accessibleNetwork(player, terminal) != network) {
                        continue;
                    }
                    moved = true;
                } catch (RuntimeException unavailableInventory) {
                    // Both the source and player inventory are tentative until this root transaction commits.
                    continue;
                }
                transaction.commit();
            }
            if (moved) {
                selectAndSync(player, destination);
                return Result.NETWORK;
            }
        }
        return !hasTerminal ? Result.NO_TERMINAL : hasNetwork ? Result.MISSING : Result.UNAVAILABLE;
    }

    /** Uses the same loaded-controller, transmitter, range and dimensional rules as the wireless terminal menus. */
    public static ResourceNetwork accessibleNetwork(ServerPlayer player, ItemStack terminal) {
        if (!(terminal.getItem() instanceof WirelessTerminalItem)) {
            return null;
        }
        NetworkLinkData link = terminal.get(ModDataComponents.NETWORK_LINK.get());
        Identifier dimension = link == null ? null : Identifier.tryParse(link.dimension());
        var server = player.level().getServer();
        if (dimension == null || server == null) {
            return null;
        }
        ServerLevel networkLevel = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (networkLevel == null
                || !networkLevel.isLoaded(link.pos())
                || !(networkLevel.getBlockEntity(link.pos()) instanceof ControllerBlockEntity controller)
                || controller.isRemoved()) {
            return null;
        }
        ResourceNetwork network = controller.getNetwork();
        if (network == null || !network.isActive()) {
            return null;
        }
        if (!player.level().dimension().equals(networkLevel.dimension())) {
            return network.getDimensionalTransceiverCount() > 0 ? network : null;
        }
        double range = controller.getWirelessTerminalRange();
        return network.getTransceiverCount() > 0 || player.blockPosition().distSqr(link.pos()) <= range * range
                ? network
                : null;
    }

    private static void selectAndSync(ServerPlayer player, int slot) {
        Inventory inventory = player.getInventory();
        if (Inventory.isHotbarSlot(slot)) {
            inventory.setSelectedSlot(slot);
        } else {
            // Vanilla swaps with a hotbar stack, retaining the displaced item in the same inventory slot.
            inventory.pickSlot(slot);
        }
        inventory.setChanged();
        player.connection.send(new ClientboundSetHeldSlotPacket(inventory.getSelectedSlot()));
        player.inventoryMenu.broadcastChanges();
    }
}
