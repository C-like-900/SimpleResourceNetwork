package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkerItem;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkStorageEndpoint;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real graph checks keep controller membership separate from storage bus inventory exposure. */
final class NativeStorageNetworkChecks {
    private final ServerLevel level;
    private int checks;
    private int fixture;

    private NativeStorageNetworkChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new NativeStorageNetworkChecks(level);
        suite.storageModes(false);
        suite.storageModes(true);
        suite.vanillaDoesNotConduct();
        suite.malformedDevelopmentFailsClosed();
        suite.componentVariantsStayDistinct();
        suite.transceiverThroughBlockLinking();
        return suite.checks;
    }

    private void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError("Native storage graph: " + message);
        }
    }

    private void componentVariantsStayDistinct() {
        BlockPos origin = resetFixture();
        var controller = controller(origin);
        place(origin.east(), ModBlocks.CABLE.get().defaultBlockState());
        bus(origin.east(2), Direction.EAST);
        var storage =
                (BulkStorageBlockEntity) place(origin.east(3), BulkStorageFeature.BLOCK.get().defaultBlockState());
        NetworkGraph.rebuildNetwork(level, origin, controller.getNetwork());
        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Preserve this name"));
        try (var transaction = Transaction.openRoot()) {
            storage.getItemHandler().insert(0, ItemResource.of(named), 3, transaction);
            storage.getItemHandler().insert(1, ItemResource.of(Items.IRON_INGOT), 5, transaction);
            transaction.commit();
        }
        ItemStack plain = controller.getNetwork().extractItem(new ItemStack(Items.IRON_INGOT), 10, false);
        check(
                plain.getCount() == 5 && ItemStack.isSameItemSameComponents(plain, new ItemStack(Items.IRON_INGOT)),
                "plain withdrawal returns only the five plain items");
        check(
                storage.getCellCount(0) == 3 && storage.getResource(0).equals(ItemResource.of(named)),
                "a plain request leaves all named items and their data untouched");
        ItemStack custom = controller.getNetwork().extractItem(named, 4, false);
        check(
                custom.getCount() == 3 && ItemStack.isSameItemSameComponents(custom, named),
                "named withdrawal returns the exact variant without converting components");
        check(storage.getTotalStored() == 0, "separate variant withdrawals conserve the exact total");
    }

    private BlockPos resetFixture() {
        BlockPos origin = new BlockPos(-500 + fixture++ * 12, 120, -500);
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -2, -2), origin.offset(7, 2, 2))) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        return origin;
    }

    private BlockEntity place(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private ControllerBlockEntity controller(BlockPos pos) {
        var controller = (ControllerBlockEntity) place(pos, ModBlocks.CONTROLLER.get().defaultBlockState());
        List<Integer> levels = new ArrayList<>(ControllerData.EMPTY.levels());
        levels.set(DevelopmentAttribute.DRAWER_CAPACITY.ordinal(), 1);
        levels.set(DevelopmentAttribute.STORAGE_SLOTS.ordinal(), 3);
        levels.set(DevelopmentAttribute.STORAGE_CELL_CAPACITY.ordinal(), 5);
        ItemStack item = new ItemStack(ModItems.CONTROLLER.get());
        item.set(ModDataComponents.CONTROLLER_DATA.get(), new ControllerData(levels, List.of(), 50_000));
        controller.applyComponentsFromItemStack(item);
        controller.getNetwork().setActive(true);
        return controller;
    }

    private StorageBusBlockEntity bus(BlockPos pos, Direction facing) {
        return (StorageBusBlockEntity)
                place(pos, ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, facing));
    }

    private void storageModes(boolean bulk) {
        BlockPos origin = resetFixture();
        var controller = controller(origin);
        place(origin.east(), ModBlocks.CABLE.get().defaultBlockState());
        BlockPos target = origin.east(2);
        var endpoint =
                (INetworkStorageEndpoint)
                        place(
                                target,
                                bulk
                                        ? BulkStorageFeature.BLOCK.get().defaultBlockState()
                                        : ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        NetworkGraph.rebuildNetwork(level, origin, controller.getNetwork());
        ResourceNetwork network = controller.getNetwork();
        check(endpoint.getNetwork() == network, "ordinary cable grants native controller membership: " + bulk);
        check(network.getFunctionalNodeCount() == 1, "native endpoint counts for functional upkeep: " + bulk);
        check(capacity(endpoint) == (bulk ? 4096 : 8192), "cable applies controller capacity: " + bulk);
        if (endpoint instanceof BulkStorageBlockEntity storage) {
            check(storage.getActiveSlots() == 54, "cable applies all purchased bulk cells");
        }
        ItemResource iron = ItemResource.of(new ItemStack(Items.IRON_INGOT));
        try (Transaction transaction = Transaction.openRoot()) {
            check(endpoint.getItemHandler().insert(0, iron, 50, transaction) == 50, "native fixture stores fifty iron");
            transaction.commit();
        }
        // Native storage works directly through ordinary cable!
        check(network.isStorageExposed(level, target), "ordinary cable exposes native inventory: " + bulk);
        check(
                network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50
                        && network.getUpgradeResourceCount(new ItemStack(Items.IRON_INGOT)) == 50
                        && network.getMonitorItemCount(BuiltInRegistries.ITEM.getKey(Items.IRON_INGOT)) == 50,
                "cable-only native storage is visible to terminal, upgrades, and monitor: " + bulk);
        var machine =
                (MatterSynthesizerBlockEntity) place(origin.west(), GeneratorFeature.BLOCK.get().defaultBlockState());
        machine.selectSample(new ItemStack(Items.IRON_INGOT));
        machine.setNetwork(network);
        check(
                machine.donateFromNetwork() > 0 && amount(endpoint) < 50,
                "generator can consume cable-connected native storage contents");
        // Restore exact 50 iron for StorageBus filter & deduplication assertions.
        try (Transaction transaction = Transaction.openRoot()) {
            long missing = 50 - amount(endpoint);
            if (missing > 0) {
                endpoint.getItemHandler().insert(0, iron, (int) missing, transaction);
            }
            transaction.commit();
        }

        // Attaching a filtered StorageBus governs exposure with its filter without bypassing it.
        var denied = bus(target.above(), Direction.DOWN);
        denied.getFilterInventory().setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        NetworkGraph.rebuildNetwork(level, origin, network);
        check(network.isStorageExposed(level, target), "bus marks native inventory as physically exposed");
        assertHidden(network, target, "all buses reject iron");
        var allowed = bus(target.below(), Direction.UP);
        NetworkGraph.rebuildNetwork(level, origin, network);
        check(
                network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50,
                "later permitted bus exposes exactly one copy despite earlier denied alias");
        check(
                network.getUpgradeResourceCount(new ItemStack(Items.IRON_INGOT)) == 50,
                "upgrade count follows permitted bus without alias duplication");
        check(
                network.getMonitorItemCount(BuiltInRegistries.ITEM.getKey(Items.IRON_INGOT)) == 50,
                "monitor follows permitted bus without alias duplication");
        check(
                network.extractItem(new ItemStack(Items.IRON_INGOT), 7, true).getCount() == 7 && amount(endpoint) == 50,
                "simulated extraction through aliases rolls back");
        check(
                network.insertItem(new ItemStack(Items.IRON_INGOT, 3), false).isEmpty() && amount(endpoint) == 53,
                "permitted alias inserts even when earlier bus rejects the item");
        check(
                network.consumeUpgradeCost(List.of(new ItemStack(Items.IRON_INGOT, 3)), false)
                        && amount(endpoint) == 50,
                "real upgrade payment consumes native items through bus without duplication");
        allowed.getFilterInventory().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        denied.getFilterInventory().setStackInSlot(0, ItemStack.EMPTY);
        check(
                network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50,
                "simultaneous cable and two permitted buses never count native contents twice");

        level.setBlock(denied.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(allowed.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, origin, network);
        check(
                endpoint.getNetwork() == network
                        && capacity(endpoint) == (bulk ? 4096 : 8192)
                        && network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50,
                "removing buses seamlessly falls back to direct cable access and retains development");

        // Replace the cable by a bus: its front must enroll the endpoint without any second cable.
        bus(origin.east(), Direction.EAST);
        NetworkGraph.rebuildNetwork(level, origin, network);
        check(
                endpoint.getNetwork() == network && NetworkGraph.findController(level, target) == controller,
                "native bus front bridge is traversable in both directions");
        check(
                network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50
                        && capacity(endpoint) == (bulk ? 4096 : 8192),
                "bus-only attachment grants inventory access and development together");
        network.clear();
        ((BlockEntity) endpoint).onLoad();
        check(
                endpoint.getNetwork() == network && network.getStoredCount(new ItemStack(Items.IRON_INGOT)) == 50,
                "native load callback rebuilds a bus-only bridge");
        network.setActive(false);
        check(
                capacity(endpoint) == (bulk ? 64 : 2048) && network.getAllStoredItems().isEmpty(),
                "power loss reverts native bonuses and hides network contents");
        network.setActive(true);
        check(amount(endpoint) == 50, "power changes preserve every native item");
        var secondController = controller(target.east());
        NetworkGraph.rebuildNetwork(level, origin, network);
        check(
                controller.hasConflict()
                        && secondController.hasConflict()
                        && !network.isActive()
                        && endpoint.getNetwork() == null,
                "bus-front native bridge preserves multiple-controller conflict rules");
    }

    private void assertHidden(ResourceNetwork network, BlockPos target, String mode) {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        check(
                network.getAllStoredItems().isEmpty() && network.getStoredCount(iron) == 0,
                mode + " does not expose terminal/autocraft inventory");
        check(
                network.getUpgradeResourceCount(iron) == 0 && !network.consumeUpgradeCost(List.of(iron), false),
                mode + " does not expose upgrade payment inventory");
        check(
                network.getMonitorItemCount(BuiltInRegistries.ITEM.getKey(Items.IRON_INGOT)) == 0,
                mode + " does not expose monitor totals");
        check(
                network.extractItem(iron, 1, false).isEmpty() && network.insertItem(iron, false).getCount() == 1,
                mode + " cannot extract or insert iron");
    }

    private long amount(INetworkStorageEndpoint endpoint) {
        return endpoint.getItemHandler().getAmountAsLong(0);
    }

    private int capacity(INetworkStorageEndpoint endpoint) {
        if (endpoint instanceof StorageDrawerBlockEntity drawer) {
            return drawer.getCapacity();
        }
        return ((BulkStorageBlockEntity) endpoint).getCellCapacity();
    }

    private void vanillaDoesNotConduct() {
        BlockPos origin = resetFixture();
        var controller = controller(origin);
        bus(origin.east(), Direction.EAST);
        place(origin.east(2), Blocks.BARREL.defaultBlockState());
        place(origin.east(3), ModBlocks.CABLE.get().defaultBlockState());
        var other = controller(origin.east(4));
        NetworkGraph.rebuildNetwork(level, origin, controller.getNetwork());
        check(!controller.hasConflict() && !other.hasConflict(), "vanilla inventory cannot bridge two controllers");
        check(
                NetworkGraph.findController(level, origin.east(3)) == other,
                "controller lookup never crosses a vanilla inventory target");
    }

    private void malformedDevelopmentFailsClosed() {
        BlockPos pos = resetFixture();
        var controller = controller(pos);
        CompoundTag saved = controller.saveCustomOnly(level.registryAccess());
        CompoundTag development = saved.getCompoundOrEmpty("ControllerDevelopment");
        development.getCompoundOrEmpty("attributes").putInt("unknown_storage_upgrade", 5);
        controller.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                controller.getDevelopmentLevels().equals(ControllerData.EMPTY.levels())
                        && controller.getCraftingPatternSlots() == 9
                        && controller.getInterfaceBatchSize() == 4,
                "malformed keyed block data cannot receive legacy free capability upgrades");
    }

    private void transceiverThroughBlockLinking() {
        BlockPos origin = resetFixture();
        BlockPos firstPos = origin;
        BlockPos wallPos = origin.east(2);
        BlockPos secondPos = origin.east(5);
        var first =
                (WirelessTransceiverBlockEntity)
                        place(firstPos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());
        place(wallPos, Blocks.STONE.defaultBlockState());
        var second =
                (WirelessTransceiverBlockEntity)
                        place(secondPos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());

        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "RelayLinkTester"));
        player.setPos(origin.getX() + 0.5, origin.getY() - 1.12, origin.getZ() + 0.5);
        // Eye is at (origin.x + 0.5, origin.y + 0.5, origin.z + 0.5), looking straight +X through the stone wall.
        player.setYRot(-90.0F);
        player.setXRot(0.0F);

        ItemStack linker = new ItemStack(ModItems.NETWORK_LINKER.get());
        NetworkLinkData pending = new NetworkLinkData(firstPos, level.dimension().identifier().toString());
        linker.set(ModDataComponents.NETWORK_LINK.get(), pending);
        player.setItemInHand(InteractionHand.MAIN_HAND, linker);

        BlockPos aimed = NetworkLinkerItem.findAimedTransceiver(level, player, pending, 96.0);
        check(secondPos.equals(aimed), "through-block ray snaps onto second transceiver behind stone wall");

        // Looking straight up at air/non-transceiver returns null (never snaps to arbitrary blocks).
        player.setXRot(-90.0F);
        check(
                NetworkLinkerItem.findAimedTransceiver(level, player, pending, 96.0) == null,
                "linker ray returns null when not aiming at another transceiver");

        // Aim back at second transceiver through stone wall and invoke use() -> links cleanly!
        player.setXRot(0.0F);
        ((NetworkLinkerItem) linker.getItem()).use(level, player, InteractionHand.MAIN_HAND);
        check(
                first.hasTarget(level.dimension(), secondPos)
                        && second.hasTarget(level.dimension(), firstPos)
                        && !linker.has(ModDataComponents.NETWORK_LINK.get()),
                "network linker links two transceivers cleanly through solid blocks");
    }
}
