package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.List;

/** Exercises real block inventories and tick/menu code with a deterministic storage endpoint. */
final class DeviceAttributeChecks {
    private final ServerLevel level;
    private int checks;

    private DeviceAttributeChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        DeviceAttributeChecks suite = new DeviceAttributeChecks(level);
        suite.localPatternCapacity();
        suite.interfaceBatches();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private ItemStack pattern(PatternData data) {
        ItemStack stack = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(stack, data);
        return stack;
    }

    private void localPatternCapacity() {
        BlockPos pos = new BlockPos(80, 120, 80);
        level.getChunkAt(pos);
        CrafterBlockEntity crafter = new CrafterBlockEntity(pos, ModBlocks.CRAFTER.get().defaultBlockState());
        crafter.setLevel(level);
        PatternData recipe = new PatternData(List.of(new ItemStack(Items.OAK_LOG)), new ItemStack(Items.OAK_PLANKS, 4));
        ItemStack card = pattern(recipe);
        check(
                crafter.getActivePatternSlots() == 9 && crafter.getPatternInventory().getSlots() == 27,
                "disconnected provider has 9 active slots and retains 27 physical slots");
        check(
                !crafter.getPatternInventory().insertItem(9, card.copy(), true).isEmpty()
                        && !crafter.getPatternInventory().insertItem(9, card.copy(), false).isEmpty()
                        && crafter.getPatternInventory().getStackInSlot(9).isEmpty(),
                "automation cannot simulate or commit insertion into a closed slot");

        // Loading bypasses insertion validation so legacy cards remain present and recoverable.
        crafter.getPatternInventory().setStackInSlot(18, card.copy());
        check(
                crafter.getAvailablePatterns().isEmpty() && !crafter.startCraft(recipe, 1),
                "a retained card in a closed slot cannot expose or start its recipe");
        CrafterBlockEntity reloaded = new CrafterBlockEntity(pos, crafter.getBlockState());
        reloaded.setLevel(level);
        var saved = crafter.saveCustomOnly(level.registryAccess());
        var registryOps = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        var expectedCard = ItemStack.CODEC.encodeStart(registryOps, card).getOrThrow();
        check(
                expectedCard.equals(saved.get("Pattern_18")),
                "saving retains every persisted component of a closed-slot card");
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        ItemStack restoredCard = reloaded.getPatternInventory().getStackInSlot(18);
        check(
                restoredCard.is(ModItems.CRAFTING_PATTERN.get()) && restoredCard.getCount() == card.getCount(),
                "closed-slot card item and count survive an actual save/load round trip");
        // PatternData's record equality compares nested ItemStack identities. Compare the complete persisted value
        // instead.
        check(
                expectedCard.equals(ItemStack.CODEC.encodeStart(registryOps, restoredCard).getOrThrow()),
                "every persisted card component survives an actual save/load round trip");
        PatternData restoredRecipe = CraftingPatternItem.getPatternData(restoredCard);
        check(
                ItemStack.listMatches(recipe.inputs(), restoredRecipe.inputs())
                        && ItemStack.listMatches(recipe.outputs(), restoredRecipe.outputs())
                        && recipe.isProcessing() == restoredRecipe.isProcessing(),
                "decoded closed-slot recipe preserves input/output counts, components and recipe type");
        check(reloaded.getAvailablePatterns().isEmpty(), "restored closed-slot recipe remains inactive");
        check(
                !reloaded.getPatternInventory().extractItem(18, 1, false).isEmpty(),
                "automation may recover cards from closed slots");

        TestController controller = new TestController();
        TestNetwork network = new TestNetwork(controller);
        crafter.setNetwork(network);
        controller.patternSlots = 5;
        var customMenu =
                (CrafterMenu)
                        crafter.createMenu(
                                219,
                                FakePlayerFactory.getMinecraft(level).getInventory(),
                                FakePlayerFactory.getMinecraft(level));
        check(
                customMenu.getActivePatternSlots() == 5
                        && customMenu.slots.get(4).mayPlace(card)
                        && !customMenu.slots.get(5).mayPlace(card),
                "custom configured capacity below nine is enforced by server menu insertion");
        controller.patternSlots = 18;
        check(
                crafter.getActivePatternSlots() == 18
                        && crafter.getAvailablePatterns().isEmpty()
                        && crafter.getPatternInventory().isItemValid(17, card)
                        && !crafter.getPatternInventory().isItemValid(18, card),
                "18 slots opens only the second row");
        controller.patternSlots = 27;
        check(
                crafter.getAvailablePatterns().size() == 1
                        && crafter.canExecute(recipe, 1)
                        && crafter.getPatternInventory().isItemValid(26, card),
                "27 slots activates the retained third-row recipe and accepts automation");
        controller.patternSlots = 9;
        crafter.getPatternInventory()
                .setStackInSlot(
                        0,
                        pattern(
                                new PatternData(
                                        List.of(new ItemStack(Items.OAK_WOOD)), new ItemStack(Items.OAK_PLANKS, 4))));
        check(
                !crafter.canExecute(recipe, 1) && !crafter.startCraft(recipe, 1),
                "an open alternative with the same result cannot authorize a closed recipe");

        var player = FakePlayerFactory.getMinecraft(level);
        List<ItemStack> oldInventory = new ArrayList<>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            oldInventory.add(player.getInventory().getItem(i).copy());
            player.getInventory().setItem(i, ItemStack.EMPTY);
        }
        try {
            CrafterMenu serverMenu = (CrafterMenu) crafter.createMenu(220, player.getInventory(), player);
            check(
                    serverMenu.getActivePatternSlots() == 9
                            && serverMenu.slots.get(18).hasItem()
                            && serverMenu.slots.get(18).mayPickup(player)
                            && !serverMenu.slots.get(18).mayPlace(card),
                    "menu displays and permits recovery from a closed occupied slot");
            for (int i = 0; i < 9; i++) {
                crafter.getPatternInventory().setStackInSlot(i, card.copy());
            }
            player.getInventory().setItem(0, card.copy());
            check(
                    serverMenu.quickMoveStack(player, 64).isEmpty()
                            && crafter.getPatternInventory().getStackInSlot(9).isEmpty(),
                    "shift-click does not spill into closed pattern slots");
            check(
                    !serverMenu.quickMoveStack(player, 18).isEmpty()
                            && crafter.getPatternInventory().getStackInSlot(18).isEmpty(),
                    "shift-click recovers a closed-slot card");
            controller.patternSlots = 27;
            check(
                    serverMenu.getActivePatternSlots() == 27 && serverMenu.slots.get(18).mayPlace(card),
                    "an already open server menu observes a capacity upgrade");

            crafter.setNetwork(null);
            SimpleContainerData synced = new SimpleContainerData(CrafterMenu.DATA_COUNT);
            synced.set(5, 27);
            CrafterMenu clientPrediction = new CrafterMenu(221, player.getInventory(), crafter, synced, List.of());
            check(
                    crafter.getActivePatternSlots() == 9
                            && clientPrediction.slots.get(18).mayPlace(card)
                            && clientPrediction.slots.get(18).getMaxStackSize(card) == 1,
                    "synced menu capacity permits client placement despite a disconnected client block entity");
        } finally {
            for (int i = 0; i < oldInventory.size(); i++) {
                player.getInventory().setItem(i, oldInventory.get(i));
            }
        }

