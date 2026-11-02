package io.github.c_like_900.simpleresourcenetwork.terminal;

import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Uses the player's real main inventory and offhand; armour and nested containers are excluded. */
public final class TerminalItemOwnership {
    public static final int MAIN_SIZE = 36;
    public static final int OFFHAND_SLOT = 40;

    private TerminalItemOwnership() {}

    public static boolean validSlot(int slot) {
        return (slot >= 0 && slot < MAIN_SIZE) || slot == OFFHAND_SLOT;
    }

    public static ItemStack getSlot(Player player, int slot) {
        if (slot == OFFHAND_SLOT) {
            return player.getItemInHand(InteractionHand.OFF_HAND);
        }
        return slot >= 0 && slot < MAIN_SIZE ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
    }

    public static void setSlot(Player player, int slot, ItemStack stack) {
        if (slot == OFFHAND_SLOT) {
            player.setItemInHand(InteractionHand.OFF_HAND, stack);
        } else if (slot >= 0 && slot < MAIN_SIZE) {
            player.getInventory().setItem(slot, stack);
        } else {
            throw new IllegalArgumentException("Invalid player terminal slot");
        }
    }

    public static boolean held(Player player, ItemStack terminal) {
        return terminal.getItem() instanceof WirelessTerminalItem
                && !terminal.isEmpty()
                && (player.getMainHandItem() == terminal || player.getOffhandItem() == terminal);
    }

    public static int slotOf(Player player, ItemStack terminal) {
        if (!(terminal.getItem() instanceof WirelessTerminalItem) || terminal.isEmpty()) {
            return -1;
        }
        for (int slot = 0; slot < MAIN_SIZE; slot++) {
            if (getSlot(player, slot) == terminal) {
                return slot;
            }
        }
        return player.getOffhandItem() == terminal ? OFFHAND_SLOT : -1;
    }

    public static boolean owns(Player player, ItemStack terminal) {
        return slotOf(player, terminal) >= 0;
    }
}
