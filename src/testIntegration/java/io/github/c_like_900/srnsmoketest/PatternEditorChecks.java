package io.github.c_like_900.srnsmoketest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditorStatePayload;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Uses real item codecs, block persistence and the same server menu methods as network handlers. */
public final class PatternEditorChecks {
    private final ServerLevel level;
    private final FakePlayer player;
    private int checks;
    private final BlockPos position = new BlockPos(280, 120, 280);
    private static final PatternStep ACTION = new PatternStep(PatternStep.Mode.RIGHT_CLICK, true, true, 63);

    private PatternEditorChecks(ServerLevel level) {
        this.level = level;
        player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SRNPatternEditor"));
        player.setPos(position.getX() + 0.5, position.getY(), position.getZ() + 1.5);
    }

    public static int run(ServerLevel level) {
        var suite = new PatternEditorChecks(level);
        suite.codecs();
        suite.physicalMenu();
        suite.wirelessMenu();
        suite.player.containerMenu = suite.player.inventoryMenu;
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Pattern editor: " + message);
        }
    }

    private void rejects(Runnable runnable, String message) {
        boolean rejected = false;
        try {
            runnable.run();
        } catch (IllegalArgumentException | IllegalStateException e) {
            rejected = true;
        }
        check(rejected, message);
    }

    private void codecs() {
        var json = RegistryOps.create(JsonOps.INSTANCE, level.registryAccess());
        ItemStack named = new ItemStack(Items.STICK, 9999);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Sample identity"));
        var data =
                new PatternData(
                        List.of(named, new ItemStack(Items.COAL, 101)),
                        List.of(new ItemStack(Items.DIAMOND, 2)),
                        true,
                        List.of(ACTION, new PatternStep(PatternStep.Mode.LEFT_CLICK, false, false, 0)));
        var encoded = PatternData.CODEC.encodeStart(json, data).getOrThrow();
        var decoded = PatternData.CODEC.parse(json, encoded).getOrThrow();
        check(data.sameRecipe(decoded), "9999/101 counts, custom components and all action flags survive JSON codec");
        check(
                data.equals(decoded) && data.hashCode() == decoded.hashCode(),
                "decoded item-component equality and hashing compare recipe values rather than object identity");
        var nbt = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        check(
                data.sameRecipe(
                        PatternData.CODEC
                                .parse(nbt, PatternData.CODEC.encodeStart(nbt, data).getOrThrow())
                                .getOrThrow()),
                "actual NBT codec keeps metadata and ghost amounts above vanilla count limit");
        check(
                data.hasInteractions() && data.step(1).mode() == PatternStep.Mode.LEFT_CLICK,
                "interaction detection and ordered actions include both click modes");
        check(
                !data.sameRecipe(new PatternData(data.inputs(), data.outputs(), true)),
                "recipe identity distinguishes flags and actions even with matching items");
        var changedTarget =
                new PatternData(
                        data.inputs(),
                        data.outputs(),
                        true,
                        List.of(
                                new PatternStep(ACTION.mode(), ACTION.redstoneAfter(), ACTION.sneaking(), -1),
                                data.step(1)));
        check(!data.sameRecipe(changedTarget), "recipe identity includes endpoint index");
        check(
                new PatternData(
                                List.of(new ItemStack(Items.STICK)),
                                data.outputs(),
                                true,
                                List.of(new PatternStep(PatternStep.Mode.INSERT, true, false, -1)))
                        .hasInteractions(),
                "INSERT plus redstone requires ordered execution too");
        check(
                new PatternData(
                                List.of(new ItemStack(Items.STICK)),
                                data.outputs(),
                                true,
                                List.of(new PatternStep(PatternStep.Mode.INSERT, false, false, 0)))
                        .hasInteractions(),
                "explicit INSERT endpoint must not use legacy routing");
        check(
                data.step(-1).equals(PatternStep.DEFAULT) && data.step(81).equals(PatternStep.DEFAULT),
                "missing input actions use safe defaults");
        named.setCount(1);
        check(data.inputs().getFirst().getCount() == 9999, "constructor retains independent ghost samples");

        var legacy = new JsonObject();
        var ingredients = new JsonArray();
        ingredients.add(ItemStack.CODEC.encodeStart(json, new ItemStack(Items.OAK_LOG)).getOrThrow());
        legacy.add("inputs", ingredients);
        legacy.add("output", ItemStack.CODEC.encodeStart(json, new ItemStack(Items.OAK_PLANKS, 4)).getOrThrow());
        PatternData migrated = PatternData.CODEC.parse(json, legacy).getOrThrow();
        check(
                migrated.output().is(Items.OAK_PLANKS) && migrated.steps().equals(List.of(PatternStep.DEFAULT)),
                "legacy single-output pattern and absent processing metadata remain readable");
        var plain = PatternData.CODEC.encodeStart(json, migrated).getOrThrow().getAsJsonObject();
        check(
                !plain.has("steps") && !plain.has("output"),
                "default action list and legacy duplicate output are omitted");
        legacy.addProperty("is_processing", true);
        check(
                !PatternData.CODEC.parse(json, legacy).getOrThrow().hasInteractions(),
                "old processing recipes default to INSERT");
        JsonObject oversized = legacy.deepCopy();
        JsonArray huge = new JsonArray();
        for (int i = 0; i < 82; i++) {
            huge.add(new JsonObject());
        }
        oversized.add("inputs", huge);
        check(PatternData.CODEC.parse(json, oversized).error().isPresent(), "codec rejects more than 81 inputs");
        oversized = legacy.deepCopy();
        oversized.add("steps", huge);
        check(PatternData.CODEC.parse(json, oversized).error().isPresent(), "codec rejects more than 81 steps");
        oversized = legacy.deepCopy();
        JsonArray tooManyOutputs = new JsonArray();
        for (int i = 0; i < 28; i++) {
            tooManyOutputs.add(new JsonObject());
        }
        oversized.add("outputs", tooManyOutputs);
        check(PatternData.CODEC.parse(json, oversized).error().isPresent(), "codec rejects more than 27 outputs");
        JsonObject invalid = encoded.getAsJsonObject().deepCopy();
        invalid.getAsJsonArray("inputs").get(0).getAsJsonObject().addProperty("count", 10000);
        check(PatternData.CODEC.parse(json, invalid).error().isPresent(), "codec rejects ghost amount above 9999");
        invalid = encoded.getAsJsonObject().deepCopy();
        invalid.getAsJsonArray("steps").get(0).getAsJsonObject().addProperty("target", 64);
        check(PatternData.CODEC.parse(json, invalid).error().isPresent(), "codec rejects endpoint above 63");
        invalid.getAsJsonArray("steps").get(0).getAsJsonObject().addProperty("target", -2);
        check(PatternData.CODEC.parse(json, invalid).error().isPresent(), "codec rejects endpoint below AUTO");
        invalid = encoded.getAsJsonObject().deepCopy();
        invalid.getAsJsonArray("steps").get(0).getAsJsonObject().addProperty("mode", "invent_items");
        check(PatternData.CODEC.parse(json, invalid).error().isPresent(), "codec rejects unknown actions");
        var crafting =
                new PatternData(List.of(new ItemStack(Items.OAK_LOG, 64)), data.outputs(), false, List.of(ACTION));
        check(
                crafting.inputs().getFirst().getCount() == 1
                        && crafting.step(0).equals(PatternStep.DEFAULT)
                        && !crafting.hasInteractions(),
                "vanilla crafting always has one input per cell and no machine actions");
        rejects(
                () -> new PatternData(Collections.nCopies(82, ItemStack.EMPTY), List.of(), true),
                "constructor bounds inputs");
        rejects(
                () -> new PatternData(List.of(), Collections.nCopies(28, ItemStack.EMPTY), true),
                "constructor bounds outputs");
        rejects(() -> new PatternStep(PatternStep.Mode.INSERT, false, false, 64), "constructor bounds endpoint");

        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            PatternData.STREAM_CODEC.encode(buffer, data);
            check(
                    data.sameRecipe(PatternData.STREAM_CODEC.decode(buffer)) && buffer.readableBytes() == 0,
                    "component stream codec keeps counts, flags and exact input order");
            var edit = new PatternEditPayload(71, 9, 80, data.inputs().getFirst(), 9999, ACTION);
            PatternEditPayload.STREAM_CODEC.encode(buffer, edit);
            var editCopy = PatternEditPayload.STREAM_CODEC.decode(buffer);
            check(
                    editCopy.slot() == 80
                            && editCopy.amount() == 9999
                            && editCopy.step().equals(ACTION)
                            && ItemStack.matches(edit.sample(), editCopy.sample()),
                    "server edit packet preserves exact optimistic sample");
            var state = new PatternEditorStatePayload(71, 11, data.steps(), data.inputs().getFirst(), ACTION, false);
            PatternEditorStatePayload.STREAM_CODEC.encode(buffer, state);
            var stateCopy = PatternEditorStatePayload.STREAM_CODEC.decode(buffer);
            check(
                    stateCopy.steps().equals(data.steps())
                            && ItemStack.matches(stateCopy.ghostCursor(), state.ghostCursor()),
                    "client state packet preserves virtual cursor and action metadata");
            buffer.clear();
            buffer.writeVarInt(82);
            rejects(
                    () -> PatternData.STREAM_CODEC.decode(buffer),
                    "stream rejects excessive input count before allocation");
            buffer.clear();
            buffer.writeVarInt(0);
            buffer.writeVarInt(0);
            buffer.writeBoolean(true);
            buffer.writeVarInt(82);
            rejects(
                    () -> PatternData.STREAM_CODEC.decode(buffer),
                    "stream rejects excessive action count before allocation");
            buffer.clear();
            buffer.writeVarInt(3);
            rejects(
                    () -> PatternStep.STREAM_CODEC.decode(buffer),
                    "stream rejects invalid action enum before reading flags");
            buffer.clear();
            buffer.writeVarInt(10000);
            rejects(
                    () -> PatternData.readSample(buffer),
                    "stream rejects ghost amount above 9999 before reading components");
            buffer.clear();
            buffer.writeVarInt(-1);
            rejects(
                    () -> PatternData.readSample(buffer),
                    "stream rejects negative amount rather than silently treating it as empty");
        } finally {
            buffer.release();
        }
    }

    private PatternTerminalMenu open(PatternTerminalBlockEntity entity, boolean wireless) {
        var menu = new PatternTerminalMenu(wireless ? 73 : 72, player.getInventory(), entity, wireless);
        player.containerMenu = menu;
        menu.broadcastChanges();
        return menu;
    }

    private PatternEditPayload edit(PatternTerminalMenu menu, int index, int count, PatternStep step) {
        return new PatternEditPayload(
                menu.containerId, menu.editorRevision(), index, menu.slots.get(index).getItem().copy(), count, step);
    }

    private void physicalMenu() {
        level.getChunkAt(position);
        level.removeBlock(position, false);
        level.setBlock(position, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState(), 3);
        var entity = (PatternTerminalBlockEntity) level.getBlockEntity(position);
        entity.setProcessingMode(true);
        var menu = open(entity, false);
        ItemStack real = new ItemStack(Items.STICK, 7);
        real.set(DataComponents.CUSTOM_NAME, Component.literal("Real item remains real"));
        menu.setCarried(real);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(0).getCount() == 7 && menu.getCarried() == real && real.getCount() == 7,
                "sample placement never consumes or replaces the physical cursor");
        var payload = edit(menu, 0, 9999, ACTION);
        check(
                menu.applyEdit(payload, player)
                        && entity.getGhostSlot(0).getCount() == 9999
                        && entity.getGhostStep(0).equals(ACTION),
                "actual server menu applies amount9999 and processing flags");
        check(!menu.applyEdit(payload, player), "replayed stale popup packet is rejected");
        int revision = menu.editorRevision();
        check(
                !menu.applyEdit(edit(menu, 0, 0, ACTION), player)
                        && !menu.applyEdit(edit(menu, 0, 10000, ACTION), player),
                "menu rejects invalid amounts without mutation");
        check(
                menu.editorRevision() == revision && entity.getGhostSlot(0).getCount() == 9999,
                "invalid packets do not change revision or count");
        var valid = edit(menu, 0, 3, ACTION);
        check(
                !menu.applyEdit(new PatternEditPayload(menu.containerId, revision, -1, real, 3, ACTION), player)
                        && !menu.applyEdit(
                                new PatternEditPayload(menu.containerId, revision, 108, real, 3, ACTION), player),
                "menu rejects out-of-range edit indices");
        check(
                !menu.applyEdit(
                        new PatternEditPayload(menu.containerId + 1, revision, 0, valid.sample(), 3, ACTION), player),
                "menu rejects wrong container id");
        check(
                !menu.applyEdit(
                        new PatternEditPayload(
                                menu.containerId, revision, 0, new ItemStack(Items.DIAMOND, 9999), 3, ACTION),
                        player),
                "forged sample cannot replace item identity");
        var stranger = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SRNStranger"));
        stranger.containerMenu = menu;
        check(!menu.applyEdit(valid, stranger), "another player cannot mutate this menu");
        player.containerMenu = player.inventoryMenu;
        check(!menu.applyEdit(valid, player), "closed menu rejects edits");
        player.containerMenu = menu;

        var concurrentEdit = edit(menu, 0, 4, ACTION);
        entity.setGhostStep(0, new PatternStep(PatternStep.Mode.LEFT_CLICK, false, false, 0));
        check(
                !menu.applyEdit(concurrentEdit, player),
                "another physical viewer's step changes invalidate the popup revision");
        entity.setGhostStep(0, ACTION);
        menu.broadcastChanges();

        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(0).isEmpty()
                        && menu.getGhostCursor().getCount() == 9999
                        && menu.getCarried() == real,
                "LMB picks up a ghost while physical cursor remains untouched");
        menu.clicked(81, 0, ContainerInput.PICKUP, player);
        check(
                menu.getGhostCursor().getCount() == 9999 && entity.getOutputPreview().isEmpty(),
                "input-to-output move is rejected without consuming ghost cursor or discarding action metadata");
        menu.clicked(81, 1, ContainerInput.PICKUP, player);
        menu.clicked(80, 0, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(80).getCount() == 9999
                        && entity.getGhostStep(80).equals(ACTION)
                        && menu.getGhostCursor().isEmpty(),
                "moving to the final input carries action flags and target");
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        check(entity.getGhostSlot(1).getCount() == 7, "second sample copies real cursor without virtual leftovers");
        menu.clicked(80, 0, ContainerInput.PICKUP, player);
        menu.clicked(1, 0, ContainerInput.PICKUP, player);
        menu.clicked(80, 0, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(1).getCount() == 9999
                        && entity.getGhostStep(1).equals(ACTION)
                        && entity.getGhostSlot(80).getCount() == 7
                        && entity.getGhostStep(80).equals(PatternStep.DEFAULT),
                "ghost swap keeps each sample's own metadata");
        menu.clicked(80, 1, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(80).isEmpty() && real.getCount() == 7,
                "RMB clears sample instead of decrementing it");
        menu.clicked(1, 0, ContainerInput.CLONE, player);
        menu.clicked(1, 0, ContainerInput.PICKUP_ALL, player);
        menu.clicked(1, 0, ContainerInput.SWAP, player);
        check(
                entity.getGhostSlot(1).getCount() == 9999 && menu.getCarried() == real,
                "clone and pickup-all cannot create real stacks from ghosts");
        entity.setOutputPreview(0, new ItemStack(Items.COAL, 3));
        entity.setOutputPreview(1, new ItemStack(Items.DIAMOND, 2));
        menu.broadcastChanges();
        menu.clicked(81, 0, ContainerInput.PICKUP, player);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getGhostCursor().is(Items.COAL) && entity.getGhostSlot(0).isEmpty(),
                "output-to-input move is rejected while keeping the virtual output cursor");
        menu.clicked(82, 0, ContainerInput.PICKUP, player);
        menu.clicked(81, 0, ContainerInput.PICKUP, player);
        check(
                entity.getOutputPreview(0).is(Items.DIAMOND)
                        && entity.getOutputPreview(0).getCount() == 2
                        && entity.getOutputPreview(1).is(Items.COAL)
                        && entity.getOutputPreview(1).getCount() == 3
                        && menu.getGhostCursor().isEmpty()
                        && menu.getCarried() == real,
                "output samples move and swap within their own family without changing the real cursor");
        menu.clicked(81, 1, ContainerInput.PICKUP, player);
        menu.clicked(82, 1, ContainerInput.PICKUP, player);
        entity.setOutputPreview(0, new ItemStack(Items.DIAMOND, 2));
        menu.broadcastChanges();
        // Processing output slots accept custom counts up to 9999 (greater than a single stack) with DEFAULT step,
        // while rejecting input-only step flags!
        check(
                !menu.applyEdit(edit(menu, 81, 384, ACTION), player),
                "output slot edit rejects non-default input step metadata");
        check(
                menu.applyEdit(edit(menu, 81, 384, PatternStep.DEFAULT), player)
                        && entity.getOutputPreview(0).getCount() == 384,
                "processing output slot accepts custom count above 64 (384)");
        entity.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get()));
        menu.broadcastChanges();
        check(menu.clickMenuButton(player, 0), "physical menu encodes the edited processing recipe");
        PatternData encoded = CraftingPatternItem.getPatternData(entity.getOutputPattern());
        check(
                encoded.inputs().size() == 1
                        && encoded.inputs().getFirst().getCount() == 9999
                        && encoded.output().getCount() == 384
                        && encoded.step(0).equals(ACTION),
                "encoding compacts sparse inputs, large output counts (384), and matching steps together");
        ItemStack physicalPattern = entity.getOutputPattern().copy();
        var patternNbt =
                ItemStack.CODEC
                        .encodeStart(RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()), physicalPattern)
                        .getOrThrow();
        check(
                encoded.sameRecipe(
                        CraftingPatternItem.getPatternData(
                                ItemStack.CODEC
                                        .parse(RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()), patternNbt)
                                        .getOrThrow())),
                "physical pattern item component persists amount9999 and all flags");
        entity.setOutputPattern(ItemStack.EMPTY);
        entity.clearGrid();
        entity.setInputPattern(physicalPattern);
        check(
                entity.getGhostSlot(0).getCount() == 9999
                        && entity.getOutputPreview(0).getCount() == 384
                        && entity.getGhostStep(0).equals(ACTION),
                "loading encoded item restores large output count and action metadata");
        var saved = entity.saveCustomOnly(level.registryAccess());
        var restored = new PatternTerminalBlockEntity(position, entity.getBlockState());
        restored.setLevel(level);
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                restored.getGhostSlot(0).getCount() == 9999
                        && restored.getOutputPreview(0).getCount() == 384
                        && restored.getGhostStep(0).equals(ACTION),
                "block save/load preserves large input/output ghost counts and step flags");
        check(
                entity.encodePattern()
                        && CraftingPatternItem.getPatternData(entity.getOutputPattern()).sameRecipe(encoded),
                "encoded card can be rewritten in place without requiring another blank card");
        entity.setOutputPattern(ItemStack.EMPTY);
        entity.clearGrid();
        entity.setProcessingMode(false);
        menu.broadcastChanges();
        menu.setCarried(new ItemStack(Items.OAK_LOG, 64));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                entity.getGhostSlot(0).getCount() == 1 && entity.getOutputPreview().getCount() == 4,
                "ordinary3x3 recipe keeps one input and real recipe lookup yields four planks");
        check(
                !menu.applyEdit(edit(menu, 0, 2, PatternStep.DEFAULT), player)
                        && !menu.applyEdit(edit(menu, 0, 1, ACTION), player)
                        && !menu.applyEdit(edit(menu, 81, 64, PatternStep.DEFAULT), player),
                "crafting rejects count multipliers, machine actions, and output count overrides");
        entity.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get()));
        menu.broadcastChanges();
        check(
                menu.clickMenuButton(player, 0)
                        && CraftingPatternItem.getPatternData(entity.getOutputPattern()).inputs().getFirst().getCount()
                                == 1,
                "vanilla crafting encoding does not multiply ingredient requirements");
        menu.setCarried(ItemStack.EMPTY);
    }

    private void wirelessMenu() {
        BlockPos controllerPos = position.east(3);
        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        var controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        var network = new ResourceNetwork(level, controllerPos);
        controller.setNetwork(network);
        network.setActive(true);
        ItemStack terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(controllerPos, level.dimension().identifier().toString()));
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
        var scratch =
                new PatternTerminalBlockEntity(controllerPos, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
        scratch.setLevel(level);
        scratch.setProcessingMode(true);
        var menu = open(scratch, true);
        check(menu.stillValid(player), "wireless editor is authorized by its actual terminal session");
        menu.setCarried(new ItemStack(Items.COAL, 2));
        menu.clicked(8, 0, ContainerInput.PICKUP, player);
        check(
                menu.applyEdit(edit(menu, 8, 101, ACTION), player),
                "wireless menu accepts the same guarded metadata edit");
        scratch.setOutputPreview(0, new ItemStack(Items.DIAMOND));
        scratch.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get()));
        menu.broadcastChanges();
        check(menu.clickMenuButton(player, 0), "wireless menu encodes processing actions");
        PatternData encoded = CraftingPatternItem.getPatternData(scratch.getOutputPattern());
        check(
                encoded.inputs().getFirst().getCount() == 101 && encoded.step(0).equals(ACTION),
                "wireless encoded item retains step metadata after sparse-input compaction");
        ItemStack card = scratch.getOutputPattern().copy();
        scratch.setOutputPattern(ItemStack.EMPTY);
        scratch.clearGrid();
        scratch.setInputPattern(card);
        menu.broadcastChanges();
        check(
                scratch.getGhostStep(0).equals(ACTION)
                        && menu.clickMenuButton(player, 0)
                        && encoded.sameRecipe(CraftingPatternItem.getPatternData(scratch.getOutputPattern())),
                "wireless editor can load and rewrite an existing action pattern");
        scratch.setOutputPattern(ItemStack.EMPTY);
        scratch.setGhostSlot(0, new ItemStack(Items.COAL));
        menu.broadcastChanges();
        var edit = edit(menu, 0, 4, ACTION);
        player.setItemInHand(InteractionHand.MAIN_HAND, terminal.copy());
        check(!menu.applyEdit(edit, player), "replacing wireless terminal invalidates outstanding edit capability");
        menu.setCarried(ItemStack.EMPTY);
        menu.removed(player);
    }
}
