package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterPackets;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.menu.AutocraftTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.FilterManagerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.GridMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CancelCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.CraftResourceRecord;
import io.github.c_like_900.simpleresourcenetwork.network.payload.GridActionPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ModNetworking;
import io.github.c_like_900.simpleresourcenetwork.network.payload.RequestCraftPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncActiveJobsPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncCraftablePayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncGridItemsPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.PatternEditPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumLink;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalConfig;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalActionPayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalSettingsMenu;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Adversarial interleavings on the dedicated server thread with two independent server-side players. Payloads use their
 * real codecs and registered handler methods; the context only replaces the network-to-main-thread queue. These checks
 * do not represent two real protocol clients or exercise a client renderer.
 */
final class MultiplayerAdversarialChecks {
    private final ServerLevel level;
    private int fixtureIndex;
    private int checks;

    private MultiplayerAdversarialChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new MultiplayerAdversarialChecks(level);
        suite.lastItemAndDelayedPackets();
        suite.delayedSnapshots();
        suite.competingPayments();
        suite.sharedFilterRevisions();
        suite.sharedPatternConservation();
        suite.sharedPatternRevisions();
        suite.wirelessOwnershipAndLifecycle();
        suite.competingCraftReservations();
        suite.quantumStockConservation();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Multiplayer adversarial: " + message);
        }
    }

    private TerminalCheckFixture fixture() {
        return new TerminalCheckFixture(level, new BlockPos(12_000 + fixtureIndex++ * 32, 130, 12_000), "AdversarialA");
    }

    private FakePlayer second(TerminalCheckFixture fixture) {
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "AdversarialB"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(fixture.pos.getX() + .5, fixture.pos.getY(), fixture.pos.getZ() + 2.5);
        return player;
    }

    private GridMenu grid(TerminalCheckFixture fixture, ServerPlayer player, int id) {
        player.setItemInHand(InteractionHand.MAIN_HAND, fixture.terminal(TerminalData.LEGACY));
        var menu = new GridMenu(id, player.getInventory(), fixture.pos, true, level);
        player.containerMenu = menu;
        return menu;
    }

    private <T> T wire(StreamCodec<RegistryFriendlyByteBuf, T> codec, T payload) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            codec.encode(buffer, payload);
            T decoded = codec.decode(buffer);
            check(!buffer.isReadable(), "payload codec consumes the full message");
            return decoded;
        } finally {
            buffer.release();
        }
    }

    private static IPayloadContext context(ServerPlayer player, List<Runnable> queue) {
        return (IPayloadContext)
                Proxy.newProxyInstance(
                        IPayloadContext.class.getClassLoader(),
                        new Class<?>[] {IPayloadContext.class},
                        (proxy, method, arguments) -> {
                            return switch (method.getName()) {
                                case "player" -> player;
                                case "listener" -> player.connection;
                                case "enqueueWork" -> {
                                    queue.add((Runnable) arguments[0]);
                                    yield CompletableFuture.completedFuture(null);
                                }
                                default -> throw new UnsupportedOperationException(method.getName());
                            };
                        });
    }

    private static void drain(List<Runnable> queue) {
        var pending = List.copyOf(queue);
        queue.clear();
        pending.forEach(Runnable::run);
    }

    private void extract(ServerPlayer player, GridMenu menu, ItemStack sample, int amount) {
        var queue = new ArrayList<Runnable>();
        ModNetworking.handleGridAction(
                wire(GridActionPayload.STREAM_CODEC, new GridActionPayload(menu.containerId, sample, amount, true)),
                context(player, queue));
        drain(queue);
    }

    private void lastItemAndDelayedPackets() {
        var fixture = fixture();
        var other = second(fixture);
        var first = grid(fixture, fixture.player, 201);
        var second = grid(fixture, other, 202);
        fixture.stock(List.of(new ItemStack(Items.DIAMOND)));
        var queue = new ArrayList<Runnable>();
        ModNetworking.handleGridAction(
                wire(
                        GridActionPayload.STREAM_CODEC,
                        new GridActionPayload(first.containerId, new ItemStack(Items.DIAMOND), 64, true)),
                context(fixture.player, queue));
        ModNetworking.handleGridAction(
                wire(
                        GridActionPayload.STREAM_CODEC,
                        new GridActionPayload(second.containerId, new ItemStack(Items.DIAMOND), 64, true)),
                context(other, queue));
        drain(queue);
        check(
                first.getCarried().getCount() + second.getCarried().getCount() == 1
                        && fixture.storage.getTotalStored() == 0,
                "two players requesting the last diamond in one server tick receive exactly one item in total");
        extract(other, second, new ItemStack(Items.DIAMOND), 64);
        check(second.getCarried().isEmpty(), "replaying the losing extraction cannot recreate the last item");

        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 128)));
        first.setCarried(ItemStack.EMPTY);
        extract(fixture.player, first, new ItemStack(Items.IRON_INGOT), Integer.MAX_VALUE);
        check(
                first.getCarried().getCount() == 64 && fixture.storage.getTotalStored() == 64,
                "malicious extraction amount cannot create an overstacked cursor");
        first.setCarried(ItemStack.EMPTY);
        extract(fixture.player, first, new ItemStack(Items.IRON_INGOT), -1);
        check(
                first.getCarried().isEmpty() && fixture.storage.getTotalStored() == 64,
                "negative extraction has no effect");
        var delayed = new ArrayList<Runnable>();
        ModNetworking.handleGridAction(
                new GridActionPayload(first.containerId, new ItemStack(Items.IRON_INGOT), 1, true),
                context(fixture.player, delayed));
        var replacement = grid(fixture, fixture.player, 203);
        drain(delayed);
        check(
                replacement.getCarried().isEmpty() && fixture.storage.getTotalStored() == 64,
                "an old queued grid packet cannot withdraw into the replacement menu");
        first.extractToHand(new ItemStack(Items.IRON_INGOT), 1);
        check(
                first.getCarried().isEmpty() && fixture.storage.getTotalStored() == 64,
                "a closed grid reference cannot perform direct server-side extraction");
        first.insertFromHand(other);
        check(!first.stillValid(other), "a foreign player cannot borrow the first player's menu capability");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        other.containerMenu = other.inventoryMenu;
    }

    private void competingPayments() {
        var fixture = fixture();
        var other = second(fixture);
        var attribute = DevelopmentAttribute.ENERGY_EFFICIENCY;
        fixture.stock(DevelopmentConfig.cost(attribute, 1));
        var first = new ControllerMenu(211, fixture.player.getInventory(), fixture.controller);
        var second = new ControllerMenu(212, other.getInventory(), fixture.controller);
        fixture.player.containerMenu = first;
        other.containerMenu = second;
        first.broadcastChanges();
        second.broadcastChanges();
        check(
                first.getSnapshot().attributes().get(attribute.ordinal()).affordable()
                        && second.getSnapshot().attributes().get(attribute.ordinal()).affordable(),
                "both users can hold the same affordable quote before either pays");
        first.clickMenuButton(fixture.player, attribute.ordinal());
        second.clickMenuButton(other, attribute.ordinal());
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1 && fixture.storage.getTotalStored() == 0,
                "two purchases of one controller level spend one exact payment and grant one level");
        second.clickMenuButton(other, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE);
        check(
                fixture.controller.getDevelopmentLevel(attribute) == 1 && fixture.storage.getTotalStored() == 0,
                "the second player cannot use the stale quote to buy an unfunded next level");

        var terminalA = fixture.terminal(TerminalData.FRESH);
        var terminalB = terminalA.copy();
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, terminalA);
        other.setItemInHand(InteractionHand.MAIN_HAND, terminalB);
        var settingsA =
                new TerminalSettingsMenu(
                        213, fixture.player.getInventory(), terminalA, InteractionHand.MAIN_HAND, false);
        var settingsB =
                new TerminalSettingsMenu(214, other.getInventory(), terminalB, InteractionHand.MAIN_HAND, false);
        fixture.player.containerMenu = settingsA;
        other.containerMenu = settingsB;
        var upgrade = TerminalUpgrade.CRAFTING;
        fixture.stock(TerminalConfig.cost(upgrade, 1));
        settingsA.apply(fixture.player, buy(settingsA, terminalA, upgrade));
        settingsB.apply(other, buy(settingsB, terminalB, upgrade));
        check(
                TerminalData.get(terminalA).level(upgrade) + TerminalData.get(terminalB).level(upgrade) == 1
                        && fixture.storage.getTotalStored() == 0,
                "two separately owned NBT-identical terminals compete for one payment without duplicate upgrades");
        check(
                !settingsB.getState().accepted() && TerminalData.get(terminalB).revision() == 0,
                "losing terminal purchase leaves its component and revision unchanged");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        other.containerMenu = other.inventoryMenu;
    }

    private void delayedSnapshots() {
        var fixture = fixture();
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, fixture.terminal(TerminalData.LEGACY));
        var first = new SnapshotGrid(281, fixture.player, fixture);
        fixture.player.containerMenu = first;
        var queue = new ArrayList<Runnable>();
        var pattern = new PatternData(List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.DIAMOND), true);
        var items =
                wire(
                        SyncGridItemsPayload.STREAM_CODEC,
                        new SyncGridItemsPayload(first.containerId, List.of(new ItemStack(Items.IRON_INGOT, 7))));
        var patterns =
                wire(SyncCraftablePayload.STREAM_CODEC, new SyncCraftablePayload(first.containerId, List.of(pattern)));
        ModNetworking.handleSyncGridItems(items, context(fixture.player, queue));
        ModNetworking.handleSyncCraftable(patterns, context(fixture.player, queue));
        drain(queue);
        check(
                first.itemSnapshots == 1 && first.patternSnapshots == 1,
                "matching item and pattern snapshots reach their exact destination menu");
        ModNetworking.handleSyncGridItems(items, context(fixture.player, queue));
        ModNetworking.handleSyncCraftable(patterns, context(fixture.player, queue));
        var replacement = new SnapshotGrid(282, fixture.player, fixture);
        fixture.player.containerMenu = replacement;
        drain(queue);
        check(
                replacement.itemSnapshots == 0 && replacement.patternSnapshots == 0,
                "queued item and pattern snapshots cannot overwrite a replacement terminal's view");
        var jobs = new SnapshotJobs(283, fixture.player, fixture);
        fixture.player.containerMenu = jobs;
        var snapshot =
                wire(
                        SyncActiveJobsPayload.STREAM_CODEC,
                        new SyncActiveJobsPayload(jobs.containerId, List.of(), List.of()));
        ModNetworking.handleSyncActiveJobs(snapshot, context(fixture.player, queue));
        drain(queue);
        check(jobs.snapshots == 1, "matching job snapshot reaches the exact jobs menu");
        ModNetworking.handleSyncActiveJobs(snapshot, context(fixture.player, queue));
        var replacementJobs = new SnapshotJobs(284, fixture.player, fixture);
        fixture.player.containerMenu = replacementJobs;
        drain(queue);
        check(replacementJobs.snapshots == 0, "queued job snapshot cannot overwrite a replacement jobs menu");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
    }

    private static final class SnapshotGrid extends GridMenu {
        private int itemSnapshots;
        private int patternSnapshots;

        SnapshotGrid(int id, ServerPlayer player, TerminalCheckFixture fixture) {
            super(id, player.getInventory(), fixture.pos, true, fixture.level);
        }

        @Override
        public void setClientStoredItems(List<ItemStack> items) {
            super.setClientStoredItems(items);
            itemSnapshots++;
        }

        @Override
        public void setClientCraftablePatterns(List<PatternData> patterns) {
            super.setClientCraftablePatterns(patterns);
            patternSnapshots++;
        }
    }

    private static final class SnapshotJobs extends AutocraftTerminalMenu {
        private int snapshots;

        SnapshotJobs(int id, ServerPlayer player, TerminalCheckFixture fixture) {
            super(id, player.getInventory(), fixture.pos, fixture.level);
        }

        @Override
        public void setClientData(List<ActiveCraftRecord> jobs, List<CraftResourceRecord> resources) {
            super.setClientData(jobs, resources);
            snapshots++;
        }
    }

    private static TerminalActionPayload buy(TerminalSettingsMenu menu, ItemStack terminal, TerminalUpgrade upgrade) {
        return new TerminalActionPayload(
                menu.containerId,
                1,
                TerminalData.get(terminal).revision(),
                TerminalActionPayload.BUY,
                upgrade.ordinal(),
                0,
                0,
                0,
                0,
                0,
                false);
    }

    private void sharedFilterRevisions() {
        var fixture = fixture();
        var other = second(fixture);
        var first = new FilterManagerMenu(221, fixture.player.getInventory(), fixture.controller);
        var second = new FilterManagerMenu(222, other.getInventory(), fixture.controller);
        fixture.player.containerMenu = first;
        other.containerMenu = second;
        int revision = fixture.controller.getFilterRevision();
        var categoryA = new TerminalFilter(UUID.randomUUID().toString(), "Iron", "minecraft:iron_ingot", 0, List.of());
        var categoryB = new TerminalFilter(UUID.randomUUID().toString(), "Gold", "minecraft:gold_ingot", 1, List.of());
        first.handleEdit(
                fixture.player,
                wire(
                        FilterPackets.Edit.STREAM_CODEC,
                        new FilterPackets.Edit(
                                first.containerId, revision, FilterPackets.Edit.UPSERT, categoryA.id(), categoryA, 0)));
        second.handleEdit(
                other,
                wire(
                        FilterPackets.Edit.STREAM_CODEC,
                        new FilterPackets.Edit(
                                second.containerId,
                                revision,
                                FilterPackets.Edit.UPSERT,
                                categoryB.id(),
                                categoryB,
                                1)));
        check(
                fixture.controller.getTerminalFilters().size() == 1
                        && fixture.controller.getTerminalFilters().getFirst().id().equals(categoryA.id()),
                "stale second-player filter edit refreshes instead of overwriting the winner");
        int current = fixture.controller.getFilterRevision();
        second.handleEdit(
                other,
                new FilterPackets.Edit(first.containerId, current, FilterPackets.Edit.DELETE, categoryA.id(), null, 0));
        check(
                fixture.controller.getFilterRevision() == current,
                "a filter packet with another menu id cannot mutate shared categories");
        second.handleEdit(
                other,
                new FilterPackets.Edit(
                        second.containerId, current, FilterPackets.Edit.UPSERT, categoryB.id(), categoryB, 1));
        check(
                fixture.controller.getTerminalFilters().size() == 2,
                "second player can retry against the current shared filter revision");
        other.setGameMode(GameType.SPECTATOR);
        second.handleEdit(
                other,
                new FilterPackets.Edit(
                        second.containerId,
                        fixture.controller.getFilterRevision(),
                        FilterPackets.Edit.DELETE,
                        categoryA.id(),
                        null,
                        0));
        check(
                !second.stillValid(other) && fixture.controller.getTerminalFilters().size() == 2,
                "switching to spectator revokes a live filter editor");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        other.containerMenu = other.inventoryMenu;
    }

    private PatternTerminalBlockEntity encoder(TerminalCheckFixture fixture) {
        BlockPos position = fixture.pos.south();
        level.setBlock(position, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState(), 3);
        var encoder = (PatternTerminalBlockEntity) level.getBlockEntity(position);
        encoder.setProcessingMode(true);
        encoder.setGhostSlot(0, new ItemStack(Items.IRON_INGOT));
        encoder.setOutputPreview(new ItemStack(Items.DIAMOND));
        return encoder;
    }

    private PatternTerminalMenu patternMenu(ServerPlayer player, PatternTerminalBlockEntity encoder, int id) {
        var menu = new PatternTerminalMenu(id, player.getInventory(), encoder);
        player.containerMenu = menu;
        menu.broadcastChanges();
        return menu;
    }

    private int inventoryCount(Player player, net.minecraft.world.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private void sharedPatternConservation() {
        var fixture = fixture();
        var other = second(fixture);
        var encoder = encoder(fixture);
        encoder.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get()));
        var encoded = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(
                encoded, new PatternData(List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.DIAMOND), true));
        encoder.setOutputPattern(encoded);
        var first = patternMenu(fixture.player, encoder, 231);
        var second = patternMenu(other, encoder, 232);
        first.clicked(109, 0, ContainerInput.PICKUP, fixture.player);
        second.clicked(109, 0, ContainerInput.PICKUP, other);
        check(
                first.getCarried().getCount() == 1
                        && second.getCarried().isEmpty()
                        && encoder.getOutputPattern().isEmpty(),
                "two users cannot pick up the same encoded pattern before a normal menu broadcast");
        first.quickMoveStack(fixture.player, 108);
        second.quickMoveStack(other, 108);
        check(
                inventoryCount(fixture.player, ModItems.BLANK_PATTERN.get())
                                        + inventoryCount(other, ModItems.BLANK_PATTERN.get())
                                == 1
                        && encoder.getInputPattern().isEmpty(),
                "two shift-clicks conserve one shared blank pattern even while the second viewer is stale");
        first.quickMoveStack(other, 108);
        check(
                inventoryCount(other, ModItems.BLANK_PATTERN.get()) == 0,
                "foreign-player shift-click cannot borrow another encoder menu");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        first.clicked(108, 0, ContainerInput.PICKUP, fixture.player);
        check(encoder.getInputPattern().isEmpty(), "closed physical encoder cannot restore its cached input");
        first.removed(fixture.player);
        int dropped =
                level.getEntitiesOfClass(ItemEntity.class, fixture.player.getBoundingBox().inflate(4)).stream()
                        .map(ItemEntity::getItem)
                        .filter(stack -> stack.is(ModItems.CRAFTING_PATTERN.get()))
                        .mapToInt(ItemStack::getCount)
                        .sum();
        check(
                inventoryCount(fixture.player, ModItems.CRAFTING_PATTERN.get()) + dropped == 1
                        && first.getCarried().isEmpty()
                        && encoder.getOutputPattern().isEmpty(),
                "closing the winning menu returns or drops exactly its real carried encoded pattern once");
        other.containerMenu = other.inventoryMenu;
    }

    private void sharedPatternRevisions() {
        var fixture = fixture();
        var other = second(fixture);
        var encoder = encoder(fixture);
        var first = patternMenu(fixture.player, encoder, 241);
        var second = patternMenu(other, encoder, 242);
        int staleRevision = second.editorRevision();
        check(
                first.applyEdit(
                        wire(
                                PatternEditPayload.STREAM_CODEC,
                                new PatternEditPayload(
                                        first.containerId,
                                        first.editorRevision(),
                                        0,
                                        new ItemStack(Items.IRON_INGOT),
                                        2,
                                        PatternStep.DEFAULT)),
                        fixture.player),
                "first player updates a shared processing ghost using its real editor packet");
        check(
                !second.applyEdit(
                                new PatternEditPayload(
                                        second.containerId,
                                        staleRevision,
                                        0,
                                        new ItemStack(Items.IRON_INGOT),
                                        3,
                                        PatternStep.DEFAULT),
                                other)
                        && encoder.getGhostSlot(0).getCount() == 2,
                "stale popup detects another player's edit before the second viewer receives its next broadcast");
        check(
                !second.applyEdit(
                        new PatternEditPayload(
                                first.containerId,
                                second.editorRevision(),
                                0,
                                new ItemStack(Items.IRON_INGOT, 2),
                                3,
                                PatternStep.DEFAULT),
                        other),
                "foreign editor container id is rejected");
        check(
                second.applyEdit(
                                new PatternEditPayload(
                                        second.containerId,
                                        second.editorRevision(),
                                        0,
                                        new ItemStack(Items.IRON_INGOT, 2),
                                        3,
                                        PatternStep.DEFAULT),
                                other)
                        && encoder.getGhostSlot(0).getCount() == 3,
                "current second-player revision can update the same physical terminal");
        first.setCarried(new ItemStack(Items.EMERALD, 7));
        first.clicked(0, 0, ContainerInput.PICKUP, other);
        check(
                encoder.getGhostSlot(0).getCount() == 3 && first.getCarried().getCount() == 7,
                "foreign ghost clicks cannot alter shared ghosts or the owner's real cursor");
        other.setGameMode(GameType.SPECTATOR);
        second.clicked(0, 1, ContainerInput.PICKUP, other);
        check(
                !second.clickMenuButton(other, 1) && encoder.getGhostSlot(0).getCount() == 3,
                "spectator cannot clear or click ghosts through an existing encoder");
        level.setBlock(encoder.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(encoder.getBlockPos(), ModBlocks.PATTERN_TERMINAL.get().defaultBlockState(), 3);
        check(
                !first.stillValid(fixture.player) && !first.clickMenuButton(fixture.player, 1),
                "replacing a physical encoder with the same block type revokes old block-entity authority");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        other.containerMenu = other.inventoryMenu;
    }

    private void wirelessOwnershipAndLifecycle() {
        var fixture = fixture();
        var other = second(fixture);
        var menu = grid(fixture, fixture.player, 251);
        ItemStack original = fixture.player.getMainHandItem();
        fixture.stock(List.of(new ItemStack(Items.DIAMOND, 8)));
        var duplicate = original.copy();
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, duplicate);
        extract(fixture.player, menu, new ItemStack(Items.DIAMOND), 1);
        check(
                !menu.stillValid(fixture.player)
                        && menu.getCarried().isEmpty()
                        && fixture.storage.getTotalStored() == 8,
                "identical copied NBT cannot satisfy an existing exact-stack wireless session");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, original);
        fixture.player.getInventory().setItem(9, original);
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(
                !menu.stillValid(fixture.player),
                "moving the captured terminal out of its original hand revokes its session");
        fixture.player.getInventory().setItem(9, ItemStack.EMPTY);
        other.setItemInHand(InteractionHand.MAIN_HAND, original);
        check(!menu.stillValid(other), "transferring the actual terminal cannot transfer its old menu authority");
        fixture.player.setItemInHand(InteractionHand.MAIN_HAND, original);
        other.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        fixture.player.setGameMode(GameType.SPECTATOR);
        extract(fixture.player, menu, new ItemStack(Items.DIAMOND), 1);
        check(
                !menu.stillValid(fixture.player) && fixture.storage.getTotalStored() == 8,
                "wireless server extraction is revoked immediately on spectator transition");
        fixture.player.setGameMode(GameType.SURVIVAL);
        fixture.player.setHealth(0);
        extract(fixture.player, menu, new ItemStack(Items.DIAMOND), 1);
        check(
                !menu.stillValid(fixture.player) && fixture.storage.getTotalStored() == 8,
                "dead server-side player cannot use its pending extraction packet");
        fixture.player.setHealth(fixture.player.getMaxHealth());
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        extract(fixture.player, menu, new ItemStack(Items.DIAMOND), 1);
        check(
                fixture.storage.getTotalStored() == 8,
                "closing the menu as during disconnect rejects a pending wireless packet");
        other.containerMenu = other.inventoryMenu;
    }

    private void competingCraftReservations() {
        var fixture = fixture();
        var other = second(fixture);
        var pattern = new PatternData(List.of(new ItemStack(Items.IRON_INGOT)), new ItemStack(Items.DIAMOND), true);
        var crafters = new ArrayList<CrafterBlockEntity>();
        for (Direction direction : List.of(Direction.WEST, Direction.NORTH)) {
            BlockPos position = fixture.pos.relative(direction);
            level.setBlock(
                    position, ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, direction), 3);
            level.setBlock(position.relative(direction), Blocks.BARREL.defaultBlockState(), 3);
            var crafter = (CrafterBlockEntity) level.getBlockEntity(position);
            var template = new ItemStack(ModItems.CRAFTING_PATTERN.get());
            CraftingPatternItem.setPatternData(template, pattern);
            crafter.getPatternInventory().setStackInSlot(0, template);
            crafters.add(crafter);
        }
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT)));
        var first = grid(fixture, fixture.player, 261);
        var second = grid(fixture, other, 262);
        var queue = new ArrayList<Runnable>();
        var network = fixture.controller.getNetwork();
        int nextId = network.getNextJobId();
        for (int count : List.of(0, -1, ResourceNetwork.MAX_CRAFT_REQUEST_COUNT + 1, Integer.MAX_VALUE)) {
            ModNetworking.handleRequestCraft(
                    wire(RequestCraftPayload.STREAM_CODEC, new RequestCraftPayload(first.containerId, pattern, count)),
                    context(fixture.player, queue));
            drain(queue);
            check(
                    network.getActiveJobsMap().isEmpty()
                            && network.getNextJobId() == nextId
                            && crafters.stream().noneMatch(CrafterBlockEntity::isBusy)
                            && fixture.storage.getTotalStored() == 1,
                    "malformed order count " + count + " rejects before ids, queues or resource reservations change");
        }
        var forged = new PatternData(List.of(new ItemStack(Items.DIAMOND)), new ItemStack(Items.EMERALD), true);
        ModNetworking.handleRequestCraft(
                wire(RequestCraftPayload.STREAM_CODEC, new RequestCraftPayload(first.containerId, forged, 1)),
                context(fixture.player, queue));
        drain(queue);
        check(
                network.getActiveJobsMap().isEmpty()
                        && network.getNextJobId() == nextId
                        && crafters.stream().noneMatch(CrafterBlockEntity::isBusy)
                        && fixture.storage.getTotalStored() == 1,
                "forged uninstalled root recipe cannot start its installed diamond subrecipe or reserve iron");
        for (ServerPlayer player : List.of(fixture.player, other)) {
            ModNetworking.handleRequestCraft(
                    wire(
                            RequestCraftPayload.STREAM_CODEC,
                            new RequestCraftPayload(player.containerMenu.containerId, pattern, 1)),
                    context(player, queue));
        }
        drain(queue);
        check(
                network.getActiveJobsMap().size() == 2 && crafters.stream().allMatch(CrafterBlockEntity::isBusy),
                "two independent players create two distinct craft jobs on the same network");
        check(
                fixture.storage.getTotalStored() == 0
                        && crafters.stream().filter(CrafterBlockEntity::isWaitingForResources).count() == 1,
                "only one of two simultaneous craft jobs reserves the last ingredient");
        var owner = crafters.stream().filter(crafter -> !crafter.isWaitingForResources()).findFirst().orElseThrow();
        var waiting = crafters.stream().filter(CrafterBlockEntity::isWaitingForResources).findFirst().orElseThrow();
        int ownerId = owner.getCurrentJobId();
        int waitingId = waiting.getCurrentJobId();
        var monitor = new AutocraftTerminalMenu(263, fixture.player.getInventory(), fixture.pos, level);
        fixture.player.containerMenu = monitor;
        ModNetworking.handleCancelCraft(
                wire(
                        CancelCraftPayload.STREAM_CODEC,
                        new CancelCraftPayload(first.containerId, ownerId, owner.getBlockPos())),
                context(fixture.player, queue));
        ModNetworking.handleRequestCraft(
                new RequestCraftPayload(second.containerId + 99, pattern, 1), context(other, queue));
        drain(queue);
        check(
                owner.isBusy() && network.getActiveJobsMap().size() == 2 && fixture.storage.getTotalStored() == 0,
                "foreign cancellation and request container ids cannot change another open menu's jobs");
        ModNetworking.handleCancelCraft(
                wire(
                        CancelCraftPayload.STREAM_CODEC,
                        new CancelCraftPayload(monitor.containerId, ownerId, owner.getBlockPos())),
                context(fixture.player, queue));
        drain(queue);
        check(
                !owner.isBusy() && fixture.storage.getTotalStored() == 1,
                "canceling the winning reservation returns exactly one ingredient");
        check(
                waiting.tryReserveUpfront() && fixture.storage.getTotalStored() == 0,
                "the waiting player's job can reserve the returned ingredient exactly once");
        ModNetworking.handleCancelCraft(
                new CancelCraftPayload(monitor.containerId, waitingId, waiting.getBlockPos()),
                context(fixture.player, queue));
        drain(queue);
        ModNetworking.handleCancelCraft(
                new CancelCraftPayload(monitor.containerId, waitingId, waiting.getBlockPos()),
                context(fixture.player, queue));
        drain(queue);
        check(
                crafters.stream().noneMatch(CrafterBlockEntity::isBusy)
                        && fixture.storage.getTotalStored() == 1
                        && network.getActiveJobsMap().isEmpty(),
                "cancel plus replay returns all reservations once and leaves no active jobs or duplicate ingredients");
        ModNetworking.handleRequestCraft(
                wire(
                        RequestCraftPayload.STREAM_CODEC,
                        new RequestCraftPayload(monitor.containerId, pattern, ResourceNetwork.MAX_CRAFT_REQUEST_COUNT)),
                context(fixture.player, queue));
        drain(queue);
        check(
                network.getActiveJobsMap().size() == 1
                        && network.getActiveJobsMap().values().iterator().next().rootTotal
                                == ResourceNetwork.MAX_CRAFT_REQUEST_COUNT
                        && fixture.storage.getTotalStored() == 0,
                "the documented maximum request remains accepted and reserves only actual available stock");
        ModNetworking.handleCancelCraft(
                new CancelCraftPayload(monitor.containerId, -1, BlockPos.ZERO), context(fixture.player, queue));
        drain(queue);
        check(
                network.getActiveJobsMap().isEmpty()
                        && crafters.stream().noneMatch(CrafterBlockEntity::isBusy)
                        && fixture.storage.getTotalStored() == 1,
                "canceling the maximum request returns its real reservation without producing requested output");
        var cycle = new PatternData(List.of(new ItemStack(Items.DIAMOND)), new ItemStack(Items.IRON_INGOT), true);
        var cycleTemplate = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(cycleTemplate, cycle);
        crafters.get(1).getPatternInventory().setStackInSlot(0, cycleTemplate);
        fixture.stock(List.of());
        nextId = network.getNextJobId();
        ModNetworking.handleRequestCraft(
                wire(RequestCraftPayload.STREAM_CODEC, new RequestCraftPayload(monitor.containerId, pattern, 1)),
                context(fixture.player, queue));
        drain(queue);
        check(
                network.getActiveJobsMap().isEmpty()
                        && network.getNextJobId() == nextId
                        && crafters.stream().noneMatch(CrafterBlockEntity::isBusy)
                        && fixture.storage.getTotalStored() == 0,
                "cyclic iron-to-diamond-to-iron dependency rejects atomically without recursion or orphan tasks");
        fixture.player.containerMenu = fixture.player.inventoryMenu;
        other.containerMenu = other.inventoryMenu;
    }

    private void quantumStockConservation() {
        var fixture = fixture();
        var other = second(fixture);
        var data =
                TerminalData.FRESH
                        .withLevel(TerminalUpgrade.QUANTUM, 1)
                        .withRules(
                                List.of(
                                        new QuantumRule(
                                                4, ItemResource.of(Items.IRON_INGOT), QuantumRule.SUPPLY, 16, true)))
                        .withEnabled(true);
        fixture.player.getInventory().setItem(15, fixture.terminal(data));
        other.getInventory().setItem(15, fixture.terminal(data));
        fixture.stock(List.of(new ItemStack(Items.IRON_INGOT, 23)));
        int energy = fixture.controller.getEnergyStorage().getEnergyStored();
        int moved = QuantumLink.runPass(fixture.player) + QuantumLink.runPass(other);
        check(
                moved == 23
                        && fixture.player.getInventory().getItem(4).getCount() == 16
                        && other.getInventory().getItem(4).getCount() == 7
                        && fixture.storage.getTotalStored() == 0,
                "two player quantum links divide twenty-three shared items into sixteen and seven without overdraw");
        check(
                fixture.controller.getEnergyStorage().getEnergyStored()
                        == energy - 2 * TerminalConfig.operationEnergy(),
                "each positive quantum transfer pays its operation charge exactly once");
        check(
                QuantumLink.runPass(fixture.player) == 0 && QuantumLink.runPass(other) == 0,
                "repeating both quantum ticks cannot duplicate depleted stock");
    }
}
