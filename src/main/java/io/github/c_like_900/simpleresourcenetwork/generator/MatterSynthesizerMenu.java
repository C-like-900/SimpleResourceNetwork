package io.github.c_like_900.simpleresourcenetwork.generator;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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

/** Server-owned ghost selection and two real slots. Long counters travel as unsigned 16-bit pieces. */
public final class MatterSynthesizerMenu extends AbstractContainerMenu {
    public static final int WIDTH = MatterSynthesizerLayout.WIDTH;
    public static final int HEIGHT = MatterSynthesizerLayout.HEIGHT;
    public static final int SAMPLE_X = MatterSynthesizerLayout.SAMPLE_X;
    public static final int SAMPLE_Y = MatterSynthesizerLayout.SAMPLE_Y;
    public static final int INPUT_X = MatterSynthesizerLayout.INPUT_X;
    public static final int INPUT_Y = MatterSynthesizerLayout.BUFFER_Y;
    public static final int OUTPUT_X = MatterSynthesizerLayout.OUTPUT_X;
    public static final int OUTPUT_Y = MatterSynthesizerLayout.BUFFER_Y;
    public static final int PLAYER_X = MatterSynthesizerLayout.PLAYER_X;
    public static final int PLAYER_Y = MatterSynthesizerLayout.PLAYER_Y;
    public static final int HOTBAR_Y = MatterSynthesizerLayout.HOTBAR_Y;
    public static final int SAMPLE_SLOT = 0;
    public static final int INPUT_SLOT = 1;
    public static final int OUTPUT_SLOT = 2;
    public static final int BUTTON_DONATE_NETWORK = 0;
    public static final int BUTTON_PAUSE = 1;

    private static final int FIRST_PLAYER_SLOT = 3;
    private static final int PLAYER_SLOT_COUNT = 36;
    private static final int SLOT_SPACING = 18;
    public static final int DATA_COUNT = 19;
    private static final int WORD_MASK = 0xFFFF;
    private static final int CONTRIBUTED_WORD = 0;
    private static final int REQUIRED_WORD = 3;
    private static final int ENERGY_WORD = 6;
    private static final int CAPACITY_WORD = 8;
    private static final int FLAGS = 10;
    private static final int PROGRESS_WORD = 11;
    private static final int CYCLE_WORD = 13;
    private static final int ENERGY_COST_WORD = 15;
    private static final int STATUS = 17;
    private static final int NETWORK = 18;
    private static final int UNLOCKED_FLAG = 1;
    private static final int PAUSED_FLAG = 2;

    private final @Nullable MatterSynthesizerBlockEntity blockEntity;
    private final Player owner;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final SimpleContainer sampleContainer = new SimpleContainer(1);

