package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Real block capabilities, transactions, authoritative ghost menus, portable loot and NBT round trips. */
final class BulkStorageChecks {
    private final ServerLevel level;
    private final FakePlayer player;
    private int nextFixture;
    private int checks;

    private BulkStorageChecks(ServerLevel level) {
        this.level = level;
        player =
                new FakePlayer(
                        level,
                        new GameProfile(UUID.fromString("b5fc4654-df8c-4a24-bd11-a443b9951329"), "BulkStorageChecks"));
    }

    static int run(ServerLevel level) {
        BulkStorageChecks suite = new BulkStorageChecks(level);
        suite.baseCapabilityAndTransactions();
        suite.exactComponentsAndOrdinaryStackLimits();
        suite.controllerLimitsAndRecovery();
        suite.authoritativeClicks();
        suite.shiftTransfers();
        suite.menuSynchronization();
        suite.persistenceAndValidation();
        suite.physicalBreakAndPlacement();
        suite.player.containerMenu = suite.player.inventoryMenu;
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Bulk storage: " + message);
        }
    }

    private BulkStorageBlockEntity storage() {
        BlockPos pos = new BlockPos(320 + nextFixture++ * 8, 120, 320);
        level.getChunkAt(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        return (BulkStorageBlockEntity) level.getBlockEntity(pos);
    }

    private BulkStorageMenu menu(BulkStorageBlockEntity storage) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            player.getInventory().setItem(slot, ItemStack.EMPTY);
        }
        BlockPos pos = storage.getBlockPos();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        BulkStorageMenu menu = new BulkStorageMenu(400 + nextFixture, player.getInventory(), storage);
        player.containerMenu = menu;
        return menu;
    }

    private ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private void store(BulkStorageBlockEntity storage, int cell, ItemResource resource, int amount) {
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    storage.getItemHandler().insert(cell, resource, amount, transaction) == amount,
                    "fixture inserts exactly " + amount + " into cell " + cell);
            transaction.commit();
        }
    }

    private void baseCapabilityAndTransactions() {
        BulkStorageBlockEntity storage = storage();
        check(
                storage.getActiveSlots() == 27
                        && storage.getCellCapacity() == 64
                        && storage.getItemHandler().size() == 54
                        && !storage.hasActiveNetwork(),
                "new storage has 27 active cells of 64 and 54 physical cells without a controller");
        for (Direction side : Direction.values()) {
            ResourceHandler<ItemResource> handler =
                    level.getCapability(Capabilities.Item.BLOCK, storage.getBlockPos(), side);
            check(handler != null && handler.size() == 54, "capability exposes all physical cells from " + side);
            try (Transaction transaction = Transaction.openRoot()) {
                check(
                        handler.insert(26, iron(), 100, transaction) == 64
                                && handler.insert(27, iron(), 1, transaction) == 0
                                && handler.insert(-1, iron(), 1, transaction) == 0
                                && handler.insert(54, iron(), 1, transaction) == 0,
                        "base insertion fills the last open cell and rejects closed and invalid cells from " + side);
            }
            check(
                    storage.getTotalStored() == 0 && storage.getResource(26).isEmpty(),
                    "aborted insertion restores both exact identity and count from " + side);
        }
        ResourceHandler<ItemResource> handler = storage.getItemHandler();
        try (Transaction root = Transaction.openRoot()) {
            handler.insert(0, iron(), 17, root);
            try (Transaction nested = Transaction.open(root)) {
                handler.extract(0, iron(), 9, nested);
                handler.insert(1, ItemResource.of(Items.GOLD_INGOT), 5, nested);
            }
            check(
                    storage.getCellCount(0) == 17 && storage.getResource(1).isEmpty(),
                    "nested abort restores only inner changes across multiple cell identities");
            try (Transaction nested = Transaction.open(root)) {
                handler.insert(1, ItemResource.of(Items.GOLD_INGOT), 5, nested);
                nested.commit();
            }
        }
        check(
                storage.getTotalStored() == 0 && storage.getUsedCells() == 0,
                "root abort also restores committed nested insertion");
        store(storage, 0, iron(), 64);
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    handler.extract(0, ItemResource.of(Items.GOLD_INGOT), 4, transaction) == 0
                            && handler.extract(0, iron(), 7, transaction) == 7,
                    "extraction requires exact resource and changes only the requested amount");
        }
        check(storage.getCellCount(0) == 64, "aborted extraction restores the complete stored amount");
    }

    private void exactComponentsAndOrdinaryStackLimits() {
        BulkStorageBlockEntity storage = storage();
        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Identical name required"));
        ItemResource namedIron = ItemResource.of(named);
        store(storage, 0, namedIron, 64);
        store(storage, 1, namedIron, 19);
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    storage.getItemHandler().insert(0, iron(), 1, transaction) == 0
                            && storage.getItemHandler().extract(0, iron(), 1, transaction) == 0,
                    "a renamed item does not merge with or extract as its unmodified item identity");
        }
        ItemStack container = new ItemStack(Items.SHULKER_BOX);
        container.set(
                DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 5))));
        store(storage, 2, ItemResource.of(container), 64);
        store(storage, 3, ItemResource.of(Items.ENDER_PEARL), 64);
        store(storage, 4, ItemResource.of(Items.IRON_SWORD), 64);
        check(
                storage.getCellCount(2) == 64 && storage.getCellCount(3) == 64 && storage.getCellCount(4) == 64,
                "raw custom container data, stack-16 resources and identical nonstackable tools use cell capacity");
        BulkStorageMenu menu = menu(storage);
        for (int cell : new int[] {2, 3, 4}) {
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(cell, 0, ContainerInput.PICKUP, player);
            check(
                    menu.getCarried().getCount() == menu.getCarried().getMaxStackSize(),
                    "cursor extraction obeys the real item maximum for cell " + cell);
            menu.clicked(cell, 0, ContainerInput.PICKUP, player);
            check(
                    menu.getCarried().isEmpty() && storage.getCellCount(cell) == 64,
                    "putting back the bounded cursor restores the exact stored count for cell " + cell);
        }
        check(
                ItemStack.isSameItemSameComponents(storage.getCellStack(2), container),
                "container contents and all item components remain attached to stored identities");
    }

    private ControllerBlockEntity controller(BulkStorageBlockEntity storage) {
        BlockPos pos = storage.getBlockPos().north(3);
        level.getChunkAt(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        ControllerBlockEntity controller = (ControllerBlockEntity) level.getBlockEntity(pos);
        ResourceNetwork network = new ResourceNetwork(level, pos);
        network.addNode(storage);
        network.setActive(true);
        return controller;
    }

    private void upgrade(ControllerBlockEntity controller, int slotLevel, int capacityLevel) {
        List<Integer> levels = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        levels.set(DevelopmentAttribute.STORAGE_SLOTS.ordinal(), slotLevel);
        levels.set(DevelopmentAttribute.STORAGE_CELL_CAPACITY.ordinal(), capacityLevel);
        var tag = controller.saveCustomOnly(level.registryAccess());
        tag.put(
                "ControllerDevelopment",
                ControllerData.CODEC
                        .encodeStart(
                                RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()),
                                new ControllerData(levels, List.of(), 0))
                        .getOrThrow());
        controller.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
    }

    private void controllerLimitsAndRecovery() {
        BulkStorageBlockEntity storage = storage();
        ControllerBlockEntity controller = controller(storage);
        int[] capacities = {64, 256, 512, 1_024, 2_048, 4_096};
        for (int level = 0; level < capacities.length; level++) {
            upgrade(controller, 0, level);
            storage.restoreData(BulkStorageData.EMPTY);
            try (Transaction transaction = Transaction.openRoot()) {
                check(
                        storage.getCellCapacity() == capacities[level]
                                && storage.getActiveSlots() == 27
                                && storage.getItemHandler().insert(0, iron(), capacities[level] + 7, transaction)
                                        == capacities[level],
                        "capacity level " + level + " independently supplies " + capacities[level] + " items per cell");
                transaction.commit();
            }
        }
        int[] activeCells = {27, 36, 45, 54};
        for (int level = 0; level < activeCells.length; level++) {
            upgrade(controller, level, 0);
            check(
                    storage.getActiveSlots() == activeCells[level] && storage.getCellCapacity() == 64,
                    "slot level " + level + " independently opens " + activeCells[level] + " cells");
        }
        upgrade(controller, 3, 5);
        storage.restoreData(BulkStorageData.EMPTY);
        store(storage, 0, iron(), 4_096);
        store(storage, 53, ItemResource.of(Items.DIAMOND), 3_001);
        BulkStorageMenu menu = menu(storage);
        storage.setNetwork(null);
        menu.broadcastChanges();
        check(
                storage.getActiveSlots() == 27
                        && storage.getCellCapacity() == 64
                        && menu.getCellCount(0) == 4_096
                        && menu.getCellCount(53) == 3_001
                        && menu.getCellStack(53).is(Items.DIAMOND),
                "disconnect downgrades limits while the open menu retains overflow and closed occupied cells");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    storage.getItemHandler().insert(0, iron(), 1, transaction) == 0
                            && storage.getItemHandler().insert(53, ItemResource.of(Items.DIAMOND), 1, transaction) == 0
                            && storage.getItemHandler().extract(53, ItemResource.of(Items.DIAMOND), 2_999, transaction)
                                    == 2_999,
                    "overflow and closed cells reject new insertion while every retained item remains extractable");
            transaction.commit();
        }
        menu.clicked(53, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().is(Items.DIAMOND)
                        && menu.getCarried().getCount() == 2
                        && storage.getResource(53).isEmpty(),
                "server cursor recovers the last items from a closed cell");
        storage.setNetwork(new ResourceNetwork(level, controller.getBlockPos()));
        check(
                storage.getActiveSlots() == 54
                        && storage.getCellCapacity() == 4_096
                        && storage.getCellCount(0) == 4_096,
                "reconnection restores controller bonuses without rewriting contents");
        storage.getNetwork().setActive(false);
        check(
                storage.getActiveSlots() == 27 && storage.getCellCapacity() == 64 && storage.getCellCount(0) == 4_096,
                "an inactive controller network preserves contents and applies the base limits");
    }

    private void authoritativeClicks() {
        BulkStorageBlockEntity storage = storage();
        BulkStorageMenu menu = menu(storage);
        check(
                menu.slots.size() == 90
                        && !menu.slots.get(0).mayPlace(new ItemStack(Items.IRON_INGOT))
                        && !menu.slots.get(0).mayPickup(player),
                "54 ghost cells cannot be manipulated by vanilla slot transfers");
        menu.setCarried(new ItemStack(Items.IRON_INGOT, 37));
        menu.clicked(0, 1, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 36 && storage.getCellCount(0) == 1,
                "right click inserts exactly one real cursor item");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().isEmpty() && storage.getCellCount(0) == 37,
                "left click inserts the remaining real cursor stack");
        menu.clicked(0, 1, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 19 && storage.getCellCount(0) == 18,
                "empty-cursor right click extracts the rounded-up half of a normal stack");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 5));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 5 && storage.getCellCount(0) == 37,
                "incompatible cursor cannot replace or overwrite a cell identity");
        for (ContainerInput input : ContainerInput.values()) {
            if (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE) {
                continue;
            }
            menu.clicked(0, 0, input, player);
            check(
                    menu.getCarried().is(Items.GOLD_INGOT)
                            && menu.getCarried().getCount() == 5
                            && storage.getCellCount(0) == 37,
                    "ghost cell rejects unsupported click type " + input);
        }
        menu.clicked(27, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 5 && storage.getCellCount(27) == 0,
                "cursor insertion cannot populate a closed empty cell");
        menu.setCarried(ItemStack.EMPTY);
        BlockPos pos = storage.getBlockPos();
        player.setPos(pos.getX() + 20, pos.getY(), pos.getZ());
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().isEmpty() && storage.getCellCount(0) == 37,
                "distant player cannot extract from a stale open menu");
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        player.containerMenu = player.inventoryMenu;
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().isEmpty() && storage.getCellCount(0) == 37,
                "a former menu cannot mutate storage after the owner closes it");
        player.containerMenu = menu;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(menu.getCarried().isEmpty(), "removed or replaced block cannot be accessed through its former menu");
    }

    private int playerCount(ItemResource resource) {
        int total = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (resource.matches(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private void shiftTransfers() {
        BulkStorageBlockEntity storage = storage();
        BulkStorageMenu menu = menu(storage);
        store(storage, 5, iron(), 60);
        player.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 10));
        check(
                !menu.quickMoveStack(player, 54).isEmpty()
                        && storage.getCellCount(5) == 64
                        && storage.getCellCount(0) == 6
                        && player.getInventory().getItem(9).isEmpty(),
                "shift insertion fills matching cells before an earlier empty cell and consumes the exact player"
                        + " stack");
        storage.restoreData(BulkStorageData.EMPTY);
        for (int cell = 0; cell < 27; cell++) {
            store(storage, cell, iron(), 64);
        }
        player.getInventory().setItem(9, new ItemStack(Items.GOLD_INGOT, 11));
        check(
                menu.quickMoveStack(player, 54).isEmpty()
                        && player.getInventory().getItem(9).getCount() == 11
                        && storage.getCellCount(27) == 0,
                "full active storage preserves player leftovers and never spills into closed cells");
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        check(
                menu.quickMoveStack(player, 0).isEmpty() && storage.getCellCount(0) == 64,
                "full player inventory prevents free extraction or loss on shift click");
        player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 61));
        check(
                !menu.quickMoveStack(player, 0).isEmpty()
                        && storage.getCellCount(0) == 61
                        && player.getInventory().getItem(0).getCount() == 64
                        && playerCount(iron()) == 64,
                "partial inventory space transfers exactly three items and leaves the remainder in storage");
    }

    private void menuSynchronization() {
        BulkStorageBlockEntity storage = storage();
        ControllerBlockEntity controller = controller(storage);
        upgrade(controller, 3, 5);
        store(storage, 0, iron(), 4_096);
        store(storage, 53, ItemResource.of(Items.ENDER_PEARL), 4_095);
        BulkStorageMenu source = menu(storage);
        BulkStorageMenu remote = new BulkStorageMenu(499, player.getInventory(), (BulkStorageBlockEntity) null);
        source.addSlotListener(
                new ContainerListener() {
                    @Override
                    public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {
                        check(
                                slot >= 54 || stack.isEmpty() || stack.getCount() == 1,
                                "container packets carry count-one sample identities for cell " + slot);
                        remote.getSlot(slot).set(stack.copy());
                    }

                    @Override
                    public void dataChanged(AbstractContainerMenu menu, int index, int value) {
                        remote.setData(index, (short) value);
                    }
                });
        source.broadcastChanges();
        check(
                remote.getCellCount(0) == 4_096
                        && remote.getCellCount(53) == 4_095
                        && remote.getTotalStored() == 8_191
                        && remote.getUsedCells() == 2
                        && remote.getActiveSlots() == 54
                        && remote.getCellCapacity() == 4_096
                        && remote.hasActiveNetwork()
                        && remote.isExposedToNetwork(),
                "integer container packets preserve exact counts, totals, controller limits and connection mode");
        storage.setNetwork(null);
        source.broadcastChanges();
        check(
                remote.getActiveSlots() == 27
                        && remote.getCellCapacity() == 64
                        && !remote.hasActiveNetwork()
                        && !remote.isExposedToNetwork()
                        && remote.getCellCount(53) == 4_095
                        && remote.getCellStack(53).getCount() == 1,
                "already-open remote menu receives downgrade limits without hiding any retained occupied cell");
    }

    private void persistenceAndValidation() {
        BulkStorageBlockEntity storage = storage();
        List<BulkStorageData.Cell> cells = new ArrayList<>();
        for (int cell = 0; cell < 54; cell++) {
            cells.add(
                    new BulkStorageData.Cell(
                            cell, cell % 2 == 0 ? iron() : ItemResource.of(Items.GOLD_INGOT), 4_096 - cell));
        }
        BulkStorageData expected = new BulkStorageData(cells);
        cells.clear();
        check(expected.cells().size() == 54, "data component defensively copies the caller's cell list");
        storage.restoreData(expected);
        var saved = storage.saveCustomOnly(level.registryAccess());
        storage.restoreData(BulkStorageData.EMPTY);
        storage.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                storage.getStorageData().equals(expected)
                        && storage.getCellCount(53) == 4_043
                        && storage.getActiveSlots() == 27
                        && storage.getCellCapacity() == 64,
                "actual block save/load preserves all 54 identities and oversized counts while disconnected");
        var ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        var encoded = BulkStorageData.CODEC.encodeStart(ops, expected).getOrThrow();
        check(
                BulkStorageData.CODEC.parse(ops, encoded).getOrThrow().equals(expected),
                "bounded resource/count codec round trip preserves every physical cell");
        var invalidCell =
                (net.minecraft.nbt.CompoundTag)
                        BulkStorageData.Cell.CODEC
                                .encodeStart(ops, new BulkStorageData.Cell(0, iron(), 1))
                                .getOrThrow();
        var invalidResource = (net.minecraft.nbt.CompoundTag) invalidCell.get("resource");
        var invalidComponents = new net.minecraft.nbt.CompoundTag();
        invalidComponents.putInt("minecraft:max_damage", 100);
        invalidResource.put("components", invalidComponents);
        check(
                BulkStorageData.Cell.CODEC.parse(ops, invalidCell).error().isPresent(),
                "invalid stackable damage component combination returns a codec error without throwing");
        boolean duplicateRejected = false;
        try {
            new BulkStorageData(
                    List.of(new BulkStorageData.Cell(0, iron(), 1), new BulkStorageData.Cell(0, iron(), 2)));
        } catch (IllegalArgumentException expectedFailure) {
            duplicateRejected = true;
        }
        check(
                duplicateRejected,
                "duplicate physical cell indices are rejected instead of silently overwriting contents");
        for (int count : new int[] {-1, 0, 4_097, Integer.MAX_VALUE}) {
            boolean rejected = false;
            try {
                new BulkStorageData.Cell(0, iron(), count);
            } catch (IllegalArgumentException expectedFailure) {
                rejected = true;
            }
            check(rejected, "invalid persisted count is rejected: " + count);
        }
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    storage.getItemHandler().extract(53, ItemResource.of(Items.GOLD_INGOT), 4_043, transaction)
                            == 4_043,
                    "every item in the last closed persisted cell remains available through automation");
            transaction.commit();
        }
        check(
                storage.getCellCount(53) == 0 && storage.getResource(53).isEmpty(),
                "full recovery clears both the separate count and resource identity");
    }

    private void physicalBreakAndPlacement() {
        BulkStorageBlockEntity storage = storage();
        ItemStack named = new ItemStack(Items.ENDER_PEARL);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Portable component"));
        BulkStorageData expected =
                new BulkStorageData(
                        List.of(
                                new BulkStorageData.Cell(0, iron(), 4_096),
                                new BulkStorageData.Cell(53, ItemResource.of(named), 3_333)));
        storage.restoreData(expected);
        BulkStorageMenu oldMenu = menu(storage);
        BlockPos pos = storage.getBlockPos();
        AABB area = new AABB(pos).inflate(2);
        for (ItemEntity previous : level.getEntitiesOfClass(ItemEntity.class, area)) {
            previous.discard();
        }
        check(level.destroyBlock(pos, true, player), "normal server break removes the physical storage block");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(
                drops.size() == 1
                        && drops.getFirst().getItem().is(BulkStorageFeature.ITEM.get())
                        && drops.getFirst().getItem().getCount() == 1,
                "normal loot produces one portable storage item and no separate duplicated contents");
        ItemStack dropped = drops.getFirst().getItem().copy();
        check(
                expected.equals(dropped.get(BulkStorageFeature.DATA.get())) && dropped.getMaxStackSize() == 1,
                "drop component retains exact counts and item components, and portable blocks do not stack");
        oldMenu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(oldMenu.getCarried().isEmpty(), "breaking a block invalidates an already open storage menu");
        check(
                !level.destroyBlock(pos, true, player) && level.getEntitiesOfClass(ItemEntity.class, area).size() == 1,
                "repeated removal cannot duplicate the dropped block or contents");
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, dropped);
        BlockPlaceContext context =
                new BlockPlaceContext(
                        level,
                        player,
                        InteractionHand.MAIN_HAND,
                        dropped,
                        new BlockHitResult(
                                Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false));
        ((BlockItem) dropped.getItem()).place(context);
        var restored = level.getBlockEntity(pos);
        check(
                restored instanceof BulkStorageBlockEntity && dropped.isEmpty(),
                "actual block item placement consumes the portable item");
        BulkStorageBlockEntity placed = (BulkStorageBlockEntity) restored;
        check(
                expected.equals(placed.getStorageData())
                        && placed.getActiveSlots() == 27
                        && placed.getCellCapacity() == 64,
                "placement restores every retained cell and derives base limits at the new disconnected location");
        BulkStorageMenu recovered = menu(placed);
        recovered.clicked(53, 0, ContainerInput.PICKUP, player);
        check(
                recovered.getCarried().getCount() == 16
                        && ItemResource.of(named).matches(recovered.getCarried())
                        && placed.getCellCount(53) == 3_317,
                "closed overflow cell remains recoverable after physical break and placement with real stack limit");
        for (ItemEntity drop : drops) {
            drop.discard();
        }
    }
}
