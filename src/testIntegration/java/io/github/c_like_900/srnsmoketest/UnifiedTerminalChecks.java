package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/** Real recipe/menu tests; only the transport and fake player's no-op menu opening are substituted. */
public final class UnifiedTerminalChecks {
    private final ServerLevel level;
    private final MenuPlayer player;
    private int checks;
    private final BlockPos gridPos = new BlockPos(120, 120, 120), controllerPos = gridPos.east();

    private UnifiedTerminalChecks(ServerLevel level) {
        this.level = level;
        this.player = new MenuPlayer(level);
        player.setPos(120.5, 120, 121.5);
    }

    public static int run(ServerLevel level) {
        var suite = new UnifiedTerminalChecks(level);
        suite.crafting();
        suite.wireless();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Unified terminal: " + message);
        }
    }

    private int count(Item item) {
        int result = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) {
                result += stack.getCount();
            }
        }
        return result;
    }

    private GridMenu grid() {
        var menu = new GridMenu(71, player.getInventory(), (GridBlockEntity) level.getBlockEntity(gridPos));
        player.containerMenu = menu;
        return menu;
    }

    private void crafting() {
        level.getChunkAt(gridPos);
        level.setBlock(gridPos, ModBlocks.GRID.get().defaultBlockState(), 3);
        player.getInventory().clearContent();
        GridMenu menu = grid();
        check(menu.slots.size() == 46, "legacy terminal has 36 inventory, one result, nine real crafting slots");
        menu.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG, 2));
        check(
                menu.slots.get(GridMenu.RESULT_SLOT).getItem().is(Items.OAK_PLANKS)
                        && menu.slots.get(GridMenu.RESULT_SLOT).getItem().getCount() == 4,
                "server recipe lookup makes four planks");
        menu.clicked(GridMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().is(Items.OAK_PLANKS)
                        && menu.getCarried().getCount() == 4
                        && menu.slots.get(GridMenu.CRAFT_START).getItem().getCount() == 1,
                "taking result consumes exactly one ingredient");
        menu.removed(player);
        check(
                count(Items.OAK_LOG) == 1 && count(Items.OAK_PLANKS) == 4,
                "close returns physical ingredients and cursor exactly once");
        menu.removed(player);
        check(
                count(Items.OAK_LOG) == 1 && count(Items.OAK_PLANKS) == 4,
                "repeated removal cannot duplicate returned items");

        player.getInventory().clearContent();
        menu = grid();
        menu.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG, 3));
        menu.clicked(GridMenu.RESULT_SLOT, 0, ContainerInput.QUICK_MOVE, player);
        check(
                count(Items.OAK_PLANKS) == 12 && !menu.slots.get(GridMenu.CRAFT_START).hasItem(),
                "shift result crafts all three inputs without duplication");
        menu.removed(player);

        player.getInventory().clearContent();
        for (int i = 0; i < 36; i++) {
            player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        }
        menu = grid();
        menu.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG));
        check(
                menu.quickMoveStack(player, GridMenu.RESULT_SLOT).isEmpty()
                        && menu.slots.get(GridMenu.CRAFT_START).getItem().getCount() == 1,
                "full inventory rejects shift craft without consuming input");
        player.getInventory().clearContent();
        menu.removed(player);

        player.getInventory().clearContent();
        menu = grid();
        Item[] cake = {
            Items.MILK_BUCKET,
            Items.MILK_BUCKET,
            Items.MILK_BUCKET,
            Items.SUGAR,
            Items.EGG,
            Items.SUGAR,
            Items.WHEAT,
            Items.WHEAT,
            Items.WHEAT
        };
        for (int i = 0; i < 9; i++) {
            menu.slots.get(GridMenu.CRAFT_START + i).set(new ItemStack(cake[i]));
        }
        check(menu.slots.get(GridMenu.RESULT_SLOT).getItem().is(Items.CAKE), "full 3x3 shaped recipe resolves");
        menu.clicked(GridMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
        for (int i = 0; i < 3; i++) {
            check(
                    menu.slots.get(GridMenu.CRAFT_START + i).getItem().is(Items.BUCKET),
                    "vanilla milk bucket remainder stays in crafting slot " + i);
        }
        menu.removed(player);
        check(
                count(Items.CAKE) == 1 && count(Items.BUCKET) == 3 && count(Items.MILK_BUCKET) == 0,
                "close returns all three remainders and one cake");
        player.containerMenu = player.inventoryMenu;
    }

    private void wireless() {
        player.getInventory().clearContent();
        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        var controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        controller.getEnergyStorage().setEnergyDirectly(50000);
        controller.serverTick();
        controller.getNetwork().setActive(true);
        ItemStack terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        var originalLink = new NetworkLinkData(controllerPos, level.dimension().identifier().toString());
        terminal.set(ModDataComponents.NETWORK_LINK.get(), originalLink);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        ((WirelessTerminalItem) terminal.getItem()).openTerminal(player, terminal, InteractionHand.MAIN_HAND);
        check(player.containerMenu instanceof GridMenu, "bound wireless starts in resource and crafting mode");
        GridMenu grid = (GridMenu) player.containerMenu;
        check(grid.stillValid(player), "bound handheld session is initially valid");
        grid.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG, 3));
        grid.setCarried(new ItemStack(Items.COBBLESTONE, 7));
        check(
                grid.clickMenuButton(player, 101) && player.containerMenu instanceof PatternTerminalMenu,
                "server tab opens virtual pattern encoder without physical encoder");
        check(
                count(Items.OAK_LOG) == 3 && count(Items.COBBLESTONE) == 7,
                "mode switch returns real crafting matrix and carried stack");
        var encoder = (PatternTerminalMenu) player.containerMenu;
        encoder.slots.get(108).set(new ItemStack(ModItems.BLANK_PATTERN.get(), 2));
        encoder.setCarried(new ItemStack(Items.OAK_LOG));
        encoder.clicked(0, 0, ContainerInput.PICKUP, player);
        check(encoder.clickMenuButton(player, 0), "wireless encoder crafts real pattern from loaded server recipe");
        check(
                encoder.slots.get(108).getItem().getCount() == 1
                        && encoder.slots.get(109).getItem().is(ModItems.CRAFTING_PATTERN.get()),
                "encoding consumes one physical blank pattern");
        check(
                encoder.clickMenuButton(player, 102) && player.containerMenu instanceof AutocraftTerminalMenu,
                "server tab opens controller-backed current orders");
        check(
                count(ModItems.BLANK_PATTERN.get()) == 1 && count(ModItems.CRAFTING_PATTERN.get()) == 1,
                "leaving encoder returns both physical pattern slots");
        var jobs = (AutocraftTerminalMenu) player.containerMenu;
        check(
                jobs.getNetwork() == controller.getNetwork() && jobs.stillValid(player),
                "orders use exact bound controller without physical order terminal");
        check(
                jobs.clickMenuButton(player, 100) && player.containerMenu instanceof GridMenu,
                "orders tab returns to resources");
        grid = (GridMenu) player.containerMenu;
        check(!grid.clickMenuButton(player, 103), "unknown mode rejected");
        player.setPos(120.5 + controller.getWirelessTerminalRange() + 20, 120, 121.5);
        check(
                !grid.stillValid(player) && !grid.clickMenuButton(player, 101) && grid.getNetwork() == null,
                "moving out of range revokes actions and transitions");
        player.setPos(120.5, 120, 121.5);
        terminal.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(controllerPos, "minecraft:the_nether"));
        check(!grid.stillValid(player), "changing binding dimension revokes existing session");
        terminal.set(ModDataComponents.NETWORK_LINK.get(), originalLink);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        check(!grid.stillValid(player), "different terminal with identical binding cannot inherit session");
        grid.removed(player);
        player.containerMenu = player.inventoryMenu;
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, terminal);
        ((WirelessTerminalItem) terminal.getItem()).openTerminal(player, terminal, InteractionHand.OFF_HAND);
        check(
                player.containerMenu instanceof GridMenu && player.containerMenu.stillValid(player),
                "offhand terminal session opens correctly");
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        check(player.containerMenu.stillValid(player), "main hand change does not revoke an offhand session");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        check(
                !player.containerMenu.stillValid(player),
                "removing original offhand terminal revokes session even with matching main hand item");
        player.containerMenu.removed(player);
        player.containerMenu = player.inventoryMenu;
    }

    /** FakePlayer disables openMenu; this harness applies the same close/create ordering without a socket. */
    private static final class MenuPlayer extends FakePlayer {
        private int nextId = 80;

        MenuPlayer(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "SRNTerminalTest"));
        }

        @Override
        public boolean hasDisconnected() {
            return false;
        }

        @Override
        public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> writer) {
            if (containerMenu != inventoryMenu) {
                containerMenu.removed(this);
            }
            containerMenu = provider.createMenu(++nextId, getInventory(), this);
            return OptionalInt.of(nextId);
        }
    }
}
