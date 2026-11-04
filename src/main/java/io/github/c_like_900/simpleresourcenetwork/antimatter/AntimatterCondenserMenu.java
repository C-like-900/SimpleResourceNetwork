package io.github.c_like_900.simpleresourcenetwork.antimatter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

/** Real input/output slots; every action is checked against the opening player and current block identity. */
public final class AntimatterCondenserMenu extends AbstractContainerMenu {
    public static final int WIDTH = 230;
    public static final int HEIGHT = 234;
    public static final int INPUT_X = 18;
    public static final int SLOT_Y = 58;
    public static final int OUTPUT_X = 194;
    public static final int PLAYER_X = 34;
    public static final int PLAYER_Y = 150;
    public static final int HOTBAR_Y = 208;
    public static final int BUTTON_PAUSE = 0;
    public static final int DATA_COUNT = 8;
    private static final int FIRST_PLAYER_SLOT = AntimatterCondenserBlockEntity.INVENTORY_SIZE;
    private final @Nullable AntimatterCondenserBlockEntity condenser;
    private final Player owner;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public AntimatterCondenserMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof AntimatterCondenserBlockEntity entity
                        ? entity
                        : null);
    }

    public AntimatterCondenserMenu(int id, Inventory inventory, @Nullable AntimatterCondenserBlockEntity condenser) {
        super(AntimatterFeature.MENU.get(), id);
        this.condenser = condenser;
        owner = inventory.player;
        access =
                condenser != null && condenser.getLevel() != null
                        ? ContainerLevelAccess.create(condenser.getLevel(), condenser.getBlockPos())
                        : ContainerLevelAccess.NULL;
        data =
                condenser != null && !owner.level().isClientSide()
                        ? new ServerData(condenser)
                        : new SimpleContainerData(DATA_COUNT);
        Container machine = condenser != null ? condenser.getInventory() : new SimpleContainer(FIRST_PLAYER_SLOT);
        for (int slot = 0; slot < AntimatterCondenserBlockEntity.INPUT_COUNT; slot++) {
            addSlot(
                    new Slot(machine, slot, INPUT_X + slot * 18, SLOT_Y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return !stack.isEmpty();
                        }
                    });
        }
        addSlot(
                new Slot(machine, AntimatterCondenserBlockEntity.OUTPUT_SLOT, OUTPUT_X, SLOT_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_X + column * 18, PLAYER_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * 18, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    public long getProgress() {
        return readCounter(0);
    }

    public long getRequired() {
        return readCounter(2);
    }

    public boolean isPaused() {
        return data.get(4) != 0;
    }

    public int getItemsPerTick() {
        return data.get(5);
    }

    public int getCreditPerItem() {
        return Math.max(1, data.get(7));
    }

    public boolean isOutputFull() {
        return data.get(6) != 0;
    }

    private long readCounter(int first) {
        return (data.get(first) & 0xFFFFL) | ((data.get(first + 1) & 0xFFFFL) << 16);
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner
                && (player.level().isClientSide()
                        || (condenser != null
                                && !condenser.isRemoved()
                                && player.level().getBlockEntity(condenser.getBlockPos()) == condenser
                                && stillValid(access, player, AntimatterFeature.BLOCK.get())));
    }

    private boolean acceptsAction(Player player) {
        return player.level().isClientSide() || (player.containerMenu == this && stillValid(player));
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (acceptsAction(player)) {
            super.clicked(slot, button, input, player);
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (player.level().isClientSide() || !acceptsAction(player) || condenser == null || button != BUTTON_PAUSE) {
            return false;
        }
        condenser.togglePaused();
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!acceptsAction(player) || !stillValid(player) || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < FIRST_PLAYER_SLOT) {
            if (!moveItemStackTo(stack, FIRST_PLAYER_SLOT, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, AntimatterCondenserBlockEntity.INPUT_COUNT, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        return original;
    }

    private record ServerData(AntimatterCondenserBlockEntity condenser) implements ContainerData {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> word(condenser.getProgress(), 0);
                case 1 -> word(condenser.getProgress(), 1);
                case 2 -> word(condenser.getRequired(), 0);
                case 3 -> word(condenser.getRequired(), 1);
                case 4 -> condenser.isPaused() ? 1 : 0;
                case 5 -> condenser.getItemsPerTick();
                case 6 -> condenser.hasOutputSpace() ? 0 : 1;
                case 7 -> condenser.getCreditPerItem();
                default -> 0;
            };
        }

        private static int word(long number, int index) {
            return (int) (number >>> (16 * index)) & 0xFFFF;
        }

        @Override
        public void set(int index, int value) {
            // Only the server's machine state feeds synchronization.
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }
}
