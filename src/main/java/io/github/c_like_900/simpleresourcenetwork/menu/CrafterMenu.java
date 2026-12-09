package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterEnergyMode;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Menu for the Pattern Provider (Поставщик шаблонов). Symmetrical 9-wide layout: - 1 Active craft preview slot (x=7,
 * y=18) - 27 Pattern slots (9x3, x=7, y=50) - 9 Return / input buffer slots (9x1, x=7, y=118) - 27 Player inventory
 * slots (9x3, x=7, y=150) - 9 Player hotbar slots (9x1, x=7, y=210)
 */
public class CrafterMenu extends AbstractContainerMenu {
    private static final int INITIAL_PATTERN_SLOTS = 9;
    private static final int INVENTORY_COLUMNS = 9;
    private static final int INVENTORY_ROWS = 3;
    private static final int SLOT_SPACING = 18;
    private static final int RETURN_BUFFER_SLOTS = 9;
    private static final int ACTIVE_CRAFT_MENU_SLOT = 27;
    private static final int RETURN_BUFFER_START = ACTIVE_CRAFT_MENU_SLOT + 1;
    private static final int PLAYER_INVENTORY_START = RETURN_BUFFER_START + RETURN_BUFFER_SLOTS;
    private static final int PLAYER_HOTBAR_START = PLAYER_INVENTORY_START + 27;
    private static final int PLAYER_INVENTORY_END = PLAYER_HOTBAR_START + INVENTORY_COLUMNS;
    private static final int HIDDEN_COORDINATE = -2000;
    private static final int LOCAL_PATTERNS_TAB = 0;

    // Keep these indices and status values aligned with CrafterBlockEntity.dataAccess.
    private static final int DATA_PROGRESS = 0;
    private static final int DATA_INTERVAL = 1;
    private static final int DATA_REMAINING = 2;
    private static final int DATA_TOTAL = 3;
    private static final int DATA_STATUS = 4;
    private static final int DATA_PATTERN_CAPACITY = 5;
    private static final int DATA_ENERGY_MODE = 6;
    private static final int DATA_ENERGY_UPGRADE_LEVEL = 7;
    private static final int STATUS_CRAFTING = 1;
    private static final int STATUS_WAITING_FOR_RESOURCES = 2;
    private static final int STATUS_WAITING_FOR_MACHINE = 3;
    private static final int STATUS_WAITING_FOR_OUTPUT = 4;
    private static final int STATUS_PROCESSING_FAILED = 5;

    public static final int LOCAL_PATTERN_SLOTS = 27;
    public static final int DATA_COUNT = 8;
    public static final int CYCLE_ENERGY_MODE_BUTTON = 1;
    private final CrafterBlockEntity blockEntity;
    private final ContainerData data;
    private final Container activeCraftContainer = new SimpleContainer(1);
    private final java.util.List<CrafterBlockEntity.ReferencedPatternRecord> referencedPatterns;
    private int currentPatternTab = 0; // 0 = local, 1 = referenced
    private int referencedPage = 0;

