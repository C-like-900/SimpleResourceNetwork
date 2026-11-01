package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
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
 * Menu for the Pattern Provider (Поставщик шаблонов).
 * Symmetrical 9-wide layout:
 * - 1 Active craft preview slot (x=7, y=18)
 * - 27 Pattern slots (9x3, x=7, y=50)
 * - 9 Return / input buffer slots (9x1, x=7, y=118)
 * - 27 Player inventory slots (9x3, x=7, y=150)
 * - 9 Player hotbar slots (9x1, x=7, y=210)
 */
public class CrafterMenu extends AbstractContainerMenu {
    public static final int LOCAL_PATTERN_SLOTS = 27;
    public static final int DATA_COUNT = 6;
    private final CrafterBlockEntity blockEntity;
    private final ContainerData data;
    private final Container activeCraftContainer = new SimpleContainer(1);
    private final java.util.List<CrafterBlockEntity.ReferencedPatternRecord> referencedPatterns;
    private int currentPatternTab = 0; // 0 = local, 1 = referenced
    private int referencedPage = 0;

    // Client constructor
    public CrafterMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory,
                (CrafterBlockEntity) playerInventory.player.level().getBlockEntity(extraData.readBlockPos()),
                new SimpleContainerData(DATA_COUNT),
                readReferencedPatterns(extraData));
    }

    private static java.util.List<CrafterBlockEntity.ReferencedPatternRecord> readReferencedPatterns(RegistryFriendlyByteBuf extraData) {
        if (extraData.readableBytes() <= 0) return java.util.Collections.emptyList();
        int count = extraData.readVarInt();
        java.util.List<CrafterBlockEntity.ReferencedPatternRecord> list = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos sourcePos = extraData.readBlockPos();
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(extraData);
            list.add(new CrafterBlockEntity.ReferencedPatternRecord(sourcePos, stack));
        }
        return list;
    }

    // Server constructor
    public CrafterMenu(int containerId, Inventory playerInventory, CrafterBlockEntity blockEntity, ContainerData data) {
        this(containerId, playerInventory, blockEntity, data,
                blockEntity != null ? blockEntity.getReferencedPatternRecords() : java.util.Collections.emptyList());
    }

    public CrafterMenu(int containerId, Inventory playerInventory, CrafterBlockEntity blockEntity, ContainerData data,
                       java.util.List<CrafterBlockEntity.ReferencedPatternRecord> referencedPatterns) {
        super(ModMenuTypes.CRAFTER_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.data = data;
        this.referencedPatterns = referencedPatterns != null ? referencedPatterns : java.util.Collections.emptyList();
        this.addDataSlots(data);

        if (blockEntity != null) {
            ItemStack current = (blockEntity.getCurrentJob() != null && blockEntity.isBusy())
                    ? blockEntity.getCurrentJob().output()
                    : ItemStack.EMPTY;
            activeCraftContainer.setItem(0, current);
        }

        // Slots 0..26: 27 Pattern Slots (3 rows x 9 columns at x=8, y=51)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotIndex = col + row * 9;
                this.addSlot(new SlotItemHandler(blockEntity.getPatternInventory(), slotIndex, 8 + col * 18, 51 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        // The client block entity has no network. Use the server-synced capacity for click prediction.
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
        this.addSlot(new Slot(activeCraftContainer, 0, 8, 19) {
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
        for (int i = 0; i < 9; i++) {
            this.addSlot(new SlotItemHandler(blockEntity.getReturnInventory(), i, 8 + i * 18, 119));
        }

        // Slots 37..63: Player Inventory (3 rows x 9 columns at x=8, y=151)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 151 + row * 18));
            }
        }

        // Slots 64..72: Player Hotbar (1 row x 9 columns at x=8, y=211)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, 211));
        }
    }

    public CrafterBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public boolean isLocalPatternSlot(Slot slot) {
        return slot != null && slot.index >= 0 && slot.index < LOCAL_PATTERN_SLOTS
                && this.slots.get(slot.index) == slot;
    }

    public int getActivePatternSlots() {
        int synchronizedLimit=data.get(5);
        return synchronizedLimit<=0?9:Math.min(synchronizedLimit,LOCAL_PATTERN_SLOTS);
    }

    public boolean isLocalPatternSlotOpen(Slot slot) {
        return isLocalPatternSlot(slot) && slot.index < getActivePatternSlots();
    }

    public int getProgress() {
        return data.get(0);
    }

    public int getMaxProgress() {
        return data.get(1);
    }

    public int getRemainingCount() {
        return data.get(2);
    }

    public int getTotalCount() {
        return data.get(3);
    }

    public boolean isBusy() {
        return data.get(4) >= 1;
    }

    public boolean isWaitingForResources() {
        return data.get(4) == 2;
    }

    public boolean isWaitingForMachine() {
        return data.get(4) == 3;
    }

    public boolean isWaitingForOutput() {
        return data.get(4) == 4;
    }

    public ItemStack getActiveCraftItem() {
        return activeCraftContainer.getItem(0);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (blockEntity != null) {
            ItemStack current = (blockEntity.getCurrentJob() != null && blockEntity.isBusy())
                    ? blockEntity.getCurrentJob().output()
                    : ItemStack.EMPTY;
            if (!ItemStack.matches(activeCraftContainer.getItem(0), current)) {
                activeCraftContainer.setItem(0, current);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            itemstack = stackInSlot.copy();

            // From Pattern slots (0..26) to player inventory (37..73)
            if (index < 27) {
                if (!this.moveItemStackTo(stackInSlot, 37, 73, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // Slot 27 is active craft display: cannot quick move
            else if (index == 27) {
                return ItemStack.EMPTY;
            }
            // From Return slots (28..36) to player inventory (37..73)
            else if (index >= 28 && index < 37) {
                if (!this.moveItemStackTo(stackInSlot, 37, 73, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stackInSlot, itemstack);
            }
            // From Player Inventory (37..72)
            else {
                if (stackInSlot.is(ModItems.CRAFTING_PATTERN.get())) {
                    if (!this.moveItemStackTo(stackInSlot, 0, getActivePatternSlots(), false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stackInSlot, 28, 37, false)) {
                    // Try return slots first, then hotbar / main inventory toggle
                    if (index < 64) {
                        if (!this.moveItemStackTo(stackInSlot, 64, 73, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!this.moveItemStackTo(stackInSlot, 37, 64, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }

        return itemstack;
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
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slotIndex = col + row * 9;
                Slot slot = this.slots.get(slotIndex);
                if (tab == 0) {
                    SlotPositioner.setSlotPosition(slot, 8 + col * 18, 51 + row * 18);
                } else {
                    SlotPositioner.setSlotPosition(slot, -2000, -2000);
                }
            }
        }
    }

    public int getReferencedPage() {
        return referencedPage;
    }

    public void setReferencedPage(int page) {
        this.referencedPage = Math.clamp(page,0,Math.max(0,(referencedPatterns.size()-1)/LOCAL_PATTERN_SLOTS));
    }

    @Override
    public boolean stillValid(Player player) {
        return blockEntity != null && !blockEntity.isRemoved();
    }
}
