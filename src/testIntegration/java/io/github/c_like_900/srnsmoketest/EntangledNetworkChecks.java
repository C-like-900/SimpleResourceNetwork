package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledTopology;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.UUID;

/** Real loaded block graph and serialization; actual recipe delivery is covered by processing runtime checks. */
final class EntangledNetworkChecks {
    private final ServerLevel level;
    private int checks;

    private EntangledNetworkChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new EntangledNetworkChecks(level);
        suite.nineTargetsAndPersistence();
        suite.loadedOnly();
        return suite.checks;
    }

    private void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError("Entangled network: " + message);
        }
    }

    private void nineTargetsAndPersistence() {
        BlockPos source = new BlockPos(2_300, 130, 2_300);
        for (BlockPos pos : BlockPos.betweenClosed(source.offset(-1, -1, -1), source.offset(11, 3, 1))) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(
                source,
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST),
                3);
        var storage = (EntangledPatternStorageBlockEntity) level.getBlockEntity(source);
        var returnHandler = level.getCapability(Capabilities.Item.BLOCK, source, Direction.WEST);
        check(
                returnHandler != null && returnHandler.size() == 9,
                "automation sees the nine-slot return buffer without exposing templates");
        for (int i = 1; i <= 10; i++) {
            level.setBlock(source.east(i), EntangledFeature.CABLE_BLOCK.get().defaultBlockState(), 3);
        }
        UUID owner = UUID.fromString("8c610b5c-ddaa-45cc-9962-3e14d5b0eade");
        for (int i = 0; i < 9; i++) {
            BlockPos providerPos = source.east(i + 2).above();
            level.setBlock(providerPos.above(), Blocks.BARREL.defaultBlockState(), 3);
            level.setBlock(
                    providerPos,
                    EntangledFeature.PROVIDER_BLOCK
                            .get()
                            .defaultBlockState()
                            .setValue(EntangledProviderBlock.FACING, Direction.UP),
                    3);
            ((EntangledProviderBlockEntity) level.getBlockEntity(providerPos)).setOwner(owner);
        }
        storage.refreshProviders();
        var endpoints = storage.orderedEndpoints();
        check(
                endpoints.size() == 9 && storage.providerRows().size() == 9,
                "all eight outer suppliers and central ninth target are represented");
        for (int i = 0; i < 9; i++) {
            var endpoint = endpoints.get(i);
            check(
                    endpoint.targetPos().equals(source.east(i + 2).above(2)) && endpoint.targetFace() == Direction.DOWN,
                    "target " + i + " uses its own attached pedestal face");
        }
        var second = endpoints.get(1).providerPos();
        check(
                storage.moveProvider(1, -1) && storage.orderedEndpoints().getFirst().providerPos().equals(second),
                "server reorder changes the first runtime candidate");
        var missingState = level.getBlockState(second);
        level.setBlock(second, Blocks.AIR.defaultBlockState(), 3);
        var available = storage.orderedEndpoints();
        check(
                available.size() == 8
                        && available.getFirst().orderIndex() == 1
                        && available.getLast().orderIndex() == 8,
                "an unavailable earlier provider never renumbers fixed target indices");
        level.setBlock(second, missingState, 3);
        ((EntangledProviderBlockEntity) level.getBlockEntity(second)).setOwner(owner);
        var savedOrder = storage.providerRows();
        storage.getPatternInventory().setStackInSlot(107, new ItemStack(ModItems.CRAFTING_PATTERN.get()));
        storage.getReturnInventory().setStackInSlot(8, new ItemStack(Items.DIAMOND, 3));
        var saved = storage.saveCustomOnly(level.registryAccess());
        storage.moveProvider(0, 1);
        storage.getPatternInventory().setStackInSlot(107, ItemStack.EMPTY);
        storage.getReturnInventory().setStackInSlot(8, ItemStack.EMPTY);
        storage.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        storage.refreshProviders();
        check(storage.providerRows().equals(savedOrder), "save/load keeps configured provider priority");
        check(
                storage.getPatternInventory().getSlots() == 108
                        && storage.getPatternInventory().getStackInSlot(107).is(ModItems.CRAFTING_PATTERN.get()),
                "the 108th template survives ordinary BE persistence");
        check(
                storage.getReturnInventory().getStackInSlot(8).getCount() == 3,
                "the ninth return slot survives ordinary BE persistence");
        var provider = (EntangledProviderBlockEntity) level.getBlockEntity(second);
        provider.pulseForProcessing();
        check(
                level.getBlockState(second).getValue(EntangledProviderBlock.POWERED)
                        && level.getBlockState(second).getSignal(level, second, Direction.DOWN) == 15,
                "processing pulse supplies full redstone power");
        check(
                level.getBlockTicks().hasScheduledTick(second, EntangledFeature.PROVIDER_BLOCK.get()),
                "pulse termination is a scheduled block tick");
        var providerTag = provider.saveCustomOnly(level.registryAccess());
        provider.setOwner(new UUID(0, 0));
        provider.loadWithComponents(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), providerTag));
        check(provider.processingOwner().equals(owner), "provider identity survives serialization");
        // A black/orange conductor at the only front entrance must not carry the green graph.
        level.setBlock(source.east(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        storage.refreshProviders();
        check(
                storage.orderedEndpoints().isEmpty() && storage.providerRows().equals(savedOrder),
                "black cable cannot conduct green routes and disconnection retains configured order");
        level.setBlock(source.east(), ModBlocks.CRAFTING_CABLE.get().defaultBlockState(), 3);
        storage.refreshProviders();
        check(storage.orderedEndpoints().isEmpty(), "orange cable cannot conduct green routes");
        level.setBlock(source.east(), EntangledFeature.CABLE_BLOCK.get().defaultBlockState(), 3);
        storage.refreshProviders();
        check(
                storage.orderedEndpoints().size() == 9
                        && storage.orderedEndpoints().getFirst().providerPos().equals(second),
                "reconnection restores all nine targets without losing order");
    }

    private void loadedOnly() {
        BlockPos source = new BlockPos(30_015, 130, 30_000);
        level.getChunkAt(source);
        BlockPos adjacent = source.east();
        check(!level.isLoaded(adjacent), "unloaded fixture entrance begins outside the loaded chunk");
        check(
                EntangledTopology.scan(level, source, Direction.EAST).isEmpty(),
                "an unloaded front entrance yields no endpoint");
        check(!level.isLoaded(adjacent), "topology lookup does not force-load the entrance chunk");
    }
}
