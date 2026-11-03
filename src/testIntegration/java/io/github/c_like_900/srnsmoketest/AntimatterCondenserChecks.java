package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserData;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserMenu;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterConfig;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Dedicated-server conservation, ownership, actual loot/placement and recipe checks. */
final class AntimatterCondenserChecks {
    private final ServerLevel level;
    private final FakePlayer player;
    private int nextFixture;
    private int checks;

    private AntimatterCondenserChecks(ServerLevel level) {
        this.level = level;
        player =
                new FakePlayer(
                        level,
                        new GameProfile(UUID.fromString("97b40aa9-f7f6-4adc-ae13-ff8498622723"), "AntimatterChecks"));
    }

    static int run(ServerLevel level) {
        AntimatterCondenserChecks suite = new AntimatterCondenserChecks(level);
        suite.thresholdAndConservation();
        suite.blockedOutputAndPause();
        suite.transactionalAutomation();
        suite.serverAuthority();
        suite.arbitraryItemsAndComponents();
        suite.menuOwnershipAndShiftClick();
        suite.persistenceAndPhysicalMove();
        suite.recipesProtectRealInventory();
        suite.configuration();
        suite.player.containerMenu = suite.player.inventoryMenu;
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Antimatter condenser: " + message);
        }
    }

    private AntimatterCondenserBlockEntity machine() {
        BlockPos pos = new BlockPos(400 + nextFixture++ * 4, 120, 240);
        level.getChunkAt(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, AntimatterFeature.BLOCK.get().defaultBlockState(), 3);
        return (AntimatterCondenserBlockEntity) level.getBlockEntity(pos);
    }

    private AntimatterCondenserMenu menu(AntimatterCondenserBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        var menu = new AntimatterCondenserMenu(600 + nextFixture, player.getInventory(), machine);
        player.containerMenu = menu;
        return menu;
    }

    private static AntimatterCondenserData state(
            long progress,
            long required,
            boolean paused,
            ItemStack first,
            ItemStack second,
            ItemStack third,
            int output) {
        return new AntimatterCondenserData(
                List.of(first, second, third), antimatter(output), progress, required, paused);
    }

    private static ItemStack antimatter(int amount) {
        return amount == 0 ? ItemStack.EMPTY : new ItemStack(AntimatterFeature.ANTIMATTER.get(), amount);
    }

    private static long totalCredit(AntimatterCondenserBlockEntity machine) {
        long count =
                machine.getProgress()
                        + machine.getRequired()
                                * machine.getInventory().getItem(AntimatterCondenserBlockEntity.OUTPUT_SLOT).getCount();
        for (int slot = 0; slot < AntimatterCondenserBlockEntity.INPUT_COUNT; slot++) {
            count += machine.getInventory().getItem(slot).getCount();
        }
        return count;
    }

    private void drainInputs(AntimatterCondenserBlockEntity machine) {
        for (int tick = 0; tick < 192; tick++) {
            int before =
                    machine.getInventory().getItem(0).getCount()
                            + machine.getInventory().getItem(1).getCount()
                            + machine.getInventory().getItem(2).getCount();
            if (before == 0) {
                return;
            }
            long expected = totalCredit(machine);
            machine.serverTick();
            int after =
                    machine.getInventory().getItem(0).getCount()
                            + machine.getInventory().getItem(1).getCount()
                            + machine.getInventory().getItem(2).getCount();
            check(
                    totalCredit(machine) == expected && before - after <= AntimatterConfig.itemsPerTick(),
                    "every tick conserves credit and respects its bounded item rate");
        }
        throw new AssertionError("Condenser fixture did not drain within its bounded tick budget");
    }

    private void thresholdAndConservation() {
        var machine = machine();
        check(
                machine.getRequired() == 4096 && machine.getProgress() == 0 && machine.getInventory().isEmpty(),
                "new machine requires 4096 inserted items with empty buffers and no energy dependency");
        for (int batch = 0; batch < 21; batch++) {
            machine.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 64));
            machine.getInventory().setItem(1, new ItemStack(Items.DIRT, 64));
            machine.getInventory().setItem(2, new ItemStack(Items.NETHERRACK, 64));
            drainInputs(machine);
        }
        machine.getInventory().setItem(0, new ItemStack(Items.GRAVEL, 63));
        drainInputs(machine);
        check(
                machine.getProgress() == 4095 && machine.getInventory().getItem(3).isEmpty(),
                "4095 mixed garbage items produce no antimatter before the exact threshold");
        machine.getInventory().setItem(1, new ItemStack(Items.SAND, 5));
        drainInputs(machine);
        check(
                machine.getProgress() == 4
                        && machine.getInventory().getItem(3).is(AntimatterFeature.ANTIMATTER.get())
                        && machine.getInventory().getItem(3).getCount() == 1,
                "4100 arbitrary input items become exactly one antimatter and four saved credits");
        machine.restoreData(state(0, 3, false, new ItemStack(Items.DIRT, 17), ItemStack.EMPTY, ItemStack.EMPTY, 0));
        drainInputs(machine);
        check(
                machine.getProgress() == 2 && machine.getInventory().getItem(3).getCount() == 5,
                "a fast tick can cross several thresholds without losing the remainder");
    }

    private void blockedOutputAndPause() {
        var machine = machine();
        machine.restoreData(
                state(
                        9,
                        10,
                        false,
                        new ItemStack(Items.DIRT, 64),
                        new ItemStack(Items.STONE, 16),
                        ItemStack.EMPTY,
                        64));
        long expected = totalCredit(machine);
        machine.serverTick();
        check(
                totalCredit(machine) == expected
                        && machine.getProgress() == 9
                        && machine.getInventory().getItem(0).getCount() == 64,
                "a full output blocks all destruction, including partial-progress input");
        var handler = machine.getItemHandler(Direction.DOWN);
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    handler.extract(3, ItemResource.of(antimatter(1)), 1, transaction) == 1,
                    "bottom automation removes one real antimatter item");
            transaction.commit();
        }
        machine.serverTick();
        check(
                machine.getProgress() == 0
                        && machine.getInventory().getItem(0).getCount() == 63
                        && machine.getInventory().getItem(3).getCount() == 64
                        && totalCredit(machine) == expected - 10,
                "one freed output space consumes only the one item missing from its threshold");
        machine.restoreData(state(5, 10, true, new ItemStack(Items.DIRT, 8), ItemStack.EMPTY, ItemStack.EMPTY, 0));
        machine.serverTick();
        check(
                machine.getProgress() == 5 && machine.getInventory().getItem(0).getCount() == 8,
                "pause preserves every input item and the saved credit");
        machine.togglePaused();
        drainInputs(machine);
        check(
                machine.getProgress() == 3 && machine.getInventory().getItem(3).getCount() == 1,
                "resuming uses the existing credit without charging it again");
    }

    private void transactionalAutomation() {
        var machine = machine();
        var handler = level.getCapability(Capabilities.Item.BLOCK, machine.getBlockPos(), null);
        check(
                handler != null
                        && handler.size() == 4
                        && level.getCapability(Capabilities.Energy.BLOCK, machine.getBlockPos(), null) == null,
                "registered item capability exposes three inputs and output without an FE requirement");
        ItemResource dirt = ItemResource.of(new ItemStack(Items.DIRT));
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    handler.insert(0, dirt, 70, transaction) == 64,
                    "transactional insertion honors the input stack limit");
            check(
                    handler.insert(3, dirt, 1, transaction) == 0 && handler.insert(-1, dirt, 1, transaction) == 0,
                    "automation cannot insert into output or an invalid slot");
            machine.serverTick();
            check(machine.getProgress() == 0, "processing never sees an uncommitted input transaction");
        }
        check(machine.getInventory().isEmpty(), "aborted insertion restores all real inventory and credit");
        try (Transaction outer = Transaction.openRoot()) {
            handler.insert(0, dirt, 10, outer);
            try (Transaction inner = Transaction.open(outer)) {
                handler.extract(0, dirt, 4, inner);
            }
            check(handler.getAmountAsLong(0) == 10, "nested abort restores the outer transaction's stack");
            outer.commit();
        }
        check(machine.getInventory().getItem(0).getCount() == 10, "root commit keeps one authoritative input stack");
        try (Transaction transaction = Transaction.openRoot()) {
            check(handler.extract(0, dirt, 6, transaction) == 6, "inputs remain retrievable before destruction");
        }
        check(handler.getAmountAsLong(0) == 10, "aborted extraction returns exactly the original input count");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    machine.getItemHandler(Direction.DOWN).insert(1, dirt, 1, transaction) == 0
                            && machine.getItemHandler(Direction.DOWN).extract(0, dirt, 1, transaction) == 0,
                    "bottom side cannot add garbage or remove unprocessed input");
            check(
                    machine.getItemHandler(Direction.UP).extract(3, dirt, 1, transaction) == 0
                            && handler.extract(99, dirt, 1, transaction) == 0,
                    "top output extraction and invalid-slot extraction are rejected");
            check(handler.extract(0, dirt, 6, transaction) == 6, "valid side extraction can commit");
            transaction.commit();
        }
        check(
                handler.getAmountAsLong(0) == 4 && machine.getProgress() == 0,
                "automation moves items without inventing conversion credit");
    }

    private void arbitraryItemsAndComponents() {
        var machine = machine();
        var handler = machine.getItemHandler(null);
        int types = 0;
        for (var item : BuiltInRegistries.ITEM) {
            ItemStack stack = item.getDefaultInstance();
            if (stack.isEmpty()) {
                continue;
            }
            types++;
            try (Transaction transaction = Transaction.openRoot()) {
                ItemResource resource = ItemResource.of(stack);
                check(
                        handler.isValid(0, resource) && handler.insert(0, resource, 1, transaction) == 1,
                        "every registered non-air item type is accepted, including tools, blocks and mod items");
            }
            check(
                    machine.getInventory().isEmpty(),
                    "simulating each arbitrary item type never changes the real machine");
        }
        check(types > 1000, "arbitrary-type checks cover the full live item registry");
        ItemStack named = new ItemStack(Items.DIRT, 2);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Intentional garbage"));
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.setDamageValue(100);
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
        machine.restoreData(state(0, 3, false, named, tool, box, 0));
        drainInputs(machine);
        check(
                machine.getProgress() == 1 && machine.getInventory().getItem(3).getCount() == 1,
                "names, damage and a filled container each count only their supplied stack count, not nested contents");
        check(
                machine.getInventory().getItem(0).isEmpty()
                        && machine.getInventory().getItem(1).isEmpty()
                        && machine.getInventory().getItem(2).isEmpty(),
                "intentional destruction leaves no duplicated container remainder");
    }

    private void serverAuthority() {
        var machine = machine();
        machine.restoreData(state(9, 10, false, new ItemStack(Items.DIRT, 8), ItemStack.EMPTY, ItemStack.EMPTY, 0));
        var expected = machine.getCondenserData();
        boolean rejected =
                CompletableFuture.supplyAsync(
                                () -> {
                                    machine.serverTick();
                                    machine.togglePaused();
                                    try (Transaction transaction = Transaction.openRoot()) {
                                        int inserted =
                                                machine.getItemHandler(null)
                                                        .insert(
                                                                1,
                                                                ItemResource.of(new ItemStack(Items.DIRT)),
                                                                1,
                                                                transaction);
                                        transaction.commit();
                                        return inserted == 0;
                                    }
                                })
                        .join();
        check(
                rejected && sameState(expected, machine.getCondenserData()),
                "off-thread conversion, pause and automation cannot mutate authoritative server state");
        var detached = new AntimatterCondenserBlockEntity(machine.getBlockPos(), machine.getBlockState());
        detached.serverTick();
        check(
                detached.getProgress() == 0 && detached.getInventory().isEmpty(),
                "a detached or replaced block entity cannot process input");
    }

    private void menuOwnershipAndShiftClick() {
        var machine = machine();
        var menu = menu(machine);
        player.getInventory().clearContent();
        player.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 13));
        check(
                menu.slots.size() == 40
                        && menu.quickMoveStack(player, 4).getCount() == 13
                        && player.getInventory().getItem(9).isEmpty()
                        && machine.getInventory().getItem(0).getCount() == 13,
                "shift-click transfers one real player stack into the input buffer exactly once");
        check(
                menu.quickMoveStack(player, 0).getCount() == 13
                        && machine.getInventory().getItem(0).isEmpty()
                        && player.getInventory().countItem(Items.IRON_INGOT) == 13,
                "shift-click returns unprocessed input without loss");
        machine.restoreData(state(65537, 1000000000, false, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 7));
        check(
                menu.getProgress() == 65537 && menu.getRequired() == 1000000000,
                "menu counters preserve values beyond a signed short");
        check(
                !menu.slots.get(3).mayPlace(new ItemStack(Items.DIRT))
                        && menu.quickMoveStack(player, 3).getCount() == 7
                        && player.getInventory().countItem(AntimatterFeature.ANTIMATTER.get()) == 7,
                "output rejects insertion and shift-click delivers the exact produced antimatter count");
        check(
                menu.clickMenuButton(player, 0) && machine.isPaused() && !menu.clickMenuButton(player, 99),
                "the opening owner can pause while unknown buttons are rejected");
        var stranger =
                new FakePlayer(
                        level,
                        new GameProfile(UUID.fromString("45e032a0-7eaa-4d90-8b34-b1bd1db2ee7b"), "CondenserStranger"));
        stranger.setPos(player.getX(), player.getY(), player.getZ());
        stranger.containerMenu = menu;
        check(
                !menu.stillValid(stranger)
                        && !menu.clickMenuButton(stranger, 0)
                        && menu.quickMoveStack(stranger, 4).isEmpty()
                        && machine.isPaused(),
                "a different nearby player cannot reuse the owner's menu for buttons or shift-click");
        menu.setCarried(new ItemStack(Items.DIRT, 5));
        menu.clicked(0, 0, ContainerInput.PICKUP, stranger);
        check(
                menu.getCarried().getCount() == 5 && machine.getInventory().getItem(0).isEmpty(),
                "foreign cursor clicks cannot insert or remove real items");
        player.containerMenu = player.inventoryMenu;
        check(
                !menu.clickMenuButton(player, 0) && menu.quickMoveStack(player, 4).isEmpty(),
                "an already-closed menu cannot perform stale actions");
        player.containerMenu = menu;
        level.setBlock(machine.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(machine.getBlockPos(), AntimatterFeature.BLOCK.get().defaultBlockState(), 3);
        check(
                !menu.stillValid(player)
                        && !menu.clickMenuButton(player, 0)
                        && menu.quickMoveStack(player, 4).isEmpty(),
                "replacing the block invalidates its old menu even with the same block type");
        menu.setCarried(ItemStack.EMPTY);
    }

    private void persistenceAndPhysicalMove() {
        var machine = machine();
        ItemStack named = new ItemStack(Items.STONE, 17);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Saved input"));
        machine.restoreData(
                state(65537, 1000000000, true, named, new ItemStack(Items.IRON_PICKAXE), ItemStack.EMPTY, 11));
        var expected = machine.getCondenserData();
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            AntimatterCondenserData.STREAM_CODEC.encode(buffer, expected);
            check(
                    sameState(expected, AntimatterCondenserData.STREAM_CODEC.decode(buffer)),
                    "registry-aware network component codec preserves threshold, credit and owned item components");
        } finally {
            buffer.release();
        }
        var decoded = new AntimatterCondenserBlockEntity(machine.getBlockPos(), machine.getBlockState());
        decoded.loadWithComponents(
                TagValueInput.create(
                        ProblemReporter.DISCARDING,
                        level.registryAccess(),
                        machine.saveCustomOnly(level.registryAccess())));
        check(
                sameState(expected, decoded.getCondenserData()),
                "world save/load preserves threshold, remainder, pause and all component stacks");
        ItemStack leaked = expected.inputs().getFirst();
        leaked.setCount(1);
        ItemStack output = expected.output();
        output.setCount(1);
        check(
                machine.getInventory().getItem(0).getCount() == 17
                        && expected.inputs().getFirst().getCount() == 17
                        && machine.getInventory().getItem(3).getCount() == 11
                        && expected.output().getCount() == 11,
                "data component accessors cannot mutate the machine's or snapshot's owned stacks");
        BlockPos pos = machine.getBlockPos();
        AABB area = new AABB(pos).inflate(2);
        for (ItemEntity old : level.getEntitiesOfClass(ItemEntity.class, area)) {
            old.discard();
        }
        check(level.destroyBlock(pos, true, player), "actual normal destruction removes the condenser");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(
                drops.size() == 1
                        && drops.getFirst().getItem().is(AntimatterFeature.ITEM.get())
                        && drops.getFirst().getItem().has(AntimatterFeature.DATA.get()),
                "normal loot produces one stateful block and no duplicated loose inventory drops");
        ItemStack dropped = drops.getFirst().getItem().copy();
        check(
                sameState(expected, dropped.get(AntimatterFeature.DATA.get())),
                "loot copies the exact owned inventory and progress component");
        check(
                !level.destroyBlock(pos, true, player) && level.getEntitiesOfClass(ItemEntity.class, area).size() == 1,
                "repeating destruction cannot duplicate the dropped machine");
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, dropped);
        var context =
                new BlockPlaceContext(
                        level,
                        player,
                        InteractionHand.MAIN_HAND,
                        dropped,
                        new BlockHitResult(
                                Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false));
        ((BlockItem) dropped.getItem()).place(context);
        var restored = (AntimatterCondenserBlockEntity) level.getBlockEntity(pos);
        check(
                restored != null && dropped.isEmpty() && sameState(expected, restored.getCondenserData()),
                "actual block item placement consumes the drop and restores exact state");
        for (ItemEntity entity : drops) {
            entity.discard();
        }
    }

    private boolean sameState(AntimatterCondenserData first, AntimatterCondenserData second) {
        var ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        return first != null
                && second != null
                && AntimatterCondenserData.CODEC
                        .encodeStart(ops, first)
                        .getOrThrow()
                        .equals(AntimatterCondenserData.CODEC.encodeStart(ops, second).getOrThrow());
    }

    private CraftingInput synthesisInput(ItemStack condenser) {
        return CraftingInput.of(
                3,
                3,
                List.of(
                        new ItemStack(Items.AMETHYST_SHARD),
                        new ItemStack(Items.ENDER_PEARL),
                        new ItemStack(Items.AMETHYST_SHARD),
                        new ItemStack(Items.DIAMOND),
                        condenser,
                        new ItemStack(Items.DIAMOND),
                        new ItemStack(Items.IRON_BLOCK),
                        new ItemStack(io.github.c_like_900.simpleresourcenetwork.init.ModBlocks.CABLE.get()),
                        new ItemStack(Items.IRON_BLOCK)));
    }

    private void recipesProtectRealInventory() {
        var empty = new ItemStack(AntimatterFeature.ITEM.get());
        var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, synthesisInput(empty), level);
        check(
                recipe.isPresent()
                        && recipe.get().value().assemble(synthesisInput(empty)).is(GeneratorFeature.ITEM.get()),
                "actual synthesizer recipe uses the separately obtainable condenser block at its center");
        var inputLoaded = empty.copy();
        inputLoaded.set(
                AntimatterFeature.DATA.get(),
                state(5, 10, false, new ItemStack(Items.DIAMOND), ItemStack.EMPTY, ItemStack.EMPTY, 0));
        check(
                level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, synthesisInput(inputLoaded), level).isEmpty(),
                "synthesizer recipe cannot swallow a moved condenser's real input stack");
        var outputLoaded = empty.copy();
        outputLoaded.set(
                AntimatterFeature.DATA.get(),
                state(5, 10, false, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 1));
        check(
                level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, synthesisInput(outputLoaded), level).isEmpty(),
                "synthesizer recipe cannot swallow a moved condenser's real antimatter output");
        var creditOnly = empty.copy();
        creditOnly.set(
                AntimatterFeature.DATA.get(),
                state(5, 10, false, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 0));
        check(
                level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, synthesisInput(creditOnly), level).isPresent(),
                "empty buffers with only previously destroyed garbage credit can upgrade as described in the tooltip");
        check(
                level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, synthesisInput(antimatter(1)), level).isEmpty(),
                "antimatter item and condenser block have distinct roles in crafting");
        var condenserInput =
                CraftingInput.of(
                        3,
                        3,
                        List.of(
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.AMETHYST_SHARD),
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.OBSIDIAN),
                                new ItemStack(Items.HOPPER),
                                new ItemStack(Items.OBSIDIAN),
                                new ItemStack(Items.IRON_INGOT),
                                new ItemStack(Items.REDSTONE_BLOCK),
                                new ItemStack(Items.IRON_INGOT)));
        var condenserRecipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, condenserInput, level);
        check(
                condenserRecipe.isPresent()
                        && condenserRecipe.get().value().assemble(condenserInput).is(AntimatterFeature.ITEM.get()),
                "actual condenser recipe is independently craftable from ordinary vanilla ingredients");
    }

    private void configuration() {
        check(AntimatterConfig.SPEC.isLoaded(), "registered server config loads on the dedicated server");
        ModConfigSpec.LongValue threshold =
                AntimatterConfig.SPEC.getValues().get(List.of("antimatterCondenser", "requiredItems"));
        ModConfigSpec.IntValue rate =
                AntimatterConfig.SPEC.getValues().get(List.of("antimatterCondenser", "itemsPerTick"));
        long previousThreshold = threshold.get();
        int previousRate = rate.get();
        try {
            threshold.set(7L);
            rate.set(2);
            var machine = machine();
            check(machine.getRequired() == 7, "new machine snapshots the configurable threshold");
            machine.getInventory().setItem(0, new ItemStack(Items.DIRT, 10));
            machine.serverTick();
            check(
                    machine.getProgress() == 2 && machine.getInventory().getItem(0).getCount() == 8,
                    "configured processing rate limits actual destruction per server tick");
            threshold.set(13L);
            rate.set(4096);
            machine.serverTick();
            check(
                    machine.getRequired() == 7
                            && machine.getProgress() == 3
                            && machine.getInventory().getItem(3).getCount() == 1,
                    "rate changes live but existing credit retains its saved threshold");
            check(
                    machine().getRequired() == 13,
                    "later machines capture the later threshold without rewriting existing machines");
        } finally {
            threshold.set(previousThreshold);
            rate.set(previousRate);
        }
    }
}
