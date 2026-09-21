package io.github.c_like_900.simpleresourcenetwork.item;

import io.github.c_like_900.simpleresourcenetwork.menu.CraftingGridMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Wireless Crafting Terminal: Handheld wireless access to Network Storage Grid + 3x3 Crafting Matrix.
 */
public class WirelessCraftingTerminalItem extends WirelessTerminalItem {

    public WirelessCraftingTerminalItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getBaseRange() {
        return 128;
    }

    @Override
    protected void openMenuForTerminal(ServerPlayer player, ItemStack stack, BlockPos controllerPos, boolean isUniversal) {
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("gui.simple_resource_network.crafting_grid");
            }

            @Override
            public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
                CraftingGridMenu menu = new CraftingGridMenu(containerId, inventory, null, controllerPos, true, isUniversal);
                menu.restoreCraftingMatrix(stack);
                return menu;
            }
        }, buf -> {
            buf.writeBlockPos(controllerPos);
            buf.writeBoolean(true); // isWireless
            buf.writeBoolean(isUniversal); // isUniversal
        });
    }
}
