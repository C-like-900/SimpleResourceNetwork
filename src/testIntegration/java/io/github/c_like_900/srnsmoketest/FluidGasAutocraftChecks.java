package io.github.c_like_900.srnsmoketest;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledProviderBlock;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternResourceEditPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternResourceStatePayload;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Dedicated-server integration checks for Stage 3: Fluids & Gases (mB) in Processing Patterns, Pattern Terminal
 * editing, Crafter & EntangledPatternStorage reservation/delivery/return/cancel, NBT persistence, and sub-crafting
 * chains.
 */
public final class FluidGasAutocraftChecks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("srn_smoke_test");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "srn_smoke_test");
    private static final DeferredBlock<FluidReactorBlock> FLUID_REACTOR =
            BLOCKS.registerBlock(
                    "fluid_reactor_machine", FluidReactorBlock::new, properties -> properties.strength(1.0f));
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidReactorEntity>> FLUID_REACTOR_ENTITY =
            ENTITIES.register(
                    "fluid_reactor_machine",
                    () -> new BlockEntityType<>(FluidReactorEntity::new, Set.of(FLUID_REACTOR.get())));

    private static final ChemicalResource HYDROGEN = ChemicalResource.of("mekanism:hydrogen");
    private static final ChemicalResource OXYGEN = ChemicalResource.of("mekanism:oxygen");

    private final ServerLevel level;
    private final FluidResource water;
    private final FluidResource lava;
    private int checks;
    private int fixtureIndex;

    private FluidGasAutocraftChecks(ServerLevel level) {
        this.level = level;
        this.water = FluidResource.of(Fluids.WATER);
        this.lava = FluidResource.of(Fluids.LAVA);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(FluidGasAutocraftChecks::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK, FLUID_REACTOR_ENTITY.get(), (reactor, side) -> reactor.tanks);
    }

    public static int run(ServerLevel level) {
        var suite = new FluidGasAutocraftChecks(level);
        suite.patternCodecAndStreamRoundTrip();
        suite.patternTerminalFluidGasEditing();
        suite.mixedItemFluidGasEntangledCraftAndCancel();
        suite.fluidToGasSubCraftChainAndReturnCapabilities();
        suite.standaloneCrafterFluidMachineAndRollback();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("FluidGasAutocraft: " + message);
        }
    }

    private BlockPos nextBase() {
        BlockPos base = new BlockPos(6_650 + fixtureIndex++ * 48, 120, 6_650);
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-3, -1, -4), base.offset(12, 3, 6))) {
            level.getChunkAt(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        return base;
    }

    private BlockEntity place(BlockPos pos, BlockState state) {
        level.getChunkAt(pos);
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private void insertItem(StorageDrawerBlockEntity drawer, ItemStack stack) {
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = drawer.getItemHandler().insert(0, ItemResource.of(stack), stack.getCount(), tx);
            check(inserted == stack.getCount(), "seeded storage drawer with " + stack.getCount() + " items");
            tx.commit();
        }
    }

    private void insertFluid(ResourceHandler<FluidResource> handler, FluidResource fluid, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = 0;
            for (int slot = 0; slot < handler.size() && inserted < amount; slot++) {
                inserted += handler.insert(slot, fluid, amount - inserted, tx);
            }
            check(inserted == amount, "seeded fluid handler with " + amount + " mB");
            tx.commit();
        }
    }

    private ItemStack encodedCard(PatternData pattern) {
        ItemStack card = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(card, pattern);
        return card;
    }

    private void patternCodecAndStreamRoundTrip() {
        PatternResourceEntry waterIn = PatternResourceEntry.ofFluid(water, 1_000L);
        PatternResourceEntry oxygenIn = PatternResourceEntry.ofGas(OXYGEN, 250L);
        PatternResourceEntry lavaOut = PatternResourceEntry.ofFluid(lava, 500L);
        PatternResourceEntry hydrogenOut = PatternResourceEntry.ofGas(HYDROGEN, 500L);
        check(
                waterIn != null && oxygenIn != null && lavaOut != null && hydrogenOut != null,
                "valid fluid and gas entries construct cleanly");

        PatternData mixed =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT, 2)),
                        List.of(new ItemStack(Items.DIAMOND, 1)),
                        true,
                        List.of(),
                        List.of(waterIn, oxygenIn),
                        List.of(lavaOut, hydrogenOut));
        check(
                mixed.isValid() && mixed.hasFluidOrGas() && mixed.hasItemOutputs() && mixed.hasResourceOutputs(),
                "mixed item+fluid+gas processing pattern reports all resource flags");

        var jsonOps = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        var nbtOps = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        var encodedJson = PatternData.CODEC.encodeStart(jsonOps, mixed).getOrThrow();
        PatternData decodedJson = PatternData.CODEC.parse(jsonOps, encodedJson).getOrThrow();
        check(
                mixed.sameRecipe(decodedJson)
                        && mixed.equals(decodedJson)
                        && mixed.hashCode() == decodedJson.hashCode(),
                "mixed fluid/gas pattern survives JSON codec with exact equality and hash");

        PatternData decodedNbt =
                PatternData.CODEC.parse(nbtOps, PatternData.CODEC.encodeStart(nbtOps, mixed).getOrThrow()).getOrThrow();
        check(mixed.sameRecipe(decodedNbt), "mixed fluid/gas pattern survives NBT codec");

        PatternData fluidGasOnly =
                new PatternData(List.of(), List.of(), true, List.of(), List.of(waterIn), List.of(hydrogenOut));
        check(
                fluidGasOnly.isValid()
                        && !fluidGasOnly.hasItemOutputs()
                        && fluidGasOnly.hasResourceOutputs()
                        && hydrogenOut.equals(fluidGasOnly.primaryResourceOutput()),
                "fluid/gas-only processing pattern is valid without item outputs");

        PatternData craftingStripped =
                new PatternData(
                        List.of(new ItemStack(Items.OAK_LOG)),
                        List.of(new ItemStack(Items.OAK_PLANKS, 4)),
                        false,
                        List.of(),
                        List.of(waterIn),
                        List.of(hydrogenOut));
        check(
                !craftingStripped.hasFluidOrGas()
                        && craftingStripped.resourceInputs().isEmpty()
                        && craftingStripped.resourceOutputs().isEmpty(),
                "crafting-table pattern strips fluid/gas lists");
        JsonObject plainJson = PatternData.CODEC.encodeStart(jsonOps, craftingStripped).getOrThrow().getAsJsonObject();
        check(
                !plainJson.has("resource_inputs") && !plainJson.has("resource_outputs"),
                "item-only pattern omits empty fluid/gas JSON fields");

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            PatternData.STREAM_CODEC.encode(buf, mixed);
            PatternData streamed = PatternData.STREAM_CODEC.decode(buf);
            check(
                    mixed.sameRecipe(streamed) && buf.readableBytes() == 0,
                    "PatternData stream codec preserves fluids and gases with zero trailing bytes");

            buf.clear();
            var statePayload =
                    new PatternResourceStatePayload(
                            17,
                            List.of(
                                    Optional.of(waterIn),
                                    Optional.of(oxygenIn),
                                    Optional.empty(),
                                    Optional.empty(),
                                    Optional.empty(),
                                    Optional.empty()),
                            List.of(Optional.of(hydrogenOut), Optional.empty(), Optional.empty()));
            PatternResourceStatePayload.STREAM_CODEC.encode(buf, statePayload);
            var stateDecoded = PatternResourceStatePayload.STREAM_CODEC.decode(buf);
            check(
                    stateDecoded.equals(statePayload) && buf.readableBytes() == 0,
                    "PatternResourceStatePayload round-trips cleanly");

            buf.clear();
            var editPayload =
                    new PatternResourceEditPayload(
                            17, true, 0, PatternResourceEditPayload.ACTION_SET_EXACT, "gas", "mekanism:hydrogen", 500L);
            PatternResourceEditPayload.STREAM_CODEC.encode(buf, editPayload);
            var editDecoded = PatternResourceEditPayload.STREAM_CODEC.decode(buf);
            check(
                    editDecoded.equals(editPayload) && buf.readableBytes() == 0,
                    "PatternResourceEditPayload round-trips cleanly");
        } finally {
            buf.release();
        }
    }

    private void patternTerminalFluidGasEditing() {
        BlockPos base = nextBase();
        var terminal = (PatternTerminalBlockEntity) place(base, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
        FakePlayer player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "FluidPatternUser"));
        player.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 1.5);

        PatternTerminalMenu menu = new PatternTerminalMenu(55, player.getInventory(), terminal);
        player.containerMenu = menu;
        menu.broadcastChanges();

        // Reject fluid/gas edits in Crafting 3x3 mode
        check(
                !menu.applyResourceEdit(
                        new PatternResourceEditPayload(
                                55,
                                false,
                                0,
                                PatternResourceEditPayload.ACTION_SET_EXACT,
                                "fluid",
                                "minecraft:water",
                                1_000L),
                        player),
                "fluid/gas edits are rejected in 3x3 crafting mode");

        // Switch to Processing mode
        check(menu.clickMenuButton(player, 2) && terminal.isProcessingMode(), "switch pattern terminal to processing");

        // Copy water from held bucket without consuming the bucket
        menu.setCarried(new ItemStack(Items.WATER_BUCKET));
        check(
                menu.applyResourceEdit(
                        new PatternResourceEditPayload(
                                55, false, 0, PatternResourceEditPayload.ACTION_FROM_CURSOR, "", "", 0L),
                        player),
                "copy water snapshot from cursor bucket into fluid input slot 0");
        check(
                menu.getCarried().is(Items.WATER_BUCKET) && menu.getCarried().getCount() == 1,
                "cursor water bucket is never consumed when copying into pattern slot");
        PatternResourceEntry in0 = terminal.getResourceInput(0);
        check(
                in0 != null
                        && in0.kind() == PatternResourceEntry.Kind.FLUID
                        && water.equals(in0.toFluidResource())
                        && in0.amount() == 1_000L,
                "input slot 0 holds 1000 mB Water");

        // Set exact gas output: 500 mB Hydrogen
        check(
                menu.applyResourceEdit(
                        new PatternResourceEditPayload(
                                55,
                                true,
                                0,
                                PatternResourceEditPayload.ACTION_SET_EXACT,
                                "gas",
                                "mekanism:hydrogen",
                                500L),
                        player),
                "set exact gas output 500 mB Hydrogen");

        // Encode fluid-to-gas pattern with blank card
        terminal.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get(), 2));
        menu.broadcastChanges();
        check(menu.clickMenuButton(player, 0), "encode fluid-to-gas processing pattern");
        ItemStack encoded = terminal.getOutputPattern().copy();
        check(encoded.is(ModItems.CRAFTING_PATTERN.get()), "encoded pattern produced");
        PatternData encodedData = CraftingPatternItem.getPatternData(encoded);
        check(
                encodedData.isValid()
                        && !encodedData.hasItemOutputs()
                        && encodedData.resourceInputs().size() == 1
                        && encodedData.resourceOutputs().size() == 1
                        && encodedData.resourceInputs().getFirst().amount() == 1_000L
                        && HYDROGEN.equals(encodedData.resourceOutputs().getFirst().toChemicalResource()),
                "encoded fluid/gas card stores exact inputs and outputs");

        // Clear and re-insert encoded card to verify reload
        terminal.setOutputPattern(ItemStack.EMPTY);
        check(menu.clickMenuButton(player, 1), "clear pattern grid");
        check(
                terminal.getResourceInput(0) == null && terminal.getResourceOutput(0) == null,
                "clear grid wipes fluid/gas slots");
        terminal.setInputPattern(encoded);
        check(
                terminal.isProcessingMode()
                        && terminal.getResourceInput(0) != null
                        && terminal.getResourceInput(0).amount() == 1_000L
                        && terminal.getResourceOutput(0) != null
                        && terminal.getResourceOutput(0).amount() == 500L,
                "re-inserting encoded card reloads fluid and gas slots");

        // Save/load NBT persistence of PatternTerminalBlockEntity
        TagValueOutput savedOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        terminal.saveWithFullMetadata(savedOut);
        CompoundTag savedTag = savedOut.buildResult();
        var reloaded = new PatternTerminalBlockEntity(base, terminal.getBlockState());
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
        check(
                reloaded.getResourceInput(0) != null
                        && reloaded.getResourceInput(0).amount() == 1_000L
                        && reloaded.getResourceOutput(0) != null
                        && reloaded.getResourceOutput(0).amount() == 500L,
                "PatternTerminalBlockEntity persists fluid/gas slots in NBT");

        // Clear slot via ACTION_CLEAR
        check(
                menu.applyResourceEdit(
                                new PatternResourceEditPayload(
                                        55, false, 0, PatternResourceEditPayload.ACTION_CLEAR, "", "", 0L),
                                player)
                        && terminal.getResourceInput(0) == null,
                "ACTION_CLEAR empties a fluid/gas slot");
        player.containerMenu = player.inventoryMenu;
    }

    private void mixedItemFluidGasEntangledCraftAndCancel() {
        BlockPos base = nextBase();
        var controller = (ControllerBlockEntity) place(base, ModBlocks.CONTROLLER.get().defaultBlockState());
        var itemDrawer =
                (StorageDrawerBlockEntity) place(base.north(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        place(base.above(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        var fluidDrawer =
                (FluidDrawerBlockEntity) place(base.south(), FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var gasDrawer = (GasDrawerBlockEntity) place(base.west(), GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        var storage =
                (EntangledPatternStorageBlockEntity)
                        place(
                                base.east(),
                                EntangledFeature.STORAGE_BLOCK
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.EAST));
        // Green entangled cable line going east: +2, +3, +4
        for (int dx = 2; dx <= 4; dx++) {
            place(base.offset(dx, 0, 0), EntangledFeature.CABLE_BLOCK.get().defaultBlockState());
        }
        // 3 Entangled Providers pointing NORTH into 3 separate standalone machine containers (not on main network!)
        place(
                base.offset(2, 0, -1),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.NORTH));
        Container machineChest = (Container) place(base.offset(2, 0, -2), Blocks.CHEST.defaultBlockState());

        place(
                base.offset(3, 0, -1),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.NORTH));
        var machineFluid =
                (FluidDrawerBlockEntity)
                        place(base.offset(3, 0, -2), FluidFeature.DRAWER_BLOCK.get().defaultBlockState());

        place(
                base.offset(4, 0, -1),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.NORTH));
        var machineGas =
                (GasDrawerBlockEntity) place(base.offset(4, 0, -2), GasFeature.DRAWER_BLOCK.get().defaultBlockState());

        controller.getEnergyStorage().setEnergyDirectly(50_000);
        NetworkGraph.rebuildNetwork(level, base, controller.getNetwork());
        ResourceNetwork network = controller.getNetwork();
        network.setActive(true);
        storage.refreshProviders();
        check(
                machineFluid.getNetwork() == null && machineGas.getNetwork() == null,
                "entangled machine tanks remain isolated from main resource network");

        // Seed main network storage
        insertItem(itemDrawer, new ItemStack(Items.IRON_INGOT, 10));
        insertFluid(fluidDrawer.getFluidHandler(null), water, 10_000);
        check(gasDrawer.getChemicalHandler().insert(0, OXYGEN, 5_000L, false) == 5_000L, "seeded oxygen gas drawer");

        // Install pattern: 1 Iron Ingot + 1000 mB Water + 250 mB Oxygen -> 1 Diamond
        PatternData recipe =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT, 1)),
                        List.of(new ItemStack(Items.DIAMOND, 1)),
                        true,
                        List.of(),
                        List.of(PatternResourceEntry.ofFluid(water, 1_000L), PatternResourceEntry.ofGas(OXYGEN, 250L)),
                        List.of());
        storage.getPatternInventory().setStackInSlot(0, encodedCard(recipe));

        // Request 2 Diamonds
        check(network.requestCraft(recipe, 2), "request mixed item+fluid+gas craft for 2 cycles");
        check(
                storage.isBusy()
                        && storage.getBufferedFluidAmount(water) == 1_000L
                        && storage.getBufferedChemicalAmount(OXYGEN) == 250L,
                "entangled storage reserves 1 cycle of water and oxygen upfront");

        // Verify mid-craft NBT reload preserves fluid & gas memory buffers
        TagValueOutput savedOut = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        storage.saveWithFullMetadata(savedOut);
        var copy = new EntangledPatternStorageBlockEntity(storage.getBlockPos(), storage.getBlockState());
        copy.loadWithComponents(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedOut.buildResult()));
        check(
                copy.getBufferedFluidAmount(water) == 1_000L && copy.getBufferedChemicalAmount(OXYGEN) == 250L,
                "Crafter NBT save/load preserves buffered fluids and gases");

        // Tick until cycle 1 pushes iron, water, and oxygen into all 3 external machine endpoints
        for (int t = 0; t < 160; t++) {
            storage.serverTick();
            if (machineFluid.getStoredAmount() >= 1_000 && machineGas.getStoredAmount() >= 250L) {
                break;
            }
        }
        check(
                machineChest.getItem(0).is(Items.IRON_INGOT)
                        && machineFluid.getStoredAmount() == 1_000
                        && water.equals(machineFluid.getStoredFluid())
                        && machineGas.getStoredAmount() == 250L
                        && OXYGEN.equals(machineGas.getStoredChemical()),
                "ordered processing pushes iron to chest, 1000 mB water to fluid tank, and 250 mB oxygen to gas tank");

        // Machine outputs 1 Diamond into its chest -> tick collects it and finishes cycle 1
        machineChest.setItem(0, new ItemStack(Items.DIAMOND, 1));
        for (int t = 0; t < 120; t++) {
            storage.serverTick();
            if (storage.getRemainingCount() == 1) {
                break;
            }
        }
        check(
                storage.getRemainingCount() == 1 && network.getStoredCount(new ItemStack(Items.DIAMOND)) == 1,
                "cycle 1 completes upon diamond return into network");

        // Reserve cycle 2 buffers, then cancel job -> reserved water & oxygen must return to main network!
        check(
                storage.tryReserveUpfront()
                        && storage.getBufferedFluidAmount(water) == 1_000L
                        && storage.getBufferedChemicalAmount(OXYGEN) == 250L,
                "cycle 2 reserves water and oxygen into crafter buffers before cancel");
        long waterBeforeCancel = network.getStoredFluidAmount(water) + storage.getBufferedFluidAmount(water);
        long oxygenBeforeCancel = network.getStoredChemicalAmount(OXYGEN) + storage.getBufferedChemicalAmount(OXYGEN);
        int jobId = storage.getCurrentJobId();
        check(jobId > 0 && network.cancelJob(jobId), "cancel active mixed fluid/gas job");
        check(!storage.isBusy(), "storage becomes idle after cancel");
        check(
                storage.getBufferedFluidAmount(water) == 0L
                        && storage.getBufferedChemicalAmount(OXYGEN) == 0L
                        && network.getStoredFluidAmount(water) == waterBeforeCancel
                        && network.getStoredChemicalAmount(OXYGEN) == oxygenBeforeCancel,
                "cancelling job refunds reserved water and oxygen back to network without loss");
    }

    private void fluidToGasSubCraftChainAndReturnCapabilities() {
        BlockPos base = nextBase();
        var controller = (ControllerBlockEntity) place(base, ModBlocks.CONTROLLER.get().defaultBlockState());
        var itemDrawer =
                (StorageDrawerBlockEntity) place(base.north(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        place(base.above(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        var fluidDrawer =
                (FluidDrawerBlockEntity) place(base.south(), FluidFeature.DRAWER_BLOCK.get().defaultBlockState());
        var gasDrawer = (GasDrawerBlockEntity) place(base.west(), GasFeature.DRAWER_BLOCK.get().defaultBlockState());
        place(base.east(), ModBlocks.CABLE.get().defaultBlockState());

        // Machine A (Water -> Hydrogen) at base + (1, 0, -1), facing NORTH
        var machineA =
                (EntangledPatternStorageBlockEntity)
                        place(
                                base.offset(1, 0, -1),
                                EntangledFeature.STORAGE_BLOCK
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.NORTH));
        place(base.offset(1, 0, -2), EntangledFeature.CABLE_BLOCK.get().defaultBlockState());
        place(
                base.offset(1, 0, -3),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.NORTH));
        var tankA =
                (FluidDrawerBlockEntity)
                        place(base.offset(1, 0, -4), FluidFeature.DRAWER_BLOCK.get().defaultBlockState());

        // Machine B (Iron + Hydrogen -> Emerald) at base + (2, 0, 0), facing EAST
        var machineB =
                (EntangledPatternStorageBlockEntity)
                        place(
                                base.offset(2, 0, 0),
                                EntangledFeature.STORAGE_BLOCK
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.EAST));
        place(base.offset(3, 0, 0), EntangledFeature.CABLE_BLOCK.get().defaultBlockState());
        place(base.offset(4, 0, 0), EntangledFeature.CABLE_BLOCK.get().defaultBlockState());
        place(
                base.offset(3, 0, 1),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.SOUTH));
        Container barrelB = (Container) place(base.offset(3, 0, 2), Blocks.BARREL.defaultBlockState());
        place(
                base.offset(4, 0, 1),
                EntangledFeature.PROVIDER_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(EntangledProviderBlock.FACING, Direction.SOUTH));
        var gasTankB =
                (GasDrawerBlockEntity) place(base.offset(4, 0, 2), GasFeature.DRAWER_BLOCK.get().defaultBlockState());

        controller.getEnergyStorage().setEnergyDirectly(50_000);
        NetworkGraph.rebuildNetwork(level, base, controller.getNetwork());
        ResourceNetwork network = controller.getNetwork();
        network.setActive(true);
        machineA.refreshProviders();
        machineB.refreshProviders();

        insertItem(itemDrawer, new ItemStack(Items.IRON_INGOT, 4));
        insertFluid(fluidDrawer.getFluidHandler(null), water, 4_000);

        PatternResourceEntry water1B = PatternResourceEntry.ofFluid(water, 1_000L);
        PatternResourceEntry hydrogen500 = PatternResourceEntry.ofGas(HYDROGEN, 500L);

        PatternData electrolyze =
                new PatternData(List.of(), List.of(), true, List.of(), List.of(water1B), List.of(hydrogen500));
        PatternData infuseEmerald =
                new PatternData(
                        List.of(new ItemStack(Items.IRON_INGOT, 1)),
                        List.of(new ItemStack(Items.EMERALD, 1)),
                        true,
                        List.of(),
                        List.of(hydrogen500),
                        List.of());
        machineA.getPatternInventory().setStackInSlot(0, encodedCard(electrolyze));
        machineB.getPatternInventory().setStackInSlot(0, encodedCard(infuseEmerald));

        check(
                network.getAllAvailablePatterns().size() == 2,
                "network exposes both gas-only pattern and item+gas pattern without deduplication collision");
        check(
                network.findPatternForResourceOutput(hydrogen500) != null,
                "planner resolves gas-producing sub-pattern for Hydrogen");

        // Request 1 Emerald with 0 Hydrogen in storage -> must schedule Electrolyze sub-craft automatically!
        check(network.requestCraft(infuseEmerald, 1), "request Emerald with missing Hydrogen triggers sub-craft");
        check(
                machineA.isBusy() && machineB.isBusy(),
                "both Electrolyzer (sub-craft) and Infuser (root craft) are scheduled");
        check(
                network.getInFlightResourceCraftAmount(hydrogen500) == 500L,
                "in-flight gas craft accounting reports 500 mB Hydrogen");

        // Tick Machine A so it pushes 1000 mB Water into tankA
        for (int t = 0; t < 120; t++) {
            machineA.serverTick();
            if (tankA.getStoredAmount() >= 1_000) {
                break;
            }
        }
        check(
                tankA.getStoredAmount() == 1_000 && machineA.isWaitingForOutput(),
                "fluid-only sub-craft pushed 1000 mB Water and waits for Hydrogen output");

        // Push 500 mB Hydrogen into Machine A via its Chemical Return Capability!
        long returned = machineA.getChemicalReturnHandler().insert(0, HYDROGEN, 500L, false);
        check(returned == 500L, "Machine A chemical return capability accepts 500 mB Hydrogen into network");
        check(
                !machineA.isBusy() && network.getStoredChemicalAmount(HYDROGEN) == 500L,
                "Hydrogen return finishes Machine A sub-craft and deposits 500 mB Hydrogen into network");

        // Now tick Machine B: it reserves Iron + the newly produced 500 mB Hydrogen and delivers both!
        for (int t = 0; t < 160; t++) {
            machineB.serverTick();
            if (gasTankB.getStoredAmount() >= 500L) {
                break;
            }
        }
        check(
                barrelB.getItem(0).is(Items.IRON_INGOT) && gasTankB.getStoredAmount() == 500L,
                "Machine B consumed produced Hydrogen and delivered Iron + Hydrogen to endpoints");

        // Return 1 Emerald into Machine B's barrel -> tick completes root craft!
        barrelB.setItem(0, new ItemStack(Items.EMERALD, 1));
        for (int t = 0; t < 120; t++) {
            machineB.serverTick();
            if (!machineB.isBusy()) {
                break;
            }
        }
        check(
                !machineB.isBusy() && network.getStoredCount(new ItemStack(Items.EMERALD)) == 1,
                "root Emerald craft completes after gas sub-craft chain");
    }

    private void standaloneCrafterFluidMachineAndRollback() {
        BlockPos base = nextBase();
        var controller = (ControllerBlockEntity) place(base, ModBlocks.CONTROLLER.get().defaultBlockState());
        var fluidVault =
                (FluidVaultBlockEntity) place(base.north(), FluidFeature.VAULT_BLOCK.get().defaultBlockState());
        var crafter =
                (CrafterBlockEntity)
                        place(
                                base.east(),
                                ModBlocks.CRAFTER
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.EAST));
        var reactor = (FluidReactorEntity) place(base.offset(2, 0, 0), FLUID_REACTOR.get().defaultBlockState());

        controller.getEnergyStorage().setEnergyDirectly(50_000);
        NetworkGraph.rebuildNetwork(level, base, controller.getNetwork());
        ResourceNetwork network = controller.getNetwork();
        network.setActive(true);

        insertFluid(fluidVault.getFluidHandler(null), water, 4_000);

        PatternData boil =
                new PatternData(
                        List.of(),
                        List.of(),
                        true,
                        List.of(),
                        List.of(PatternResourceEntry.ofFluid(water, 500L)),
                        List.of(PatternResourceEntry.ofFluid(lava, 500L)));
        crafter.getPatternInventory().setStackInSlot(0, encodedCard(boil));
        check(
                crafter.hasConnectedMachineFor(boil),
                "standalone Crafter detects fluid-only machine via Capabilities.Fluid.BLOCK");
        check(network.requestCraft(boil, 1), "standalone Crafter starts fluid-to-fluid job");

        for (int t = 0; t < 100; t++) {
            crafter.serverTick();
            if (reactor.tanks.getAmountAsLong(0) >= 500L) {
                break;
            }
        }
        check(
                reactor.tanks.getAmountAsLong(0) == 500L && water.equals(reactor.tanks.getResource(0)),
                "standalone Crafter pushes 500 mB Water into fluid reactor");

        // Test Crafter Fluid Return capability with an aborted transaction first (must NOT credit!)
        ResourceHandler<FluidResource> returnCap =
                level.getCapability(Capabilities.Fluid.BLOCK, crafter.getBlockPos(), Direction.EAST);
        check(returnCap != null, "Crafter exposes Capabilities.Fluid.BLOCK return sink");
        try (Transaction aborted = Transaction.openRoot()) {
            check(returnCap.insert(0, lava, 500, aborted) == 500, "simulated lava return succeeds inside tx");
        }
        crafter.serverTick();
        check(
                crafter.isBusy() && network.getStoredFluidAmount(lava) == 0L,
                "aborted fluid return transaction never falsely completes craft or adds fluid");

        // Now commit the 500 mB Lava return transaction!
        try (Transaction commit = Transaction.openRoot()) {
            check(returnCap.insert(0, lava, 500, commit) == 500, "committed lava return inserts 500 mB");
            commit.commit();
        }
        crafter.serverTick();
        check(
                !crafter.isBusy() && network.getStoredFluidAmount(lava) == 500L,
                "committed fluid return completes standalone Crafter fluid job and stores 500 mB Lava");
    }

    /** Minimal non-network test machine exposing NeoForge Capabilities.Fluid.BLOCK. */
    public static final class FluidReactorBlock extends Block implements EntityBlock {
        public FluidReactorBlock(Properties properties) {
            super(properties);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new FluidReactorEntity(pos, state);
        }
    }

    public static final class FluidReactorEntity extends BlockEntity {
        final FluidStacksResourceHandler tanks = new FluidStacksResourceHandler(2, 16_000);

        public FluidReactorEntity(BlockPos pos, BlockState state) {
            super(FLUID_REACTOR_ENTITY.get(), pos, state);
        }
    }
}
