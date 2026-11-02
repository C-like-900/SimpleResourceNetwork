package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.List;

/** Fires the actual NeoForge pick-key event and waits for the production request and vanilla inventory updates. */
final class NetworkBlockPickClientChecks {
    private static final BlockPos CONTROLLER = new BlockPos(50, 100, 0);
    private static final BlockPos STORAGE = CONTROLLER.east(2);
    private static final BlockPos TARGET = CONTROLLER.offset(0, 1, 5);
    private static final int TERMINAL_SLOT = 15;
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixture() {
        var minecraft = Minecraft.getInstance();
        minecraft.player.closeContainer();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (int x = -1; x <= 3; x++) {
                        for (int z = -1; z <= 6; z++) {
                            level.getChunkAt(CONTROLLER.offset(x, 0, z));
                            level.setBlock(CONTROLLER.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                        }
                    }
                    level.removeBlock(CONTROLLER, false);
                    level.removeBlock(STORAGE, false);
                    level.setBlock(CONTROLLER, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
                    level.setBlock(STORAGE, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
                    level.setBlock(
                            CONTROLLER.east(),
                            ModBlocks.STORAGE_BUS
                                    .get()
                                    .defaultBlockState()
                                    .setValue(StorageBusBlock.FACING, Direction.EAST),
                            3);
                    level.setBlock(TARGET, Blocks.COBBLESTONE.defaultBlockState(), 2);
                    var controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER);
                    controller.getEnergyStorage().setEnergyDirectly(50_000);
                    controller.serverTick();
                    NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
                    var storage = (BulkStorageBlockEntity) level.getBlockEntity(STORAGE);
                    storage.restoreData(
                            new BulkStorageData(
                                    List.of(new BulkStorageData.Cell(0, ItemResource.of(Items.COBBLESTONE), 64))));
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.closeContainer();
                    player.getInventory().clearContent();
                    player.inventoryMenu.setCarried(ItemStack.EMPTY);
                    player.setGameMode(GameType.SURVIVAL);
                    player.getInventory().setSelectedSlot(0);
                    var terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
                    terminal.set(
                            ModDataComponents.NETWORK_LINK.get(),
                            new NetworkLinkData(CONTROLLER, level.dimension().identifier().toString()));
                    player.getInventory().setItem(TERMINAL_SLOT, terminal);
                    player.inventoryMenu.broadcastChanges();
                    player.connection.teleport(50.5, 100, 2.5, 0, 2);
                });
    }

    void pressPick() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.gui.screen() == null && !minecraft.player.hasInfiniteMaterials(),
                "world pick fixture is survival with no screen open");
        check(
                minecraft.player.getInventory().getItem(TERMINAL_SLOT).is(ModItems.WIRELESS_TERMINAL.get()),
                "wireless terminal is synchronized in a main inventory slot instead of either hand");
        var event = event();
        NeoForge.EVENT_BUS.post(event);
        check(
                event.isCanceled() && !event.shouldSwingHand(),
                "registered pick-key event sends the network request and suppresses duplicate vanilla handling");
    }

    void verifyDeliveryAndRestock() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.player.getMainHandItem().is(Items.COBBLESTONE)
                        && minecraft.player.getMainHandItem().getCount() == 64,
                "production network request returns a real 64-item stack and selects it on the client hotbar");
        check(
                storage().getTotalStored() == 0,
                "source storage depletion reaches the client through normal block synchronization");
        check(
                minecraft.player.getInventory().getItem(TERMINAL_SLOT).is(ModItems.WIRELESS_TERMINAL.get()),
                "terminal stays in its original inventory slot after delivery");
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () ->
                        ((BulkStorageBlockEntity) server.overworld().getBlockEntity(STORAGE))
                                .restoreData(
                                        new BulkStorageData(
                                                List.of(
                                                        new BulkStorageData.Cell(
                                                                0, ItemResource.of(Items.COBBLESTONE), 50)))));
    }

    void pressExisting() {
        check(storage().getTotalStored() == 50, "existing-item test has synchronized independent network stock");
        pressPick();
    }

    void verifyExistingAndRemoveTerminal() {
        var minecraft = Minecraft.getInstance();
        check(
                storage().getTotalStored() == 50 && minecraft.player.getMainHandItem().getCount() == 64,
                "picking an existing inventory item leaves all independent network stock untouched");
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.getInventory().setItem(TERMINAL_SLOT, ItemStack.EMPTY);
                    player.inventoryMenu.broadcastChanges();
                });
    }

    void verifyVanillaFallback() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.player.getInventory().getItem(TERMINAL_SLOT).isEmpty(), "terminal removal is synchronized");
        var event = event();
        NeoForge.EVENT_BUS.post(event);
        check(!event.isCanceled(), "without a terminal the normal pick-block binding remains untouched");
        check(storage().getTotalStored() == 50, "vanilla fallback does not send an unwanted network extraction");
    }

    private InputEvent.InteractionKeyMappingTriggered event() {
        var minecraft = Minecraft.getInstance();
        minecraft.hitResult = new BlockHitResult(Vec3.atCenterOf(TARGET), Direction.NORTH, TARGET, false);
        return new InputEvent.InteractionKeyMappingTriggered(
                2, minecraft.options.keyPickItem, InteractionHand.MAIN_HAND);
    }

    private BulkStorageBlockEntity storage() {
        return (BulkStorageBlockEntity) Minecraft.getInstance().level.getBlockEntity(STORAGE);
    }

    private void check(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
