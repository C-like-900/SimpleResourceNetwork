package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingEndpoint;
import io.github.c_like_900.simpleresourcenetwork.processing.ProcessingSequence;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Real one-slot pedestals and game-mode interactions exercise routing, persistence and the cycle barrier. */
public final class ProcessingSequenceChecks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("srn_smoke_test");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "srn_smoke_test");
    private static final DeferredBlock<PedestalBlock> PEDESTAL =
            BLOCKS.registerBlock("processing_pedestal", PedestalBlock::new, properties -> properties.strength(1));
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PedestalEntity>> PEDESTAL_ENTITY =
            ENTITIES.register(
                    "processing_pedestal", () -> new BlockEntityType<>(PedestalEntity::new, Set.of(PEDESTAL.get())));
    private final ServerLevel level;
    private int checks;
    private int nextFixture;

    private ProcessingSequenceChecks(ServerLevel level) {
        this.level = level;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
    }

    public static int run(ServerLevel level) {
        var suite = new ProcessingSequenceChecks(level);
        suite.nineOrderedInputsAndSavedBarrier();
        suite.firstFitAndReordering();
        suite.partialQuantityAndOutputBarrier();
        suite.failedInteractionAndLeftClick();
        suite.separateRedstonePulses();
        suite.actualCrafterReservationAndOutputAccounting();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Processing sequence: " + message);
        }
    }

    private final class Fixture {
        final BlockPos source;
        final UUID owner;
        final EntangledPatternStorageBlockEntity storage;
        final List<PedestalEntity> pedestals = new ArrayList<>();
        final List<BlockPos> providers = new ArrayList<>();

        Fixture() {
            source = new BlockPos(5_000 + nextFixture++ * 32, 140, 5_000);
            owner = UUID.nameUUIDFromBytes(("ProcessingChecks:" + source).getBytes(StandardCharsets.UTF_8));
            for (BlockPos pos : BlockPos.betweenClosed(source.offset(-4, -1, -1), source.offset(11, 3, 1))) {
                level.getChunkAt(pos);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(
                    source,
                    EntangledFeature.STORAGE_BLOCK
                            .get()
                            .defaultBlockState()
                            .setValue(CrafterBlock.FACING, Direction.EAST),
                    3);
            storage = (EntangledPatternStorageBlockEntity) level.getBlockEntity(source);
            for (int distance = 1; distance <= 10; distance++) {
                level.setBlock(source.east(distance), EntangledFeature.CABLE_BLOCK.get().defaultBlockState(), 3);
            }
            for (int i = 0; i < 9; i++) {
                BlockPos provider = source.east(i + 2).above();
                BlockPos target = provider.above();
                level.setBlock(target, PEDESTAL.get().defaultBlockState(), 3);
                pedestals.add((PedestalEntity) level.getBlockEntity(target));
                level.setBlock(
                        provider,
                        EntangledFeature.PROVIDER_BLOCK
                                .get()
                                .defaultBlockState()
                                .setValue(EntangledProviderBlock.FACING, Direction.UP),
                        3);
                ((EntangledProviderBlockEntity) level.getBlockEntity(provider)).setOwner(owner);
                providers.add(provider);
            }
            storage.refreshProviders();
        }

        List<ProcessingEndpoint> endpoints() {
            return storage.orderedEndpoints();
        }

        PedestalEntity center() {
            return pedestals.get(8);
        }

        void configureCenter() {
            center().behavior = Behavior.CENTER;
            center().prerequisites = pedestals.subList(0, 8).stream().map(BlockEntity::getBlockPos).toList();
        }

        long filledOuter() {
            return pedestals.subList(0, 8).stream().filter(p -> !p.isEmpty()).count();
        }
    }

    private static PatternData nineInputPattern() {
        List<ItemStack> inputs = new ArrayList<>();
        List<PatternStep> steps = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            inputs.add(new ItemStack(Items.IRON_INGOT));
            steps.add(PatternStep.DEFAULT);
        }
        inputs.add(new ItemStack(Items.BLAZE_POWDER));
        steps.add(new PatternStep(PatternStep.Mode.RIGHT_CLICK, true, false, 8));
        return new PatternData(inputs, List.of(new ItemStack(Items.DIAMOND)), true, steps);
    }

    private record Restored(ProcessingSequence sequence, OwnedBuffer buffer) {}

    private Restored roundTrip(ProcessingSequence sequence, OwnedBuffer buffer) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        sequence.save(output);
        output.store("OwnedIngredients", ItemStack.CODEC.listOf(0, 81), buffer.snapshot());
        var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult());
        var restored = new ProcessingSequence();
        restored.load(input);
        return new Restored(
                restored, new OwnedBuffer(input.read("OwnedIngredients", ItemStack.CODEC.listOf(0, 81)).orElseThrow()));
    }

    private void nineOrderedInputsAndSavedBarrier() {
        var fixture = new Fixture();
        fixture.configureCenter();
        PatternData pattern = nineInputPattern();
        ProcessingSequence sequence = new ProcessingSequence();
        OwnedBuffer buffer =
                new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT, 8), new ItemStack(Items.BLAZE_POWDER)));
        check(fixture.endpoints().size() == 9, "the runtime receives nine real ordered provider faces");
        for (int i = 0; i < 8; i++) {
            check(
                    sequence.advance(pattern, fixture.endpoints(), 64, buffer),
                    "outer pedestal step " + (i + 1) + " accepts exactly one input");
            check(
                    sequence.inputIndex() == i + 1 && fixture.filledOuter() == i + 1 && fixture.center().useCalls == 0,
                    "step " + (i + 1) + " cannot overtake the earlier pedestals or trigger the center");
            if (i == 3) {
                var restored = roundTrip(sequence, buffer);
                sequence = restored.sequence();
                buffer = restored.buffer();
                check(
                        sequence.inputIndex() == 4 && buffer.total() == 5,
                        "save/load resumes at the fifth input with exactly the five remaining owned items");
            }
        }
        // The first supplier goes away after its pedestal was filled; explicit target 9 must keep its original index.
        level.setBlock(fixture.providers.getFirst(), Blocks.AIR.defaultBlockState(), 3);
        fixture.storage.refreshProviders();
        check(
                fixture.endpoints().size() == 8 && fixture.endpoints().getLast().orderIndex() == 8,
                "removing an earlier supplier does not renumber target 9");
        var actor = FakePlayerFactory.get(level, new GameProfile(fixture.owner, "[SRN]"));
        actor.getInventory().setSelectedSlot(3);
        actor.getInventory().setItem(3, new ItemStack(Items.GOLD_INGOT, 7));
        actor.setShiftKeyDown(true);
        var actorPosition = actor.position();
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer),
                "the ninth step executes an actual server-side right click");
        check(
                fixture.center().useCalls == 1
                        && fixture.center().getItem(0).is(Items.DIAMOND)
                        && fixture.filledOuter() == 0
                        && buffer.total() == 0,
                "center click consumes the trigger and eight pedestal inputs and creates one real output");
        check(
                fixture.center().sawFakePlayer
                        && fixture.center().sawServerThread
                        && fixture.owner.equals(fixture.center().actor),
                "the game-mode click uses the provider's fake-player identity on the server thread");
        check(
                actor.getInventory().getSelectedSlot() == 3
                        && actor.getInventory().getItem(3).getCount() == 7
                        && actor.getInventory().getItem(3).is(Items.GOLD_INGOT)
                        && actor.isShiftKeyDown()
                        && actor.position().equals(actorPosition),
                "the interaction restores the cached actor's selected slot, inventory, sneak state and position");
        BlockPos centerProvider = fixture.providers.get(8);
        check(
                level.getBlockState(centerProvider).getValue(EntangledProviderBlock.POWERED)
                        && level.getBlockState(centerProvider).getSignal(level, centerProvider, Direction.DOWN) == 15
                        && EntangledProviderBlockEntity.PULSE_TICKS == 4
                        && level.getBlockTicks()
                                .hasScheduledTick(centerProvider, EntangledFeature.PROVIDER_BLOCK.get()),
                "the completed click starts a full-strength scheduled four-tick provider pulse");
        var waiting = roundTrip(sequence, buffer);
        sequence = waiting.sequence();
        buffer = waiting.buffer();
        check(sequence.awaitingOutput(), "the output barrier survives serialization");
        for (int retry = 0; retry < 3; retry++) {
            check(
                    !sequence.advance(pattern, fixture.endpoints(), 64, buffer) && fixture.center().useCalls == 1,
                    "waiting for output never resubmits the center click");
        }
        check(
                sequence.receive(1) == 1 && !sequence.isActive(),
                "exactly one received output completes this single cycle");
    }

    private void firstFitAndReordering() {
        var fixture = new Fixture();
        fixture.pedestals.getFirst().setItem(0, new ItemStack(Items.DIRT));
        var pattern = new PatternData(List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.DIAMOND), true);
        var sequence = new ProcessingSequence();
        var buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT)));
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && fixture.pedestals.getFirst().getItem(0).is(Items.DIRT)
                        && fixture.pedestals.get(1).getItem(0).is(Items.IRON_INGOT)
                        && fixture.pedestals.get(2).isEmpty()
                        && buffer.total() == 0,
                "INSERT skips the full first supplier, fills the second and leaves later targets untouched");
        fixture.pedestals.get(1).clearContent();
        fixture.storage.moveProvider(2, -1);
        fixture.storage.moveProvider(1, -1);
        sequence.reset();
        buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT)));
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && fixture.pedestals.get(2).getItem(0).is(Items.IRON_INGOT)
                        && fixture.pedestals.get(1).isEmpty(),
                "changing GUI priority changes the first accepting runtime target");
    }

    private void partialQuantityAndOutputBarrier() {
        var fixture = new Fixture();
        var step = new PatternStep(PatternStep.Mode.INSERT, false, false, 0);
        var pattern =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT, 3)),
                        List.of(new ItemStack(Items.DIAMOND, 2)),
                        true,
                        List.of(step));
        ProcessingSequence sequence = new ProcessingSequence();
        OwnedBuffer buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT, 3)));
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && sequence.inputIndex() == 0
                        && buffer.total() == 2,
                "one-slot capacity commits only one of a three-item input");
        check(
                !sequence.advance(pattern, fixture.endpoints(), 64, buffer) && buffer.total() == 2,
                "a full fixed target preserves the entire unaccepted remainder");
        var restored = roundTrip(sequence, buffer);
        sequence = restored.sequence();
        buffer = restored.buffer();
        for (int consumed = 1; consumed < 3; consumed++) {
            fixture.pedestals.getFirst().clearContent();
            check(
                    sequence.advance(pattern, fixture.endpoints(), 64, buffer),
                    "machine consumption admits the next reserved item");
        }
        check(
                sequence.awaitingOutput() && buffer.total() == 0 && sequence.inputIndex() == 1,
                "saved partial delivery resumes without reinserting an already committed item");
        check(
                sequence.receive(1) == 1 && sequence.awaitingOutput(),
                "one of two outputs keeps the cycle barrier closed");
        restored = roundTrip(sequence, buffer);
        sequence = restored.sequence();
        check(
                sequence.receive(64) == 1 && !sequence.isActive() && sequence.receive(64) == 0,
                "a stack of 64 acknowledges only the one pending output, never 64 new cycles");
    }

    private void failedInteractionAndLeftClick() {
        var fixture = new Fixture();
        fixture.pedestals.getFirst().behavior = Behavior.FAIL;
        var right = new PatternStep(PatternStep.Mode.RIGHT_CLICK, true, false, 0);
        var pattern =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.DIRT, 2)),
                        List.of(new ItemStack(Items.DIAMOND)),
                        true,
                        List.of(right, PatternStep.DEFAULT));
        ProcessingSequence sequence = new ProcessingSequence();
        OwnedBuffer buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.DIRT, 2)));
        check(
                !sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && sequence.hasFailed()
                        && buffer.total() == 5,
                "a throwing world interaction halts and preserves the offered item plus all later ingredients");
        check(
                !level.getBlockState(fixture.providers.getFirst()).getValue(EntangledProviderBlock.POWERED),
                "a failed action does not emit its success pulse");
        var restored = roundTrip(sequence, buffer);
        check(
                restored.sequence().hasFailed()
                        && !restored.sequence().advance(pattern, fixture.endpoints(), 64, restored.buffer())
                        && fixture.pedestals.getFirst().useCalls == 1
                        && restored.buffer().total() == 5,
                "a saved failed action never retries an unknown world effect or loses reserved ingredients");
        fixture.pedestals.getFirst().behavior = Behavior.PEDESTAL;
        var left = new PatternStep(PatternStep.Mode.LEFT_CLICK, true, true, 0);
        pattern =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT)),
                        List.of(new ItemStack(Items.DIAMOND)),
                        true,
                        List.of(left));
        sequence = new ProcessingSequence();
        buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT)));
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && fixture.pedestals.getFirst().getItem(0).is(Items.IRON_INGOT)
                        && fixture.pedestals.getFirst().sawSneaking
                        && buffer.total() == 0,
                "LEFT_CLICK dispatches the real block attack with its held item and configured sneak state");
    }

    private void separateRedstonePulses() {
        Fixture fixture = new Fixture();
        PatternStep pulse = new PatternStep(PatternStep.Mode.INSERT, true, false, 0);
        PatternData pattern =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT)),
                        List.of(new ItemStack(Items.DIAMOND)),
                        true,
                        List.of(pulse, pulse));
        ProcessingSequence sequence = new ProcessingSequence();
        OwnedBuffer buffer = new OwnedBuffer(List.of(new ItemStack(Items.IRON_INGOT, 2)));
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer),
                "first pulse follows the first committed input");
        fixture.pedestals.getFirst().clearContent();
        var saved = roundTrip(sequence, buffer);
        sequence = saved.sequence();
        buffer = saved.buffer();
        check(
                !sequence.advance(pattern, fixture.endpoints(), 64, buffer) && buffer.total() == 1,
                "a persisted pulse blocks the next input without consuming its item");
        for (int tick = 0; tick < 4; tick++) {
            tickFixture(fixture);
        }
        check(
                !level.getBlockState(fixture.providers.getFirst()).getValue(EntangledProviderBlock.POWERED)
                        && !sequence.advance(pattern, fixture.endpoints(), 64, buffer),
                "a complete low tick separates consecutive signals");
        tickFixture(fixture);
        check(
                sequence.advance(pattern, fixture.endpoints(), 64, buffer)
                        && level.getBlockState(fixture.providers.getFirst()).getValue(EntangledProviderBlock.POWERED)
                        && buffer.total() == 0,
                "the second input produces a distinct rising edge on the same supplier");
    }

    private void actualCrafterReservationAndOutputAccounting() {
        var fixture = new Fixture();
        fixture.configureCenter();
        level.setBlock(fixture.source.west(), ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        var controller = (ControllerBlockEntity) level.getBlockEntity(fixture.source.west());
        level.setBlock(
                fixture.source.west(2),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.WEST),
                3);
        level.setBlock(fixture.source.west(3), Blocks.BARREL.defaultBlockState(), 3);
        var stock = (Container) level.getBlockEntity(fixture.source.west(3));
        stock.setItem(0, new ItemStack(Items.IRON_INGOT, 16));
        stock.setItem(1, new ItemStack(Items.BLAZE_POWDER, 2));
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);
        PatternData base = nineInputPattern();
        PatternData pattern =
                new PatternData(base.inputs(), List.of(new ItemStack(Items.DIAMOND, 2)), true, base.steps());
        fixture.center().outputCount = 2;
        ItemStack template = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(template, pattern);
        fixture.storage.getPatternInventory().setStackInSlot(0, template);
        check(
                fixture.storage.getNetwork() == controller.getNetwork() && fixture.storage.startCraft(pattern, 2),
                "the actual central crafter joins the black network and starts a two-cycle ordered job");
        check(
                count(stock, new ItemStack(Items.IRON_INGOT)) == 8
                        && count(stock, new ItemStack(Items.BLAZE_POWDER)) == 1,
                "ordered processing reserves exactly one cycle and leaves the next cycle in network storage");
        var returnHandler = level.getCapability(Capabilities.Item.BLOCK, fixture.source, Direction.UP);
        check(returnHandler != null, "central return slots expose the modern item capability");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    returnHandler.insert(0, ItemResource.of(Items.DIAMOND), 64, transaction) == 64,
                    "simulation can provisionally insert a full stack into return slots");
        }
        check(
                fixture.storage.getItem(0).isEmpty()
                        && fixture.storage.getRemainingCount() == 2
                        && count(stock, new ItemStack(Items.DIAMOND)) == 0,
                "aborted return transfer changes neither storage nor cycle progress");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    returnHandler.insert(0, ItemResource.of(Items.DIAMOND), 64, transaction) == 64,
                    "real return transfer owns exactly the inserted stack");
            transaction.commit();
        }
        check(
                fixture.storage.getItem(0).getCount() == 64,
                "committed return transfer keeps items in the actual slot until the server drains it");
        tickFixture(fixture);
        check(
                fixture.storage.isBusy() && fixture.storage.getRemainingCount() == 2,
                "an unsolicited matching stack before submission cannot finish or advance a job");
        for (int tick = 0; tick < 600 && fixture.filledOuter() < 4; tick++) {
            tickFixture(fixture);
        }
        check(
                fixture.filledOuter() == 4 && fixture.center().useCalls == 0,
                "actual crafter ticks expose four completed ordered inputs before the center action");
        var saved = fixture.storage.saveCustomOnly(level.registryAccess());
        fixture.storage.loadWithComponents(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        for (int tick = 0; tick < 600 && fixture.center().useCalls == 0; tick++) {
            tickFixture(fixture);
        }
        check(
                fixture.center().useCalls == 1
                        && fixture.center().getItem(0).is(Items.DIAMOND)
                        && fixture.storage.getRemainingCount() == 2,
                "actual crafter save/load continues the fifth input and submits the center exactly once");
        // Model an external transport returning a mixed batch: one pending result and 63 surplus matching items.
        fixture.center().clearContent();
        fixture.storage.receiveCraftedOutput(new ItemStack(Items.DIAMOND));
        check(fixture.storage.getRemainingCount() == 2, "one of two primary outputs cannot finish the cycle");
        var partial = fixture.storage.saveCustomOnly(level.registryAccess());
        fixture.storage.loadWithComponents(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), partial));
        fixture.storage.receiveCraftedOutput(new ItemStack(Items.DIAMOND, 64));
        check(
                fixture.storage.isBusy() && fixture.storage.getRemainingCount() == 1,
                "saved partial output plus a stack of 64 finishes only the submitted first cycle");
        for (int tick = 0; tick < 1_200 && fixture.storage.isBusy(); tick++) {
            tickFixture(fixture);
        }
        check(
                !fixture.storage.isBusy() && fixture.center().useCalls == 2 && fixture.filledOuter() == 0,
                "the remaining cycle reserves new ingredients, runs all nine steps and collects its actual output");
        check(
                count(stock, new ItemStack(Items.IRON_INGOT)) == 0
                        && count(stock, new ItemStack(Items.BLAZE_POWDER)) == 0
                        && count(stock, new ItemStack(Items.DIAMOND)) == 131,
                "all eighteen inputs are consumed while both externally returned stacks and the final real output are"
                        + " conserved");
        check(
                fixture.storage.getPatternInventory().getStackInSlot(0).is(ModItems.CRAFTING_PATTERN.get()),
                "running and restoring processing jobs never consumes the installed template");
    }

    private void tickFixture(Fixture fixture) {
        // Manual BE ticks need the same clock and falling pulse edges as actual server ticks.
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(level.getGameTime() + 1);
        for (BlockPos position : fixture.providers) {
            if (level.getBlockEntity(position) instanceof EntangledProviderBlockEntity provider) {
                provider.finishPulse();
            }
        }
        fixture.storage.serverTick();
    }

    private static int count(Container container, ItemStack sample) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, sample)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static final class OwnedBuffer implements ProcessingSequence.Buffer {
        private final List<ItemStack> items = new ArrayList<>();

        OwnedBuffer(List<ItemStack> initial) {
            initial.forEach(stack -> items.add(stack.copy()));
        }

        @Override
        public ItemStack take(ItemStack sample, int amount) {
            ItemStack result = ItemStack.EMPTY;
            for (ItemStack stack : items) {
                if (amount <= 0) {
                    break;
                }
                if (!ItemStack.isSameItemSameComponents(stack, sample)) {
                    continue;
                }
                int moved = Math.min(amount, stack.getCount());
                if (result.isEmpty()) {
                    result = stack.copyWithCount(moved);
                } else {
                    result.grow(moved);
                }
                stack.shrink(moved);
                amount -= moved;
            }
            items.removeIf(ItemStack::isEmpty);
            return result;
        }

        @Override
        public void restore(ItemStack stack) {
            if (!stack.isEmpty()) {
                items.add(stack.copy());
            }
        }

        int total() {
            return items.stream().mapToInt(ItemStack::getCount).sum();
        }

        List<ItemStack> snapshot() {
            return items.stream().map(ItemStack::copy).toList();
        }
    }

    private enum Behavior {
        PEDESTAL,
        CENTER,
        FAIL
    }

    private static final class PedestalBlock extends Block implements EntityBlock {
        PedestalBlock(Properties properties) {
            super(properties);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new PedestalEntity(pos, state);
        }

        @Override
        protected InteractionResult useItemOn(
                ItemStack stack,
                BlockState state,
                Level level,
                BlockPos pos,
                Player player,
                InteractionHand hand,
                BlockHitResult hit) {
            return level.getBlockEntity(pos) instanceof PedestalEntity pedestal
                    ? pedestal.interact(player, stack)
                    : InteractionResult.PASS;
        }

        @Override
        protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
            if (level.getBlockEntity(pos) instanceof PedestalEntity pedestal) {
                pedestal.interact(player, player.getMainHandItem());
            }
        }
    }

    private static final class PedestalEntity extends BlockEntity implements Container {
        private ItemStack item = ItemStack.EMPTY;
        private Behavior behavior = Behavior.PEDESTAL;
        private List<BlockPos> prerequisites = List.of();
        private int useCalls;
        private int outputCount = 1;
        private UUID actor;
        private boolean sawFakePlayer;
        private boolean sawServerThread;
        private boolean sawSneaking;

        PedestalEntity(BlockPos pos, BlockState state) {
            super(PEDESTAL_ENTITY.get(), pos, state);
        }

        InteractionResult interact(Player player, ItemStack offered) {
            if (level == null || level.isClientSide() || offered.isEmpty()) {
                return InteractionResult.PASS;
            }
            if (behavior == Behavior.FAIL) {
                useCalls++;
                setChanged();
                throw new IllegalStateException("Injected processing interaction failure");
            }
            if (!item.isEmpty()) {
                return InteractionResult.PASS;
            }
            if (behavior == Behavior.CENTER) {
                if (!offered.is(Items.BLAZE_POWDER) || prerequisites.size() != 8) {
                    return InteractionResult.PASS;
                }
                for (BlockPos pos : prerequisites) {
                    if (!(level.getBlockEntity(pos) instanceof PedestalEntity pedestal)
                            || !pedestal.item.is(Items.IRON_INGOT)
                            || pedestal.item.getCount() != 1) {
                        return InteractionResult.PASS;
                    }
                }
                for (BlockPos pos : prerequisites) {
                    ((PedestalEntity) level.getBlockEntity(pos)).clearContent();
                }
                offered.shrink(1);
                item = new ItemStack(Items.DIAMOND, outputCount);
            } else {
                item = offered.split(1);
            }
            useCalls++;
            actor = player.getUUID();
            sawFakePlayer = player instanceof FakePlayer;
            sawServerThread = level.getServer().isSameThread();
            sawSneaking = player.isShiftKeyDown();
            setChanged();
            return InteractionResult.SUCCESS;
        }

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return item.isEmpty();
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot == 0 ? item : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot != 0 || amount <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = item.split(amount);
            if (item.isEmpty()) {
                item = ItemStack.EMPTY;
            }
            setChanged();
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            if (slot != 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = item;
            item = ItemStack.EMPTY;
            return taken;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot == 0) {
                item = stack;
                setChanged();
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
            item = ItemStack.EMPTY;
            setChanged();
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (!item.isEmpty()) {
                output.store("PedestalItem", ItemStack.CODEC, item);
            }
            output.putInt("UseCalls", useCalls);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            item = input.read("PedestalItem", ItemStack.CODEC).orElse(ItemStack.EMPTY);
            useCalls = input.getIntOr("UseCalls", 0);
        }
    }
}
