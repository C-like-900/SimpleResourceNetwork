package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.IStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.WirelessBlockPick;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.List;
import java.util.UUID;

/** Real server inventories exercise wireless authorization, source policies and transaction rollback. */
final class WirelessBlockPickChecks {
    private static final BlockPos CONTROLLER = new BlockPos(800, 120, 800);
    private static final BlockPos BUS = CONTROLLER.east();
    private static final BlockPos STORAGE = CONTROLLER.east(2);
    private static final BlockPos TARGET = CONTROLLER.offset(0, 1, 5);
    private static final int TERMINAL_SLOT = 15;
    private final ServerLevel level;
    private final FakePlayer player;
    private ControllerBlockEntity controller;
    private BulkStorageBlockEntity storage;
    private StorageBusBlockEntity bus;
    private int checks;

    private WirelessBlockPickChecks(ServerLevel level) {
        this.level = level;
        player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "BlockPickChecks"));
    }

    static int run(ServerLevel level) {
        var suite = new WirelessBlockPickChecks(level);
        suite.fixture();
        suite.inventoryAndDelivery();
        suite.authorizationAndVisibility();
        suite.targetValidation();
        suite.rollbackAndComponents();
        suite.stackLimitsAndMachineData();
        suite.dimensionsAndRange();
        suite.duplicateRequest();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Wireless block pick: " + message);
        }
    }

    private void fixture() {
        for (BlockPos pos : BlockPos.betweenClosed(CONTROLLER.offset(-1, -1, -1), CONTROLLER.offset(3, 2, 6))) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(CONTROLLER, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(STORAGE, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(
                BUS,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST),
                3);
        controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER);
        storage = (BulkStorageBlockEntity) level.getBlockEntity(STORAGE);
        bus = (StorageBusBlockEntity) level.getBlockEntity(BUS);
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        controller.serverTick();
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        reset();
    }

    private ItemStack terminal() {
        var terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(CONTROLLER, level.dimension().identifier().toString()));
        return terminal;
    }

    private void reset() {
        player.containerMenu = player.inventoryMenu;
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().setSelectedSlot(0);
        player.setPos(CONTROLLER.getX() + .5, CONTROLLER.getY(), CONTROLLER.getZ() + 2.5);
        player.getInventory().setItem(TERMINAL_SLOT, terminal());
        level.setBlock(TARGET, Blocks.COBBLESTONE.defaultBlockState(), 2);
        bus.getFilterInventory().setStackInSlot(0, ItemStack.EMPTY);
        bus.setBlacklist(false);
        controller.getNetwork().setActive(true);
        stock(new ItemStack(Items.COBBLESTONE), 64);
    }

    private void stock(ItemStack sample, int count) {
        storage.restoreData(new BulkStorageData(List.of(new BulkStorageData.Cell(0, ItemResource.of(sample), count))));
    }

    private WirelessBlockPick.Result pick() {
        return WirelessBlockPick.pickBlock(player, TARGET);
    }

    private void inventoryAndDelivery() {
        check(pick() == WirelessBlockPick.Result.NETWORK, "terminal in the main inventory authorizes a world pick");
        check(
                player.getMainHandItem().is(Items.COBBLESTONE)
                        && player.getMainHandItem().getCount() == 64
                        && storage.getTotalStored() == 0,
                "one normal stack moves from real bus-backed storage to the selected hotbar slot");
        check(
                player.getInventory().getItem(TERMINAL_SLOT).is(ModItems.WIRELESS_TERMINAL.get()),
                "picking does not consume or move the authorizing terminal");
        reset();
        stock(new ItemStack(Items.COBBLESTONE), 7);
        check(
                pick() == WirelessBlockPick.Result.NETWORK
                        && player.getMainHandItem().getCount() == 7
                        && storage.getTotalStored() == 0,
                "a partial network stock returns only its seven available items");
        reset();
        player.getInventory().setItem(22, new ItemStack(Items.COBBLESTONE, 10));
        check(
                pick() == WirelessBlockPick.Result.INVENTORY
                        && player.getMainHandItem().getCount() == 10
                        && storage.getTotalStored() == 64,
                "an existing inventory stack is selected without spending network resources");
        reset();
        for (int slot = 0; slot < 9; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        check(
                pick() == WirelessBlockPick.Result.NETWORK && player.getMainHandItem().is(Items.COBBLESTONE),
                "a full hotbar swaps a network stack in through a free main-inventory slot");
        int dirt = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.DIRT)) {
                dirt += stack.getCount();
            }
        }
        check(dirt == 9 * 64, "swapping into a full hotbar preserves every displaced item");
        reset();
        for (int slot = 0; slot < 36; slot++) {
            if (slot != TERMINAL_SLOT) {
                player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
            }
        }
        check(
                pick() == WirelessBlockPick.Result.FULL && storage.getTotalStored() == 64,
                "a completely full inventory leaves all resources in the network");
        reset();
        player.getInventory().setItem(TERMINAL_SLOT, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, terminal());
        check(pick() == WirelessBlockPick.Result.NETWORK, "the offhand terminal also grants pick-block access");
    }

    private void authorizationAndVisibility() {
        reset();
        player.getInventory().setItem(TERMINAL_SLOT, ItemStack.EMPTY);
        check(
                pick() == WirelessBlockPick.Result.NO_TERMINAL && storage.getTotalStored() == 64,
                "a forged request without a terminal cannot access network contents");
        player.getInventory().setItem(TERMINAL_SLOT, new ItemStack(ModItems.WIRELESS_TERMINAL.get()));
        check(pick() == WirelessBlockPick.Result.UNAVAILABLE, "an unbound terminal grants no network access");
        reset();
        player.getInventory().setItem(2, new ItemStack(ModItems.WIRELESS_TERMINAL.get()));
        check(pick() == WirelessBlockPick.Result.NETWORK, "an earlier unbound terminal cannot hide a later valid one");
        reset();
        controller.getNetwork().setActive(false);
        check(
                pick() == WirelessBlockPick.Result.UNAVAILABLE && storage.getTotalStored() == 64,
                "an inactive network cannot provide blocks");
        reset();
        bus.getFilterInventory().setStackInSlot(0, new ItemStack(Items.DIAMOND));
        check(
                pick() == WirelessBlockPick.Result.MISSING && storage.getTotalStored() == 64,
                "pick-block respects the storage bus filter");
        reset();
        level.setBlock(BUS, ModBlocks.CABLE.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        check(
                pick() == WirelessBlockPick.Result.NETWORK && storage.getTotalStored() == 0,
                "ordinary cable connection directly exposes native BulkStorage to pick-block");
        reset();
        level.setBlock(BUS, Blocks.AIR.defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        check(
                pick() == WirelessBlockPick.Result.MISSING && storage.getTotalStored() == 64,
                "disconnected storage is no longer reachable by pick-block");
        level.setBlock(
                BUS,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST),
                3);
        bus = (StorageBusBlockEntity) level.getBlockEntity(BUS);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
    }

    private void targetValidation() {
        reset();
        check(
                WirelessBlockPick.pickBlock(player, TARGET.east(100)) == WirelessBlockPick.Result.REJECTED,
                "server rejects a target beyond normal block interaction reach");
        level.setBlock(TARGET, Blocks.AIR.defaultBlockState(), 2);
        check(
                pick() == WirelessBlockPick.Result.REJECTED && storage.getTotalStored() == 64,
                "air is not a resource request");
        reset();
        player.setGameMode(GameType.CREATIVE);
        check(
                pick() == WirelessBlockPick.Result.REJECTED && storage.getTotalStored() == 64,
                "creative keeps vanilla picking and never spends network items");
        player.setGameMode(GameType.SPECTATOR);
        check(pick() == WirelessBlockPick.Result.REJECTED, "spectators cannot extract from the network");
        reset();
        player.containerMenu = new BulkStorageMenu(280, player.getInventory(), storage);
        check(pick() == WirelessBlockPick.Result.REJECTED, "a request cannot mutate an already open container");
        reset();
        player.inventoryMenu.setCarried(new ItemStack(Items.IRON_INGOT));
        check(
                pick() == WirelessBlockPick.Result.REJECTED && storage.getTotalStored() == 64,
                "a carried cursor item blocks a forged world request");
        reset();
        BlockPos unloaded = new BlockPos(1_000_000, 120, 1_000_000);
        player.setPos(unloaded.getX() + .5, unloaded.getY(), unloaded.getZ() + 2.5);
        check(
                !level.isLoaded(unloaded)
                        && WirelessBlockPick.pickBlock(player, unloaded) == WirelessBlockPick.Result.REJECTED
                        && !level.isLoaded(unloaded),
                "target validation never force-loads an unloaded chunk");
        reset();
        ItemStack malformed = terminal();
        malformed.set(ModDataComponents.NETWORK_LINK.get(), new NetworkLinkData(CONTROLLER, "invalid id"));
        player.getInventory().setItem(TERMINAL_SLOT, malformed);
        check(pick() == WirelessBlockPick.Result.UNAVAILABLE, "malformed controller binding fails closed");
    }

    private void rollbackAndComponents() {
        reset();
        ItemStack named = new ItemStack(Items.COBBLESTONE);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Do not consume"));
        storage.restoreData(
                new BulkStorageData(
                        List.of(
                                new BulkStorageData.Cell(0, ItemResource.of(named), 64),
                                new BulkStorageData.Cell(1, ItemResource.of(Items.COBBLESTONE), 7))));
        check(
                pick() == WirelessBlockPick.Result.NETWORK
                        && player.getMainHandItem().getCount() == 7
                        && !player.getMainHandItem().has(DataComponents.CUSTOM_NAME)
                        && storage.getCellCount(0) == 64,
                "a plain world block never consumes or renames stored custom-component variants");
        reset();
        stock(new ItemStack(Items.COBBLESTONE), 4);
        int[] calls = {0};
        ResourceNetwork network = controller.getNetwork();
        var broken = new BrokenStorage(network, calls);
        network.addNode(broken);
        check(
                pick() == WirelessBlockPick.Result.MISSING && calls[0] == 1,
                "a later faulty storage handler is encountered after an earlier tentative extraction");
        check(
                storage.getTotalStored() == 4 && player.getMainHandItem().isEmpty(),
                "handler failure rolls back the network and cannot create a player stack");
        network.removeNode(broken);
        reset();
    }

    private void stackLimitsAndMachineData() {
        reset();
        level.setBlock(TARGET.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(TARGET, Blocks.OAK_SIGN.defaultBlockState(), 2);
        stock(new ItemStack(Items.OAK_SIGN), 20);
        check(
                pick() == WirelessBlockPick.Result.NETWORK
                        && player.getMainHandItem().getCount() == 16
                        && storage.getTotalStored() == 4,
                "block items with a 16-item stack limit never produce an oversized cursor or hotbar stack");
        reset();
        level.setBlock(TARGET, GeneratorFeature.BLOCK.get().defaultBlockState(), 2);
        stock(new ItemStack(GeneratorFeature.ITEM.get()), 2);
        check(
                pick() == WirelessBlockPick.Result.NETWORK
                        && player.getMainHandItem().getCount() == 1
                        && !player.getMainHandItem().has(GeneratorFeature.DATA.get())
                        && storage.getTotalStored() == 1,
                "machine pick takes one real frame and does not clone data or progress from the world");
        var state = level.getBlockState(TARGET);
        check(
                state.getCloneItemStack(TARGET, level, true, player).has(GeneratorFeature.DATA.get()),
                "explicit creative data-copy semantics remain available separately");
    }

    private void dimensionsAndRange() {
        reset();
        BlockPos farTarget = TARGET.east(100);
        level.getChunkAt(farTarget);
        level.setBlock(farTarget, Blocks.COBBLESTONE.defaultBlockState(), 2);
        player.setPos(farTarget.getX() + .5, farTarget.getY() - 1, farTarget.getZ() - 2.5);
        check(
                WirelessBlockPick.pickBlock(player, farTarget) == WirelessBlockPick.Result.UNAVAILABLE,
                "reachable world blocks do not bypass the terminal's controller range");
        level.setBlock(CONTROLLER.above(), ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        check(
                WirelessBlockPick.pickBlock(player, farTarget) == WirelessBlockPick.Result.NETWORK,
                "an installed transceiver grants the same extended access as the wireless terminal GUI");
        level.removeBlock(CONTROLLER.above(), false);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        reset();
        var nether = level.getServer().getLevel(Level.NETHER);
        nether.getChunkAt(TARGET);
        nether.setBlock(TARGET, Blocks.COBBLESTONE.defaultBlockState(), 2);
        var other = FakePlayerFactory.get(nether, new GameProfile(UUID.randomUUID(), "DimensionPick"));
        other.setGameMode(GameType.SURVIVAL);
        other.setPos(TARGET.getX() + .5, TARGET.getY() - 1, TARGET.getZ() - 2.5);
        other.getInventory().setItem(TERMINAL_SLOT, terminal());
        check(
                WirelessBlockPick.pickBlock(other, TARGET) == WirelessBlockPick.Result.UNAVAILABLE,
                "cross-dimension picking requires a dimensional transceiver");
        level.setBlock(CONTROLLER.above(), ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        check(
                WirelessBlockPick.pickBlock(other, TARGET) == WirelessBlockPick.Result.NETWORK
                        && other.getMainHandItem().is(Items.COBBLESTONE),
                "dimensional terminal authorization extracts from the linked dimension, not the viewed block");
        level.removeBlock(CONTROLLER.above(), false);
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
    }

    private void duplicateRequest() {
        reset();
        storage.restoreData(
                new BulkStorageData(
                        List.of(
                                new BulkStorageData.Cell(0, ItemResource.of(Items.COBBLESTONE), 64),
                                new BulkStorageData.Cell(1, ItemResource.of(Items.COBBLESTONE), 64))));
        WirelessBlockPick.handle(player, TARGET);
        check(player.getMainHandItem().getCount() == 64, "production packet handler can complete a valid request");
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), ItemStack.EMPTY);
        WirelessBlockPick.handle(player, TARGET);
        check(
                storage.getTotalStored() == 64 && player.getMainHandItem().isEmpty(),
                "a second request in the same server tick cannot extract another stack");
    }

    private final class BrokenStorage implements IStorageNode {
        private ResourceNetwork network;
        private final ResourceHandler<ItemResource> handler;

        private BrokenStorage(ResourceNetwork network, int[] calls) {
            this.network = network;
            handler =
                    new ResourceHandler<>() {
                        @Override
                        public int size() {
                            return 1;
                        }

                        @Override
                        public ItemResource getResource(int slot) {
                            return ItemResource.of(Items.COBBLESTONE);
                        }

                        @Override
                        public long getAmountAsLong(int slot) {
                            return 5;
                        }

                        @Override
                        public long getCapacityAsLong(int slot, ItemResource resource) {
                            return 64;
                        }

                        @Override
                        public boolean isValid(int slot, ItemResource resource) {
                            return false;
                        }

                        @Override
                        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                            return 0;
                        }

                        @Override
                        public int extract(
                                int slot, ItemResource resource, int amount, TransactionContext transaction) {
                            calls[0]++;
                            check(
                                    storage.getTotalStored() == 0,
                                    "earlier source is tentatively extracted before later failure");
                            throw new IllegalStateException("Deliberate later storage failure");
                        }
                    };
        }

        @Override
        public int getPriority() {
            return -100;
        }

        @Override
        public void setPriority(int priority) {}

        @Override
        public ResourceHandler<ItemResource> getItemHandler() {
            return handler;
        }

        @Override
        public ServerLevel getLevel() {
            return level;
        }

        @Override
        public BlockPos getBlockPos() {
            return STORAGE;
        }

        @Override
        public ResourceNetwork getNetwork() {
            return network;
        }

        @Override
        public void setNetwork(ResourceNetwork network) {
            this.network = network;
        }
    }
}
