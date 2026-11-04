package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledTopology;
import io.github.c_like_900.simpleresourcenetwork.entangled.ProviderAddress;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingSequence;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.List;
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
        suite.topAndBottomOrdinaryProviders();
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
        for (int i = 0; i < 9; i++) {
            BlockPos providerPos = source.east(i + 2).above();
            level.setBlock(providerPos.above(), Blocks.BARREL.defaultBlockState(), 3);
            level.setBlock(
                    providerPos,
                    ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.UP),
                    3);
            check(
                    ((CrafterBlockEntity) level.getBlockEntity(providerPos)).isEntangledProcessingProvider(),
                    "ordinary provider detects its green cable and delegates output collection");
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
        storage.refreshProviders();
        var available = storage.orderedEndpoints();
        check(
                available.size() == 8
                        && available.getFirst().orderIndex() == 1
                        && available.getLast().orderIndex() == 8,
                "pruning a destroyed earlier provider never renumbers fixed target indices");
        check(
                storage.providerRows().size() == 8
                        && storage.providerRows().stream().noneMatch(address -> address.pos().equals(second)),
                "a confirmed destroyed loaded provider disappears from the visible saved order");
        ItemStack[] retained = {new ItemStack(Items.IRON_INGOT)};
        PatternData missingTarget =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT)),
                        List.of(new ItemStack(Items.DIAMOND)),
                        true,
                        List.of(new PatternStep(PatternStep.Mode.INSERT, false, false, 0)));
        var sequence = new ProcessingSequence();
        check(
                !sequence.advance(
                                missingTarget,
                                available,
                                64,
                                new ProcessingSequence.Buffer() {
                                    @Override
                                    public ItemStack take(ItemStack sample, int amount) {
                                        return retained[0].split(amount);
                                    }

                                    @Override
                                    public void restore(ItemStack returned) {
                                        retained[0] = returned;
                                    }
                                })
                        && retained[0].getCount() == 1,
                "an explicit removed target fails closed and keeps its offered item instead of selecting another row");
        level.setBlock(second, missingState, 3);
        storage.refreshProviders();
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
        var provider = (CrafterBlockEntity) level.getBlockEntity(second);
        UUID owner = provider.processingOwner();
        provider.pulseForProcessing();
        check(
                provider.isEmittingRedstone()
                        && level.getBlockState(second).getSignal(level, second, Direction.DOWN) == 15,
                "processing pulse supplies full redstone power");
        var providerTag = provider.saveCustomOnly(level.registryAccess());
        provider.serverTick();
        provider.serverTick();
        check(!provider.isEmittingRedstone(), "ordinary provider ticks terminate its pulse while delegated");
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
                        && storage.orderedEndpoints().getFirst().providerPos().equals(savedOrder.getFirst().pos()),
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
        level.setBlock(
                source,
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        var storage = (EntangledPatternStorageBlockEntity) level.getBlockEntity(source);
        ProviderAddress unloaded = new ProviderAddress(level.dimension(), adjacent);
        ProviderAddress destroyed = new ProviderAddress(level.dimension(), source.west());
        var saved = storage.saveCustomOnly(level.registryAccess());
        saved.put(
                "EntangledProviderOrder",
                ProviderAddress.LIST_CODEC.encodeStart(NbtOps.INSTANCE, List.of(unloaded, destroyed)).getOrThrow());
        storage.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        storage.refreshProviders();
        check(
                storage.providerRows().equals(List.of(unloaded)) && storage.providerTargetNumber(unloaded) == 1,
                "cleanup removes confirmed loaded air but retains the unloaded supplier's stable identity");
        check(!level.isLoaded(adjacent), "provider-list cleanup never loads an unavailable supplier chunk");
    }

    private void topAndBottomOrdinaryProviders() {
        BlockPos source = new BlockPos(2_450, 130, 2_450);
        for (BlockPos position : BlockPos.betweenClosed(source.offset(-1, -3, -1), source.offset(6, 3, 1))) {
            level.getChunkAt(position);
            level.setBlock(position, Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(
                source,
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST),
                3);
        var storage = (EntangledPatternStorageBlockEntity) level.getBlockEntity(source);
        for (int x = 1; x <= 4; x++) {
            level.setBlock(source.east(x), EntangledFeature.CABLE_BLOCK.get().defaultBlockState(), 3);
        }
        BlockPos upper = source.east(2).above();
        BlockPos lower = source.east(3).below();
        level.setBlock(upper.above(), Blocks.FURNACE.defaultBlockState(), 3);
        level.setBlock(lower.below(), Blocks.FURNACE.defaultBlockState(), 3);
        level.setBlock(
                upper, ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.UP), 3);
        level.setBlock(
                lower, ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.DOWN), 3);
        storage.refreshProviders();
        var endpoints = storage.orderedEndpoints();
        check(
                endpoints.size() == 2
                        && endpoints.stream().anyMatch(endpoint -> endpoint.targetFace() == Direction.DOWN)
                        && endpoints.stream().anyMatch(endpoint -> endpoint.targetFace() == Direction.UP),
                "ordinary suppliers expose top and bottom machine faces through the green network");
        for (var endpoint : endpoints) {
            var provider = (CrafterBlockEntity) level.getBlockEntity(endpoint.providerPos());
            check(
                    provider.isEntangledProcessingProvider(),
                    "both vertical ordinary suppliers delegate to their source");
            var machine =
                    (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)
                            level.getBlockEntity(endpoint.targetPos());
            machine.setItem(2, new ItemStack(Items.IRON_INGOT));
            for (int tick = 0; tick < 25; tick++) {
                provider.serverTick();
            }
            check(
                    machine.getItem(2).getCount() == 1 && provider.getItem(0).isEmpty(),
                    "an ordinary green supplier cannot steal the central order's machine output while idle");
        }
        BlockPos legacy = source.east(4).above();
        level.setBlock(
                legacy,
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.UP),
                3);
        level.setBlock(legacy.above(), Blocks.BARREL.defaultBlockState(), 3);
        storage.refreshProviders();
        check(
                storage.orderedEndpoints().size() == 3,
                "legacy provider blocks remain readable beside ordinary suppliers in existing worlds");
    }
}