    // Client constructor
    public CrafterMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                containerId,
                playerInventory,
                (CrafterBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(DATA_COUNT),
                readReferencedPatterns(extraData));
    }

    private static java.util.List<CrafterBlockEntity.ReferencedPatternRecord> readReferencedPatterns(
            RegistryFriendlyByteBuf extraData) {
        if (extraData.readableBytes() <= 0) {
            return java.util.Collections.emptyList();
        }
        int count = extraData.readVarInt();
        java.util.List<CrafterBlockEntity.ReferencedPatternRecord> referencedPatterns =
                new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos sourcePos = extraData.readBlockPos();
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(extraData);
            referencedPatterns.add(new CrafterBlockEntity.ReferencedPatternRecord(sourcePos, stack));
        }
        return referencedPatterns;
    }

    // Server constructor
    public CrafterMenu(int containerId, Inventory playerInventory, CrafterBlockEntity blockEntity, ContainerData data) {
        this(
                containerId,
                playerInventory,
                blockEntity,
                data,
                blockEntity != null ? blockEntity.getReferencedPatternRecords() : java.util.Collections.emptyList());
    }

    public CrafterMenu(
            int containerId,
            Inventory playerInventory,
            CrafterBlockEntity blockEntity,
            ContainerData data,
            java.util.List<CrafterBlockEntity.ReferencedPatternRecord> referencedPatterns) {
        super(ModMenuTypes.CRAFTER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.referencedPatterns = referencedPatterns != null ? referencedPatterns : java.util.Collections.emptyList();
        this.addDataSlots(data);

        if (blockEntity != null) {
            ItemStack current =
                    (blockEntity.getCurrentJob() != null && blockEntity.isBusy())
                            ? blockEntity.getCurrentJob().output()
                            : ItemStack.EMPTY;
            activeCraftContainer.setItem(0, current);
        }

        // Slots 0..26: 27 Pattern Slots (3 rows x 9 columns at x=8, y=51)
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                int slotIndex = col + row * INVENTORY_COLUMNS;
                this.addSlot(
                        new SlotItemHandler(
                                blockEntity.getPatternInventory(),
                                slotIndex,
                                8 + col * SLOT_SPACING,
                                51 + row * SLOT_SPACING) {
                            @Override
                            public boolean mayPlace(ItemStack stack) {
                                // The client block entity has no network. Use the server-synced capacity for click
                                // prediction.
                                return slotIndex < getActivePatternSlots() && stack.is(ModItems.CRAFTING_PATTERN.get());
                            }

                            @Override
                            public int getMaxStackSize() {
                                return 1;
                            }

                            @Override
                            public int getMaxStackSize(ItemStack stack) {
                                // Keep both placement checks tied to the synchronized menu capacity.
                                return mayPlace(stack) ? 1 : 0;
                            }
                        });
            }
        }

        // Slot 27: Active Craft Display Slot (read-only, at x=8, y=19)
        this.addSlot(
                new Slot(activeCraftContainer, 0, 8, 19) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return false;
                    }
                });

        // Slots 28..36: 9 Return Buffer Slots (1 row x 9 columns at x=8, y=119)
        for (int i = 0; i < RETURN_BUFFER_SLOTS; i++) {
            this.addSlot(new SlotItemHandler(blockEntity.getReturnInventory(), i, 8 + i * SLOT_SPACING, 119));
        }

        // Slots 37..63: Player Inventory (3 rows x 9 columns at x=8, y=151)
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                this.addSlot(
                        new Slot(
                                playerInventory,
                                col + row * INVENTORY_COLUMNS + INVENTORY_COLUMNS,
                                8 + col * SLOT_SPACING,
                                151 + row * SLOT_SPACING));
            }
        }

        // Slots 64..72: Player Hotbar (1 row x 9 columns at x=8, y=211)
        for (int col = 0; col < INVENTORY_COLUMNS; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * SLOT_SPACING, 211));
        }
    }

    public CrafterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public boolean isLocalPatternSlot(Slot slot) {
        return slot != null
                && slot.index >= 0
                && slot.index < LOCAL_PATTERN_SLOTS
                && this.slots.get(slot.index) == slot;
    }

    public int getActivePatternSlots() {
        int synchronizedLimit = data.get(DATA_PATTERN_CAPACITY);
        return synchronizedLimit <= 0 ? INITIAL_PATTERN_SLOTS : Math.min(synchronizedLimit, LOCAL_PATTERN_SLOTS);
    }

    public boolean isLocalPatternSlotOpen(Slot slot) {
        return isLocalPatternSlot(slot) && slot.index < getActivePatternSlots();
    }

    public int getProgress() {
        return data.get(DATA_PROGRESS);
    }

    public int getMaxProgress() {
        return data.get(DATA_INTERVAL);
    }

    public int getRemainingCount() {
        return data.get(DATA_REMAINING);
    }

    public int getTotalCount() {
        return data.get(DATA_TOTAL);
    }

    public boolean isBusy() {
        return data.get(DATA_STATUS) >= STATUS_CRAFTING;
    }

    public boolean isWaitingForResources() {
        return data.get(DATA_STATUS) == STATUS_WAITING_FOR_RESOURCES;
    }

    public boolean isWaitingForMachine() {
        return data.get(DATA_STATUS) == STATUS_WAITING_FOR_MACHINE;
    }

    public boolean isWaitingForOutput() {
        return data.get(DATA_STATUS) == STATUS_WAITING_FOR_OUTPUT;
    }

    public boolean hasProcessingFailed() {
        return data.get(DATA_STATUS) == STATUS_PROCESSING_FAILED;
    }

    public ItemStack getActiveCraftItem() {
        return activeCraftContainer.getItem(0);
    }

    public CrafterEnergyMode getEnergyMode() {
        return CrafterEnergyMode.byId(data.get(DATA_ENERGY_MODE));
    }

    public int getEnergyTransferUpgradeLevel() {
        return Math.max(0, data.get(DATA_ENERGY_UPGRADE_LEVEL));
    }

    public boolean isEnergyTransferUnlocked() {
        return getEnergyTransferUpgradeLevel() > 0;
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId == CYCLE_ENERGY_MODE_BUTTON && stillValid(player) && blockEntity != null) {
            if (blockEntity.cycleEnergyMode()) {
                broadcastChanges();
                return true;
            }
        }
        return false;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null) {
            ItemStack current =
                    (blockEntity.getCurrentJob() != null && blockEntity.isBusy())
                            ? blockEntity.getCurrentJob().output()
                            : ItemStack.EMPTY;
            if (!ItemStack.matches(activeCraftContainer.getItem(0), current)) {
                activeCraftContainer.setItem(0, current);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack originalStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            originalStack = stackInSlot.copy();

            // Closed local slots remain withdrawable; only insertion is limited by the unlocked capacity.
            if (index < LOCAL_PATTERN_SLOTS) {
                if (!this.moveItemStackTo(stackInSlot, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, originalStack);
            }
            // Slot 27 is active craft display: cannot quick move
            else if (index == ACTIVE_CRAFT_MENU_SLOT) {
                return ItemStack.EMPTY;
            }
            // From Return slots (28..36) to player inventory (37..73)
            else if (index >= RETURN_BUFFER_START && index < PLAYER_INVENTORY_START) {
                if (!this.moveItemStackTo(stackInSlot, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, originalStack);
            }
            // From Player Inventory (37..72)
            else {
                if (stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 0, getActivePatternSlots(), false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, RETURN_BUFFER_START, PLAYER_INVENTORY_START, false)) {
                    // Try return slots first, then hotbar / main inventory toggle
                    if (index < PLAYER_HOTBAR_START) {
                        if (!this.moveItemStackTo(stackInSlot, PLAYER_HOTBAR_START, PLAYER_INVENTORY_END, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!this.moveItemStackTo(stackInSlot, PLAYER_INVENTORY_START, PLAYER_HOTBAR_START, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == originalStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }

        return originalStack;
    }

    public java.util.List<CrafterBlockEntity.ReferencedPatternRecord> getReferencedPatterns() {
        if (blockEntity != null && blockEntity.getLevel() != null && !blockEntity.getLevel().isClientSide()) {
            return blockEntity.getReferencedPatternRecords();
        }
        return referencedPatterns;
    }

    public int getCurrentPatternTab() {
        return currentPatternTab;
    }

    public void setPatternTab(int tab) {
        this.currentPatternTab = tab;
        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLUMNS; col++) {
                int slotIndex = col + row * INVENTORY_COLUMNS;
                Slot slot = this.slots.get(slotIndex);
                if (tab == LOCAL_PATTERNS_TAB) {
                    SlotPositioner.setSlotPosition(slot, 8 + col * SLOT_SPACING, 51 + row * SLOT_SPACING);
                } else {
                    SlotPositioner.setSlotPosition(slot, HIDDEN_COORDINATE, HIDDEN_COORDINATE);
                }
            }
        }
    }

    public int getReferencedPage() {
        return referencedPage;
    }

    public void setReferencedPage(int page) {
        this.referencedPage = Math.clamp(page, 0, Math.max(0, (referencedPatterns.size() - 1) / LOCAL_PATTERN_SLOTS));
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && !blockEntity.isRemoved();
    }
}
