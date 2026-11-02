package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.List;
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
        suite.freshTerminal();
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
        check(!grid.clickMenuButton(player, 105), "unknown mode rejected");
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

    private void freshTerminal() {
        player.getInventory().clearContent();
        player.setPos(120.5, 120, 121.5);
        var controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        var network = new CraftRequestNetwork(level, controllerPos);
        level.setBlock(
                controllerPos.east(),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST),
                3);
        level.setBlock(controllerPos.east(2), Blocks.BARREL.defaultBlockState(), 3);
        Container barrel = (Container) level.getBlockEntity(controllerPos.east(2));
        barrel.clearContent();
        barrel.setItem(0, new ItemStack(Items.DIAMOND, 8));
        controller.setNetwork(network);
        NetworkGraph.rebuildNetwork(level, controllerPos, network);
        network.setActive(true);

        check(
                TerminalData.get(new ItemStack(ModItems.WIRELESS_TERMINAL.get())).equals(TerminalData.LEGACY),
                "component-free saved terminals retain all three existing modes");
        ItemStack terminal = ModItems.WIRELESS_TERMINAL.get().getDefaultInstance();
        check(TerminalData.get(terminal).equals(TerminalData.FRESH), "new creative stack is explicitly undeveloped");
        CraftingInput input =
                CraftingInput.of(
                        3,
                        3,
                        List.of(
                                ItemStack.EMPTY,
                                new ItemStack(Items.ENDER_PEARL),
                                ItemStack.EMPTY,
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(ModBlocks.GRID.get()),
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.REDSTONE),
                                new ItemStack(Items.IRON_INGOT)));
        var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        check(
                recipe.isPresent()
                        && recipe.get().value().assemble(input).is(ModItems.WIRELESS_TERMINAL.get())
                        && TerminalData.get(recipe.get().value().assemble(input)).equals(TerminalData.FRESH),
                "real wireless recipe stamps the fresh component instead of legacy behavior");

        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(controllerPos, level.dimension().identifier().toString()));
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        ((WirelessTerminalItem) terminal.getItem()).openTerminal(player, terminal, InteractionHand.MAIN_HAND);
        var grid = (GridMenu) player.containerMenu;
        check(
                grid.stillValid(player) && grid.slots.size() == 46 && !grid.canCraft() && !grid.canRequestCraft(),
                "fresh resource mode remains valid with a stable slot protocol and locked crafting");
        for (int i = GridMenu.RESULT_SLOT; i < GridMenu.CRAFT_END; i++) {
            check(
                    !grid.slots.get(i).isActive()
                            && !grid.slots.get(i).mayPlace(new ItemStack(Items.OAK_LOG))
                            && !grid.slots.get(i).mayPickup(player),
                    "fresh crafting slot rejects placement and pickup " + i);
        }
        grid.setCarried(new ItemStack(Items.OAK_LOG, 2));
        grid.clicked(GridMenu.CRAFT_START, 0, ContainerInput.PICKUP, player);
        check(
                grid.slots.get(GridMenu.CRAFT_START).getItem().isEmpty() && grid.getCarried().getCount() == 2,
                "forged physical crafting click cannot deposit into locked matrix");
        grid.setCarried(ItemStack.EMPTY);
        grid.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG));
        check(
                grid.slots.get(GridMenu.RESULT_SLOT).getItem().isEmpty()
                        && grid.quickMoveStack(player, GridMenu.CRAFT_START).isEmpty(),
                "locked recipe result remains empty even after direct fixture insertion");
        check(
                !grid.clickMenuButton(player, 101)
                        && !grid.clickMenuButton(player, 102)
                        && player.containerMenu == grid,
                "forged locked pattern and job tab packets cannot open modes");
        ((WirelessTerminalItem) terminal.getItem()).openMode(player, terminal, level, controllerPos, 1);
        ((WirelessTerminalItem) terminal.getItem()).openMode(player, terminal, level, controllerPos, 2);
        check(player.containerMenu == grid, "direct server entry also rejects locked modes");
        grid.handleRequestCraft(PatternData.EMPTY, 1, player);
        check(
                network.requests == 0 && grid.getCraftablePatterns().isEmpty(),
                "locked order payload never reaches network");

        check(
                grid.getStoredItems().stream().anyMatch(stack -> stack.is(Items.DIAMOND) && stack.getCount() == 8),
                "fresh mode can inspect real network storage");
        grid.extractToHand(new ItemStack(Items.DIAMOND), 3);
        check(
                grid.getCarried().is(Items.DIAMOND)
                        && grid.getCarried().getCount() == 3
                        && barrel.getItem(0).getCount() == 5,
                "fresh mode can extract real items");
        grid.insertFromHand(player);
        check(grid.getCarried().isEmpty() && barrel.getItem(0).getCount() == 8, "fresh mode can reinsert real items");
        player.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 7));
        check(
                !grid.quickMoveStack(player, 0).isEmpty()
                        && player.getInventory().getItem(9).isEmpty()
                        && network.getAllStoredItems().stream()
                                .anyMatch(stack -> stack.is(Items.COBBLESTONE) && stack.getCount() == 7),
                "fresh mode retains normal shift transfer into the network");

        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH.withLevel(TerminalUpgrade.CRAFTING, 1));
        grid.slots.get(GridMenu.CRAFT_START).set(new ItemStack(Items.OAK_LOG, 2));
        check(
                grid.canCraft()
                        && !grid.canRequestCraft()
                        && grid.slots.get(GridMenu.RESULT_SLOT).getItem().is(Items.OAK_PLANKS),
                "manual crafting unlock does not unlock network orders");
        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH);
        grid.broadcastChanges();
        grid.clicked(GridMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
        check(
                grid.slots.get(GridMenu.RESULT_SLOT).getItem().isEmpty()
                        && grid.slots.get(GridMenu.CRAFT_START).getItem().getCount() == 2
                        && grid.getCarried().isEmpty(),
                "live downgrade clears result and blocks pickup without deleting real inputs");
        grid.removed(player);
        player.containerMenu = player.inventoryMenu;
        check(count(Items.OAK_LOG) == 2, "closing a downgraded terminal returns retained crafting inputs exactly once");

        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH.withLevel(TerminalUpgrade.PATTERNS, 1));
        ((WirelessTerminalItem) terminal.getItem()).openTerminal(player, terminal, InteractionHand.MAIN_HAND);
        grid = (GridMenu) player.containerMenu;
        check(
                !grid.canCraft()
                        && !grid.canRequestCraft()
                        && grid.clickMenuButton(player, 101)
                        && player.containerMenu instanceof PatternTerminalMenu,
                "pattern upgrade independently unlocks only the encoder");
        var patterns = (PatternTerminalMenu) player.containerMenu;
        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH);
        check(
                !patterns.stillValid(player) && !patterns.clickMenuButton(player, 0),
                "live pattern downgrade rejects server encode operations");
        patterns.removed(player);
        player.containerMenu = player.inventoryMenu;

        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH.withLevel(TerminalUpgrade.JOBS, 1));
        ((WirelessTerminalItem) terminal.getItem()).openTerminal(player, terminal, InteractionHand.MAIN_HAND);
        grid = (GridMenu) player.containerMenu;
        grid.handleRequestCraft(PatternData.EMPTY, 1, player);
        check(
                grid.canRequestCraft()
                        && !grid.canCraft()
                        && network.requests == 1
                        && !grid.clickMenuButton(player, 101)
                        && grid.clickMenuButton(player, 102)
                        && player.containerMenu instanceof AutocraftTerminalMenu,
                "autocraft upgrade independently enables order requests and monitor");
        var jobs = (AutocraftTerminalMenu) player.containerMenu;
        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH);
        jobs.handleRequestCraft(PatternData.EMPTY, 1, player);
        check(
                !jobs.stillValid(player) && jobs.getNetwork() == null && network.requests == 1,
                "live job downgrade revokes both monitor authority and forged requests");
        jobs.removed(player);
        player.containerMenu = player.inventoryMenu;
        modeSnapshots(terminal);
    }

    private void modeSnapshots(ItemStack terminal) {
        ItemStack sample = new ItemStack(Items.DIAMOND);
        var itemData = new CompoundTag();
        itemData.putString("opening_budget_test", "x".repeat(40_000));
        sample.set(DataComponents.CUSTOM_DATA, CustomData.of(itemData));
        var data =
                new TerminalData(
                        1,
                        1,
                        1,
                        3,
                        100,
                        true,
                        List.of(new QuantumRule(9, ItemResource.of(sample), QuantumRule.SUPPLY, 1, true)));
        terminal.set(TerminalFeature.DATA.get(), data);
        var fullBuffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            TerminalData.STREAM_CODEC.encode(fullBuffer, data);
            check(fullBuffer.writerIndex() > 32_768, "large component fixture exceeds vanilla menu opening budget");
        } finally {
            fullBuffer.release();
        }
        var expected = new TerminalData(1, 1, 1, 3, 100, true, List.of());
        for (int mode = 0; mode < 3; mode++) {
            ((WirelessTerminalItem) terminal.getItem()).openMode(player, terminal, level, controllerPos, mode);
            check(
                    expected.equals(player.openingTerminalData) && player.openingBytes < 1_024,
                    "mode " + mode + " sends compact capabilities without quantum item filters");
            check(TerminalData.get(terminal).equals(data), "mode opening preserves the full server component " + mode);
        }
        player.containerMenu.removed(player);
        player.containerMenu = player.inventoryMenu;
        terminal.set(TerminalFeature.DATA.get(), TerminalData.FRESH);
    }

    private static final class CraftRequestNetwork extends ResourceNetwork {
        private int requests;

        CraftRequestNetwork(ServerLevel level, BlockPos pos) {
            super(level, pos);
        }

        @Override
        public boolean requestCraft(PatternData pattern, int count) {
            requests++;
            return false;
        }
    }

    /** FakePlayer disables openMenu; this harness applies the same close/create ordering without a socket. */
    private static final class MenuPlayer extends FakePlayer {
        private int nextId = 80;
        private TerminalData openingTerminalData;
        private int openingBytes;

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
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level().registryAccess());
            try {
                writer.accept(buffer);
                openingBytes = buffer.writerIndex();
                buffer.readBlockPos();
                if (!buffer.readBoolean()) {
                    throw new AssertionError("Expected wireless opening header");
                }
                if (containerMenu instanceof GridMenu) {
                    FilterFeature.readOpeningData(buffer, new TerminalFilterState());
                }
                openingTerminalData = TerminalData.STREAM_CODEC.decode(buffer);
                if (buffer.readableBytes() != 0) {
                    throw new AssertionError("Trailing wireless opening bytes");
                }
            } finally {
                buffer.release();
            }
            return OptionalInt.of(nextId);
        }
    }
}
