package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.storage.client.BulkStorageScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Uses actual server menu packets and normal inventory clicks in the disposable client world. */
final class BulkStorageClientChecks {
    private static final BlockPos STORAGE_POS = new BlockPos(44, 100, 0);
    private static final BlockPos CONTROLLER_POS = STORAGE_POS.east();
    private static final BlockPos BUS_POS = STORAGE_POS.west();
    private static final int CLOSED_CELL = 53;
    private static final int MAX_CELL_CAPACITY = 4096;
    private static final int LAST_CELL_COUNT = 23;
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createBaseFixture() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.getChunkAt(STORAGE_POS);
                    level.removeBlock(STORAGE_POS, false);
                    level.removeBlock(CONTROLLER_POS, false);
                    level.removeBlock(BUS_POS, false);
                    level.setBlock(STORAGE_POS, BulkStorageFeature.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    player.connection.teleport(44.5, 100, -2.5, 0, 12);
                    player.openMenu((BulkStorageBlockEntity) level.getBlockEntity(STORAGE_POS), STORAGE_POS);
                });
    }

    void verifyBase() {
        var menu = menu();
        check(menu.getActiveSlots() == 27 && menu.getCellCapacity() == 64, "new storage starts like a 27-cell barrel");
        check(!menu.hasActiveNetwork() && !menu.isExposedToNetwork(), "unconnected storage reports standalone mode");
        check(menu.slots.size() == 90, "bulk storage separates 54 virtual cells and 36 real player slots");
        for (var slot : menu.slots) {
            check(
                    slot.x >= 0
                            && slot.x + 16 <= BulkStorageMenu.WIDTH
                            && slot.y >= 0
                            && slot.y + 16 <= BulkStorageMenu.HEIGHT,
                    "bulk storage inventory slot fits the screen: " + slot.index);
        }
    }

    void upgradeAndFill() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.setBlock(CONTROLLER_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    var controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER_POS);
                    List<Integer> levels = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
                    levels.set(DevelopmentAttribute.STORAGE_SLOTS.ordinal(), 3);
                    levels.set(DevelopmentAttribute.STORAGE_CELL_CAPACITY.ordinal(), 5);
                    var item = new ItemStack(ModBlocks.CONTROLLER.get());
                    item.set(ModDataComponents.CONTROLLER_DATA.get(), new ControllerData(levels, List.of(), 50_000));
                    controller.applyComponentsFromItemStack(item);
                    controller.serverTick();
                    NetworkGraph.rebuildNetwork(level, CONTROLLER_POS, controller.getNetwork());
                    var storage = (BulkStorageBlockEntity) level.getBlockEntity(STORAGE_POS);
                    try (var transaction = Transaction.openRoot()) {
                        storage.getItemHandler()
                                .insert(
                                        0,
                                        ItemResource.of(new ItemStack(Items.COBBLESTONE)),
                                        MAX_CELL_CAPACITY,
                                        transaction);
                        storage.getItemHandler()
                                .insert(1, ItemResource.of(new ItemStack(Items.DIAMOND)), 137, transaction);
                        storage.getItemHandler()
                                .insert(
                                        CLOSED_CELL,
                                        ItemResource.of(new ItemStack(Items.OAK_LOG)),
                                        LAST_CELL_COUNT,
                                        transaction);
                        transaction.commit();
                    }
                    server.getPlayerList().getPlayers().getFirst().openMenu(storage, STORAGE_POS);
                });
    }

    void verifyUpgraded() {
        var menu = menu();
        check(
                menu.getActiveSlots() == 54 && menu.getCellCapacity() == MAX_CELL_CAPACITY,
                "both independent controller branches reach the bulk storage through a normal node connection");
        check(
                menu.hasActiveNetwork() && menu.isExposedToNetwork(),
                "plain connection supplies both controller bonuses and item access");
        check(
                menu.getCellCount(0) == MAX_CELL_CAPACITY
                        && menu.getCellCount(1) == 137
                        && menu.getCellCount(CLOSED_CELL) == LAST_CELL_COUNT,
                "large cell quantities synchronize separately from item sample stacks");
        check(
                menu.slots.get(0).getItem().getCount() == 1,
                "4096 stored resources never become an oversized vanilla item stack on the client");
    }

    void clickCell(int cell) {
        var minecraft = Minecraft.getInstance();
        minecraft.gameMode.handleContainerInput(menu().containerId, cell, 0, ContainerInput.PICKUP, minecraft.player);
    }

    void verifyWithdrawal() {
        var menu = menu();
        check(
                menu.getCarried().is(Items.COBBLESTONE) && menu.getCarried().getCount() == 64,
                "real inventory click extracts only a legal vanilla stack to the cursor");
        check(
                menu.getCellCount(0) == MAX_CELL_CAPACITY - 64,
                "server withdrawal removes exactly the returned cursor stack");
    }

    void verifyRedeposit() {
        var menu = menu();
        check(
                menu.getCarried().isEmpty() && menu.getCellCount(0) == MAX_CELL_CAPACITY,
                "real inventory click redeposits the cursor stack without loss or duplication");
    }

    void attachStorageBus() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.setBlock(
                            BUS_POS,
                            ModBlocks.STORAGE_BUS
                                    .get()
                                    .defaultBlockState()
                                    .setValue(StorageBusBlock.FACING, Direction.EAST),
                            Block.UPDATE_ALL);
                    var controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER_POS);
                    NetworkGraph.rebuildNetwork(level, CONTROLLER_POS, controller.getNetwork());
                    server.getPlayerList()
                            .getPlayers()
                            .getFirst()
                            .openMenu((BulkStorageBlockEntity) level.getBlockEntity(STORAGE_POS), STORAGE_POS);
                });
    }

    void verifyBusAccess() {
        check(
                menu().hasActiveNetwork() && menu().isExposedToNetwork(),
                "storage bus preserves synchronized resource access and controller bonuses");
        check(
                menu().getCellCount(0) == MAX_CELL_CAPACITY,
                "connecting a storage bus does not consume stored resources");
    }

    void disconnectController() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.removeBlock(BUS_POS, false);
                    level.removeBlock(CONTROLLER_POS, false);
                    NetworkGraph.findControllerAndRebuild(level, STORAGE_POS);
                    server.getPlayerList()
                            .getPlayers()
                            .getFirst()
                            .openMenu((BulkStorageBlockEntity) level.getBlockEntity(STORAGE_POS), STORAGE_POS);
                });
    }

    void verifyDowngrade() {
        var menu = menu();
        check(
                menu.getActiveSlots() == 27
                        && menu.getCellCapacity() == 64
                        && !menu.hasActiveNetwork()
                        && !menu.isExposedToNetwork(),
                "disconnected storage returns to its baseline insertion limits without network access");
        check(
                menu.getCellCount(0) == MAX_CELL_CAPACITY && menu.getCellCount(CLOSED_CELL) == LAST_CELL_COUNT,
                "capacity loss preserves overfull and closed occupied cells on the client");
        check(menu.slots.get(CLOSED_CELL).hasItem(), "closed occupied cell remains visible for recovery");
    }

    void verifyClosedRecovery() {
        var menu = menu();
        check(
                menu.getCarried().is(Items.OAK_LOG) && menu.getCarried().getCount() == LAST_CELL_COUNT,
                "closed occupied cell can return its exact contents through an ordinary click");
        check(menu.getCellCount(CLOSED_CELL) == 0, "recovering a closed cell empties it exactly once");
    }

    private BulkStorageMenu menu() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.gui.screen() instanceof BulkStorageScreen,
                "registered bulk storage screen opens from server packet");
        check(minecraft.player.containerMenu instanceof BulkStorageMenu, "real bulk storage container is active");
        return (BulkStorageMenu) minecraft.player.containerMenu;
    }

    private void check(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