        CrafterBlockEntity referenced =
                new CrafterBlockEntity(pos, crafter.getBlockState()) {
                    @Override
                    public List<PatternData> getReferencedPatterns() {
                        return List.of(recipe);
                    }
                };
        referenced.getPatternInventory().setStackInSlot(18, card.copy());
        check(
                referenced.getAvailablePatterns().size() == 1,
                "external references remain available independently of closed local slots");
    }

    private InterfaceBlockEntity device(TestNetwork network) {
        InterfaceBlockEntity device =
                new InterfaceBlockEntity(new BlockPos(80, 120, 80), ModBlocks.INTERFACE.get().defaultBlockState());
        device.setLevel(level);
        device.setNetwork(network);
        return device;
    }

    private void interfaceBatches() {
        TestController controller = new TestController();
        TestNetwork network = new TestNetwork(controller);
        for (int batch : new int[] {4, 8, 16, 32, 64}) {
            controller.batchSize = batch;
            InterfaceBlockEntity noFilter = device(network);
            noFilter.getBufferInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
            noFilter.serverTick();
            check(
                    network.lastInsertRequest == batch
                            && noFilter.getBufferInventory().getItem(0).getCount() == 64 - batch,
                    "unfiltered return obeys batch " + batch);

            InterfaceBlockEntity wrongItem = device(network);
            wrongItem.getFilterInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
            wrongItem.getBufferInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 64));
            wrongItem.serverTick();
            check(
                    network.lastInsertRequest == batch
                            && wrongItem.getBufferInventory().getItem(0).getCount() == 64 - batch,
                    "wrong-item return obeys batch " + batch);

            InterfaceBlockEntity excess = device(network);
            excess.getFilterInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 3));
            excess.getBufferInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
            excess.serverTick();
            check(
                    network.lastInsertRequest == Math.min(batch, 61)
                            && excess.getBufferInventory().getItem(0).getCount() == 64 - Math.min(batch, 61),
                    "excess return obeys batch and preserves target " + batch);

            InterfaceBlockEntity pull = device(network);
            pull.getFilterInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
            pull.serverTick();
            check(
                    network.lastExtractRequest == batch && pull.getBufferInventory().getItem(0).getCount() == batch,
                    "filtered pull obeys batch " + batch);
            pull.getBufferInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 63));
            pull.serverTick();
            check(
                    network.lastExtractRequest == 1 && pull.getBufferInventory().getItem(0).getCount() == 64,
                    "filtered pull preserves target near completion " + batch);
        }

        controller.batchSize = 16;
        network.acceptLimit = 2;
        for (int mode = 0; mode < 3; mode++) {
            InterfaceBlockEntity partial = device(network);
            if (mode != 0) {
                partial.getFilterInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 3));
            }
            partial.getBufferInventory().setItem(0, new ItemStack(mode == 1 ? Items.GOLD_INGOT : Items.IRON_INGOT, 64));
            partial.serverTick();
            check(
                    partial.getBufferInventory().getItem(0).getCount() == 62 && network.lastInsertRequest == 16,
                    "partial acceptance keeps the untouched stack and rejected batch for return mode " + mode);
            network.acceptLimit = 0;
            partial.serverTick();
            check(
                    partial.getBufferInventory().getItem(0).getCount() == 62,
                    "full network cannot delete rejected items for return mode " + mode);
            network.acceptLimit = 2;
        }

        network.acceptLimit = Integer.MAX_VALUE;
        controller.batchSize = 8;
        InterfaceBlockEntity nineSlots = device(network);
        for (int i = 0; i < 9; i++) {
            nineSlots.getBufferInventory().setItem(i, new ItemStack(Items.IRON_INGOT, 64));
        }
        nineSlots.serverTick();
        for (int i = 0; i < 9; i++) {
            check(
                    nineSlots.getBufferInventory().getItem(i).getCount() == 56,
                    "each buffer slot gets its own batch budget: " + i);
        }

        controller.interval = 5;
        InterfaceBlockEntity slower = device(network);
        slower.getBufferInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        for (int tick = 0; tick < 4; tick++) {
            slower.serverTick();
        }
        check(
                slower.getBufferInventory().getItem(0).getCount() == 64,
                "interval independently delays the next transfer");
        slower.serverTick();
        check(
                slower.getBufferInventory().getItem(0).getCount() == 56,
                "interval changes cadence while retaining batch size");
    }

    private static final class TestController extends ControllerBlockEntity {
        private int patternSlots = 9;
        private int batchSize = 4;
        private int interval = 1;

        private TestController() {
            super(BlockPos.ZERO, ModBlocks.CONTROLLER.get().defaultBlockState());
        }

        @Override
        public int getCraftingPatternSlots() {
            return patternSlots;
        }

        @Override
        public int getInterfaceBatchSize() {
            return batchSize;
        }

        @Override
        public int getInterfaceInterval() {
            return interval;
        }
    }

    private static final class TestNetwork extends ResourceNetwork {
        private final TestController controller;
        private int acceptLimit = Integer.MAX_VALUE;
        private int lastInsertRequest;
        private int lastExtractRequest;

        private TestNetwork(TestController controller) {
            super(null, BlockPos.ZERO);
            this.controller = controller;
        }

        @Override
        public ControllerBlockEntity getController() {
            return controller;
        }

        @Override
        public ItemStack insertItem(ItemStack stack, boolean simulate) {
            lastInsertRequest = stack.getCount();
            return stack.copyWithCount(Math.max(0, stack.getCount() - acceptLimit));
        }

        @Override
        public ItemStack extractItem(ItemStack target, int amount, boolean simulate) {
            lastExtractRequest = amount;
            return target.copyWithCount(amount);
        }
    }
}