    public MatterSynthesizerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof MatterSynthesizerBlockEntity generator
                        ? generator
                        : null);
    }

    public MatterSynthesizerMenu(int id, Inventory inventory, @Nullable MatterSynthesizerBlockEntity generator) {
        super(GeneratorFeature.MENU.get(), id);
        blockEntity = generator;
        owner = inventory.player;
        access =
                generator != null && generator.getLevel() != null
                        ? ContainerLevelAccess.create(generator.getLevel(), generator.getBlockPos())
                        : ContainerLevelAccess.NULL;
        data =
                generator != null && !owner.level().isClientSide()
                        ? new ServerData(generator)
                        : new SimpleContainerData(DATA_COUNT);
        Container machineInventory = generator != null ? generator.getInventory() : new SimpleContainer(2);
        sampleContainer.setItem(0, generator != null ? generator.getSample() : ItemStack.EMPTY);
        addSlot(
                new Slot(sampleContainer, 0, SAMPLE_X, SAMPLE_Y) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return false;
                    }
                });
        addSlot(
                new Slot(machineInventory, MatterSynthesizerBlockEntity.INPUT_SLOT, INPUT_X, INPUT_Y) {
                    @Override
                    public boolean isActive() {
                        // A final oversized donation may leave a remainder; never hide those real items.
                        return (!isUnlocked() && !getSample().isEmpty()) || hasItem();
                    }

                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return !isUnlocked()
                                && ItemStack.isSameItemSameComponents(getSample(), stack)
                                && machineInventory.canPlaceItem(MatterSynthesizerBlockEntity.INPUT_SLOT, stack);
                    }
                });
        addSlot(
                new Slot(machineInventory, MatterSynthesizerBlockEntity.OUTPUT_SLOT, OUTPUT_X, OUTPUT_Y) {
                    @Override
                    public boolean isActive() {
                        return isUnlocked() || hasItem();
                    }

                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(
                        new Slot(
                                inventory,
                                column + row * 9 + 9,
                                PLAYER_X + column * SLOT_SPACING,
                                PLAYER_Y + row * SLOT_SPACING));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * SLOT_SPACING, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    public @Nullable MatterSynthesizerBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public ItemStack getSample() {
        return sampleContainer.getItem(0).copy();
    }

    public long getContributed() {
        return readLong(CONTRIBUTED_WORD, 3);
    }

    public long getRequired() {
        return readLong(REQUIRED_WORD, 3);
    }

    public int getEnergy() {
        return (int) readLong(ENERGY_WORD, 2);
    }

    public int getEnergyCapacity() {
        return (int) readLong(CAPACITY_WORD, 2);
    }

    public boolean isUnlocked() {
        return (data.get(FLAGS) & UNLOCKED_FLAG) != 0;
    }

    public boolean isPaused() {
        return (data.get(FLAGS) & PAUSED_FLAG) != 0;
    }

    public GeneratorStatus getStatus() {
        return GeneratorStatus.fromId(data.get(STATUS));
    }

    public int getProgressTicks() {
        return (int) readLong(PROGRESS_WORD, 2);
    }

    public int getCycleTicks() {
        return (int) readLong(CYCLE_WORD, 2);
    }

    public int getEnergyPerItem() {
        return (int) readLong(ENERGY_COST_WORD, 2);
    }

    public boolean hasActiveNetwork() {
        return data.get(NETWORK) != 0;
    }

    public boolean isRunning() {
        return getStatus() == GeneratorStatus.READY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        return player == owner
                && blockEntity != null
                && !blockEntity.isRemoved()
                && player.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(access, player, GeneratorFeature.BLOCK.get());
    }

    @Override
    public void clicked(int slot, int button, ContainerInput clickType, Player player) {
        if (!player.level().isClientSide() && !stillValid(player)) {
            return;
        }
        if (slot == SAMPLE_SLOT) {
            if (!player.level().isClientSide()
                    && (button == 0 || button == 1)
                    && clickType == ContainerInput.PICKUP
                    && blockEntity != null) {
                // Both stacks come from the authoritative server inventory/menu, never from a custom payload.
                ItemStack candidate = getCarried();
                if (candidate.isEmpty()) {
                    candidate = player.getMainHandItem();
                }
                if (!blockEntity.selectSample(candidate)) {
                    player.sendOverlayMessage(
                            Component.literal(
                                    blockEntity.getContributed() > 0
                                            ? "Тип ресурса закреплён первым вкладом; сброс невозможен."
                                            : "Нужен обычный предмет без изменённых данных; синтезатор выбрать"
                                                    + " нельзя."));
                }
                sampleContainer.setItem(0, blockEntity.getSample());
                broadcastChanges();
            }
            return;
        }
        super.clicked(slot, button, clickType, player);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (player.level().isClientSide()
                || player.containerMenu != this
                || !stillValid(player)
                || blockEntity == null) {
            return false;
        }
        if (button == BUTTON_DONATE_NETWORK) {
            if (player instanceof ServerPlayer serverPlayer && serverPlayer.isCreative()) {
                blockEntity.completeCreativeTraining(serverPlayer);
            } else {
                blockEntity.donateFromNetwork();
            }
        } else if (button == BUTTON_PAUSE) {
            blockEntity.togglePaused();
        } else {
            return false;
        }
        broadcastChanges();
        return true;
    }

    @Override
    public void broadcastChanges() {
        if (blockEntity != null && !owner.level().isClientSide()) {
            sampleContainer.setItem(0, blockEntity.getSample());
        }
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index <= SAMPLE_SLOT || index >= slots.size() || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < FIRST_PLAYER_SLOT) {
            if (!moveItemStackTo(stack, FIRST_PLAYER_SLOT, FIRST_PLAYER_SLOT + PLAYER_SLOT_COUNT, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!slots.get(INPUT_SLOT).mayPlace(stack) || !moveItemStackTo(stack, INPUT_SLOT, OUTPUT_SLOT, false)) {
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

    private long readLong(int first, int words) {
        long value = 0;
        for (int word = 0; word < words; word++) {
            value |= ((long) data.get(first + word) & WORD_MASK) << (word * 16);
        }
        return value;
    }

    private static final class ServerData implements ContainerData {
        private final MatterSynthesizerBlockEntity generator;

        private ServerData(MatterSynthesizerBlockEntity generator) {
            this.generator = generator;
        }

        @Override
        public int get(int index) {
            if (index < REQUIRED_WORD) {
                return word(generator.getContributed(), index - CONTRIBUTED_WORD);
            }
            if (index < ENERGY_WORD) {
                return word(generator.getRequired(), index - REQUIRED_WORD);
            }
            if (index < CAPACITY_WORD) {
                return word(generator.getEnergy(), index - ENERGY_WORD);
            }
            if (index < FLAGS) {
                return word(generator.getEnergyCapacity(), index - CAPACITY_WORD);
            }
            if (index == FLAGS) {
                return (generator.isUnlocked() ? UNLOCKED_FLAG : 0) | (generator.isPaused() ? PAUSED_FLAG : 0);
            }
            if (index < CYCLE_WORD) {
                return word(generator.getProgressTicks(), index - PROGRESS_WORD);
            }
            if (index < ENERGY_COST_WORD) {
                return word(generator.getCycleTicks(), index - CYCLE_WORD);
            }
            if (index < STATUS) {
                return word(generator.getEnergyPerItem(), index - ENERGY_COST_WORD);
            }
            return index == STATUS ? generator.getStatus().ordinal() : generator.hasActiveNetwork() ? 1 : 0;
        }

        @Override
        public void set(int index, int value) {
            // Client-originated data never changes authoritative machine state.
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }

        private static int word(long value, int index) {
            return (int) ((value >>> (index * 16)) & WORD_MASK);
        }
    }
}
