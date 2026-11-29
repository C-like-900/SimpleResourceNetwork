package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.AtomicResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.UUID;

/** Server integration checks for Network Gateway modes, vanilla hopper I/O, loop safety, and efficiency. */
final class GatewayChecks {
    private final ServerLevel level;
    private int nextFixture;
    private int checks;

    private GatewayChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new GatewayChecks(level);
        suite.extractAndInsertModesWithHoppers();
        suite.atomicProbeAndCacheInvalidation();
        suite.selfAndCrossNetworkLoopSafety();
        suite.controllerEfficiencyAndDrain();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Network Gateway: " + message);
        }
    }

    private final class Fixture {
        final BlockPos origin = new BlockPos(24_000 + nextFixture++ * 32, 140, 24_000);
        final ControllerBlockEntity controller;
        final NetworkGatewayBlockEntity gateway;
        final StorageBusBlockEntity bus;
        final BarrelBlockEntity barrel;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(origin.offset(-2, -2, -2), origin.offset(6, 3, 4))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(origin, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(origin);
            controller.getEnergyStorage().setEnergyDirectly(50_000);

            level.setBlock(origin.east(), GatewayFeature.BLOCK.get().defaultBlockState(), 3);
            gateway = (NetworkGatewayBlockEntity) level.getBlockEntity(origin.east());

            level.setBlock(
                    origin.west(),
                    ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.WEST),
                    3);
            bus = (StorageBusBlockEntity) level.getBlockEntity(origin.west());

            level.setBlock(origin.west(2), Blocks.BARREL.defaultBlockState(), 3);
            barrel = (BarrelBlockEntity) level.getBlockEntity(origin.west(2));

            NetworkGraph.rebuildNetwork(level, origin, controller.getNetwork());
            controller.getNetwork().setActive(true);

            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "GatewayTester"));
            player.setPos(origin.getX() + 1.5, origin.getY(), origin.getZ() + 1.5);
        }

        void toggleGatewayMode() {
            BlockPos gatewayPos = gateway.getBlockPos();
            BlockState state = level.getBlockState(gatewayPos);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(gatewayPos), Direction.UP, gatewayPos, false);
            state.useWithoutItem(level, player, hit);
        }

        void tickHopper(BlockPos hopperPos) {
            BlockState state = level.getBlockState(hopperPos);
            if (level.getBlockEntity(hopperPos) instanceof HopperBlockEntity hopper) {
                @SuppressWarnings("unchecked")
                BlockEntityTicker<HopperBlockEntity> ticker =
                        (BlockEntityTicker<HopperBlockEntity>)
                                state.getTicker(level, (BlockEntityType<HopperBlockEntity>) hopper.getType());
                if (ticker != null) {
                    ticker.tick(level, hopperPos, state, hopper);
                }
            }
        }
    }

    private void extractAndInsertModesWithHoppers() {
        var fixture = new Fixture();
        fixture.barrel.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        fixture.barrel.setItem(1, new ItemStack(Items.DIAMOND, 4));

        ResourceHandler<ItemResource> capability =
                level.getCapability(Capabilities.Item.BLOCK, fixture.gateway.getBlockPos(), Direction.DOWN);
        check(capability != null, "gateway exposes item capability on server");
        check(fixture.gateway.getMode() == GatewayMode.EXTRACT, "gateway starts in extract mode");
        check(capability.size() == 2, "extract mode exposes two distinct network resource slots");
        check(
                capability.getResource(0).matches(new ItemStack(Items.IRON_INGOT))
                        && capability.getAmountAsLong(0) == 10,
                "slot 0 reports exact iron count");
        check(
                capability.getResource(1).matches(new ItemStack(Items.DIAMOND)) && capability.getAmountAsLong(1) == 4,
                "slot 1 reports exact diamond count");

        ItemResource gold = ItemResource.of(new ItemStack(Items.GOLD_INGOT));
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.insert(0, gold, 4, tx) == 0, "extract mode rejects insertions");
            tx.commit();
        }
        check(fixture.controller.getNetwork().getStoredCount(new ItemStack(Items.GOLD_INGOT)) == 0, "no gold inserted");

        // Place a vanilla hopper below the gateway to pull items from the network.
        BlockPos extractHopperPos = fixture.gateway.getBlockPos().below();
        level.setBlock(
                extractHopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN), 3);
        for (int i = 0; i < 16; i++) {
            fixture.tickHopper(extractHopperPos);
        }
        HopperBlockEntity extractHopper = (HopperBlockEntity) level.getBlockEntity(extractHopperPos);
        check(
                extractHopper.getItem(0).is(Items.IRON_INGOT) && extractHopper.getItem(0).getCount() >= 1,
                "vanilla hopper pulls items out of network through gateway in extract mode");
        int remainingIron = fixture.barrel.getItem(0).getCount();
        check(
                remainingIron + extractHopper.getItem(0).getCount() == 10,
                "hopper extraction conserves exact item count");

        // Toggle via right-click to INSERT mode.
        fixture.toggleGatewayMode();
        check(fixture.gateway.getMode() == GatewayMode.INSERT, "right-click switches gateway to insert mode");
        check(capability.size() == 1 && capability.getResource(0).isEmpty(), "insert mode exposes one empty slot");
        try (Transaction tx = Transaction.openRoot()) {
            check(
                    capability.extract(0, ItemResource.of(new ItemStack(Items.DIAMOND)), 1, tx) == 0,
                    "insert mode rejects extractions");
            tx.commit();
        }

        // Place a vanilla hopper above the gateway pointing down to push gold into the network.
        BlockPos insertHopperPos = fixture.gateway.getBlockPos().above();
        level.setBlock(
                insertHopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN), 3);
        HopperBlockEntity insertHopper = (HopperBlockEntity) level.getBlockEntity(insertHopperPos);
        insertHopper.setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
        for (int i = 0; i < 16; i++) {
            fixture.tickHopper(insertHopperPos);
        }
        check(
                insertHopper.getItem(0).getCount() < 5
                        && fixture.controller.getNetwork().getStoredCount(new ItemStack(Items.GOLD_INGOT)) > 0,
                "vanilla hopper pushes items into network through gateway in insert mode");

        // Toggle back to EXTRACT mode.
        fixture.toggleGatewayMode();
        check(fixture.gateway.getMode() == GatewayMode.EXTRACT, "second right-click toggles back to extract mode");
    }

    private void atomicProbeAndCacheInvalidation() {
        var fixture = new Fixture();
        fixture.barrel.setItem(0, new ItemStack(Items.EMERALD, 32));
        ResourceHandler<ItemResource> capability =
                level.getCapability(Capabilities.Item.BLOCK, fixture.gateway.getBlockPos(), Direction.NORTH);
        long counted =
                AtomicResourcePayment.countMatching(
                        List.of(new AtomicResourcePayment.Source<>(capability, resource -> true)),
                        resource -> resource.matches(new ItemStack(Items.EMERALD)));
        check(counted == 32, "tentative drain via AtomicResourcePayment counts exact amount and updates tx delta");
        check(fixture.barrel.getItem(0).getCount() == 32, "tentative probe rolls back backing barrel");

        // Commit an extraction via gateway and verify cache invalidation.
        ItemResource emerald = ItemResource.of(new ItemStack(Items.EMERALD));
        try (Transaction tx = Transaction.openRoot()) {
            check(capability.extract(0, emerald, 12, tx) == 12, "committed extraction succeeds");
            tx.commit();
        }
        check(capability.getAmountAsLong(0) == 20, "committed extraction invalidates gateway snapshot cache");
    }

    private void selfAndCrossNetworkLoopSafety() {
        // 1. Same-network StorageBus facing its own NetworkGateway must be ignored.
        var sameNet = new Fixture();
        sameNet.barrel.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        BlockPos selfBusPos = sameNet.gateway.getBlockPos().east();
        level.setBlock(
                selfBusPos,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.WEST),
                3);
        // Connect the back (EAST) side of selfBus to sameNet's controller via cables.
        level.setBlock(sameNet.origin.north(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(sameNet.origin.north().east(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(sameNet.origin.north().east(2), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(sameNet.origin.north().east(3), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(selfBusPos.east(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        StorageBusBlockEntity selfBus = (StorageBusBlockEntity) level.getBlockEntity(selfBusPos);
        NetworkGraph.rebuildNetwork(level, sameNet.origin, sameNet.controller.getNetwork());
        check(
                selfBus.getNetwork() == sameNet.controller.getNetwork(),
                "selfBus is connected to the same network via its rear cable");
        check(selfBus.getItemHandler() == null, "storage bus refuses gateway belonging to the same network");
        check(
                sameNet.controller.getNetwork().getStoredCount(new ItemStack(Items.IRON_INGOT)) == 8,
                "same-network gateway does not double count");

        // 2. Two separate networks mutually bridged via StorageBus -> Gateway must not recurse infinitely.
        var netA = new Fixture();
        var netB = new Fixture();
        netA.barrel.setItem(0, new ItemStack(Items.COPPER_INGOT, 5));
        netB.barrel.setItem(0, new ItemStack(Items.LAPIS_LAZULI, 7));

        // Connect Net A's bus to Net B's gateway, and Net B's bus to Net A's gateway.
        BlockPos busAToB = netB.gateway.getBlockPos().south();
        level.setBlock(
                busAToB,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.NORTH),
                3);
        ((StorageBusBlockEntity) level.getBlockEntity(busAToB)).setNetwork(netA.controller.getNetwork());
        netA.controller.getNetwork().addNode((StorageBusBlockEntity) level.getBlockEntity(busAToB));

        BlockPos busBToA = netA.gateway.getBlockPos().south();
        level.setBlock(
                busBToA,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.NORTH),
                3);
        ((StorageBusBlockEntity) level.getBlockEntity(busBToA)).setNetwork(netB.controller.getNetwork());
        netB.controller.getNetwork().addNode((StorageBusBlockEntity) level.getBlockEntity(busBToA));

        List<ItemStack> itemsA = netA.controller.getNetwork().getAllStoredItems();
        check(!itemsA.isEmpty(), "mutually bridged networks terminate safely without StackOverflowError");
        check(!netB.controller.getNetwork().getGatewaySlots().isEmpty(), "gateway slot scan also terminates safely");
    }

    private void controllerEfficiencyAndDrain() {
        var fixture = new Fixture();
        check(
                fixture.controller.getNetwork().getGatewayCount() == 1
                        && fixture.controller.getNetwork().getGatewayDrain() == 16,
                "network tracks gateway count and 16 FE/t base gateway drain");
        fixture.controller.serverTick();
        // Functional nodes: gateway(1) + bus(1) = 2 -> 4 FE/t + gateway 16 FE/t = 20 FE/t.
        check(fixture.controller.getLastDrain() == 20, "controller includes gateway drain in tick upkeep");

        fixture.player.setGameMode(GameType.CREATIVE);
        var menu = new ControllerMenu(99, fixture.player.getInventory(), fixture.controller);
        fixture.player.containerMenu = menu;
        for (int levelIndex = 0; levelIndex < 5; levelIndex++) {
            int button = DevelopmentAttribute.GATEWAY_EFFICIENCY.ordinal() + ControllerMenu.UPGRADE_STRIDE * levelIndex;
            check(
                    menu.clickMenuButton(fixture.player, button)
                            && fixture.controller.getDevelopmentLevel(DevelopmentAttribute.GATEWAY_EFFICIENCY)
                                    == levelIndex + 1,
                    "controller menu purchases gateway efficiency level " + (levelIndex + 1));
        }
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        // At level 5, gatewayDiscount is 90% -> round(16 * 0.10) = 2 FE/t + 4 FE/t nodes = 6 FE/t.
        check(fixture.controller.getEffectiveGatewayDrain() == 2, "level 5 reduces 16 FE/t gateway drain by 90% to 2");
        fixture.controller.serverTick();
        check(fixture.controller.getLastDrain() == 6, "controller tick consumes reduced gateway drain");
    }
}
