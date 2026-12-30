package io.github.c_like_900.simpleresourcenetwork.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Container Menu for the Matter Projector (Проектор материи). */
public final class MatterProjectorMenu extends AbstractContainerMenu {
    public static final int BLUEPRINT_SLOT = 0;
    private static final int PLAYER_INV_START = 1;
    private static final int PLAYER_INV_END = 37;

    public static final int BLUEPRINT_SLOT_X = 14;
    public static final int BLUEPRINT_SLOT_Y = 30;
    public static final int INV_START_X = 44;
    public static final int INV_START_Y = 158;
    public static final int HOTBAR_Y = 216;

    private final @Nullable MatterProjectorBlockEntity blockEntity;
    private final BlockPos blockPos;
    private final Player owner;
    private final ItemStackHandler slotHandler;

    private int syncTicks = 0;
    private @Nullable BlueprintData lastSyncedBlueprint;
    private @Nullable MatterProjectorPayloads.ProjectorSnapshotPayload clientSnapshot;

    // Client constructor
    public MatterProjectorMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolveClientBe(playerInventory, extraData), extraData.readBlockPos());
    }

    private static @Nullable MatterProjectorBlockEntity resolveClientBe(
            Inventory playerInventory, RegistryFriendlyByteBuf buf) {
        int idx = buf.readerIndex();
        BlockPos pos = buf.readBlockPos();
        buf.readerIndex(idx);
        if (playerInventory.player.level().getBlockEntity(pos) instanceof MatterProjectorBlockEntity be) {
            return be;
        }
        return null;
    }

    // Server constructor
    public MatterProjectorMenu(int containerId, Inventory playerInventory, MatterProjectorBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, blockEntity.getBlockPos());
    }

    private MatterProjectorMenu(
            int containerId,
            Inventory playerInventory,
            @Nullable MatterProjectorBlockEntity blockEntity,
            BlockPos pos) {
        super(SchematicFeature.PROJECTOR_MENU.get(), containerId);
        this.blockEntity = blockEntity;
        this.blockPos = pos;
        this.owner = playerInventory.player;
        this.slotHandler =
                blockEntity != null && !playerInventory.player.level().isClientSide()
                        ? blockEntity.getBlueprintInventory()
                        : new ItemStackHandler(1) {
                            @Override
                            public boolean isItemValid(int slot, ItemStack stack) {
                                return stack.is(SchematicFeature.BLUEPRINT.get())
                                        || stack.is(SchematicFeature.BLANK_BLUEPRINT.get());
                            }

                            @Override
                            public int getSlotLimit(int slot) {
                                return 1;
                            }
                        };

        // Slot 0: Blueprint slot
        this.addSlot(new SlotItemHandler(slotHandler, BLUEPRINT_SLOT, BLUEPRINT_SLOT_X, BLUEPRINT_SLOT_Y));

        // Slots 1..27: Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(
                        new Slot(playerInventory, col + row * 9 + 9, INV_START_X + col * 18, INV_START_Y + row * 18));
            }
        }
        // Slots 28..36: Player hotbar
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, INV_START_X + col * 18, HOTBAR_Y));
        }
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    public @Nullable MatterProjectorBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public @Nullable MatterProjectorPayloads.ProjectorSnapshotPayload getClientSnapshot() {
        return clientSnapshot;
    }

    public void applyClientSnapshot(MatterProjectorPayloads.ProjectorSnapshotPayload snapshot) {
        if (snapshot.containerId() == containerId) {
            this.clientSnapshot = snapshot;
        }
    }

    /** Writes a newly uploaded/chosen local `.nbt` directly onto the Blueprint inside Slot 0. */
    public boolean bindBlueprintFile(ServerPlayer player, BlueprintData newData) {
        if (player != owner || !stillValid(player) || blockEntity == null) {
            return false;
        }
        ItemStack current = blockEntity.getBlueprintInventory().getStackInSlot(0);
        Direction facing = Direction.NORTH;
        if (blockEntity.getBlockState().hasProperty(MatterProjectorBlock.FACING)) {
            facing = blockEntity.getBlockState().getValue(MatterProjectorBlock.FACING);
        }
        BlockPos defaultAnchor = blockPos.relative(facing, 2);

        if (current.is(SchematicFeature.BLUEPRINT.get())) {
            BlueprintData prev = BlueprintItem.getData(current);
            BlueprintData updated =
                    prev.placed()
                            ? newData.withPlacement(prev.anchorPos(), true)
                            : newData.withPlacement(defaultAnchor, true);
            current.set(SchematicFeature.BLUEPRINT_DATA.get(), updated);
            blockEntity.getBlueprintInventory().setStackInSlot(0, current);
            sendSnapshotNow(player);
            return true;
        }
        if (current.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
            ItemStack written = new ItemStack(SchematicFeature.BLUEPRINT.get());
            written.set(SchematicFeature.BLUEPRINT_DATA.get(), newData.withPlacement(defaultAnchor, true));
            int extra = current.getCount() - 1;
            blockEntity.getBlueprintInventory().setStackInSlot(0, written);
            if (extra > 0) {
                ItemStack remainder = new ItemStack(SchematicFeature.BLANK_BLUEPRINT.get(), extra);
                if (!player.getInventory().add(remainder)) {
                    player.drop(remainder, false);
                }
            }
            sendSnapshotNow(player);
            return true;
        }
        return false;
    }

    public void handleAction(ServerPlayer player, MatterProjectorPayloads.ProjectorActionPayload payload) {
        if (player != owner
                || player.containerMenu != this
                || payload.containerId() != containerId
                || !stillValid(player)
                || blockEntity == null) {
            return;
        }
        switch (payload.action()) {
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_START -> blockEntity.startBuilding();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_PAUSE -> blockEntity.pauseBuilding();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_STOP -> blockEntity.stopBuilding();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_CYCLE_REPLACE -> blockEntity.cycleReplaceMode();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_CYCLE_ORDER -> blockEntity.cycleBuildOrder();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_TOGGLE_SKIP_MISSING ->
                    blockEntity.toggleSkipMissing();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_TOGGLE_HOLOGRAM ->
                    blockEntity.toggleShowHologram();
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_ORDER_ONE_MISSING -> {
                if (payload.extraItem() != null && !payload.extraItem().isEmpty()) {
                    blockEntity.orderMissingMaterial(payload.extraItem().getItem());
                }
            }
            case MatterProjectorPayloads.ProjectorActionPayload.ACTION_ORDER_ALL_MISSING ->
                    blockEntity.orderAllMissingMaterials();
            default -> {}
        }
        sendSnapshotNow(player);
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (owner instanceof ServerPlayer sp && blockEntity != null) {
            BlueprintData currentBp = blockEntity.getBlueprintData();
            boolean bpChanged = !currentBp.equals(lastSyncedBlueprint);
            if (bpChanged || syncTicks++ % 10 == 0) {
                lastSyncedBlueprint = currentBp;
                sendSnapshotNow(sp);
            }
        }
    }

    public void sendSnapshotNow(ServerPlayer sp) {
        if (blockEntity == null || !(blockEntity.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        List<MatterProjectorPayloads.MaterialRow> rows = blockEntity.computeMaterialRows(serverLevel);
        int speedLevel = blockEntity.getSpeedLevel();
        int rangeLevel = blockEntity.getRangeLevel();
        int tilingLevel = blockEntity.getTilingLevel();
        int smartLevel = blockEntity.getSmartBuildLevel();
        var conn = blockEntity.resolveConnection();
        boolean netActive = conn.ok();
        PacketDistributor.sendToPlayer(
                sp,
                new MatterProjectorPayloads.ProjectorSnapshotPayload(
                        containerId,
                        blockPos,
                        blockEntity.getStatus(),
                        blockEntity.getStatusDetail(),
                        blockEntity.getPlacedCount(),
                        blockEntity.getTotalCount(),
                        blockEntity.getReplaceMode().id(),
                        blockEntity.getBuildOrder().ordinal(),
                        blockEntity.isSkipMissing(),
                        blockEntity.isShowHologram(),
                        speedLevel,
                        rangeLevel,
                        tilingLevel,
                        smartLevel,
                        SchematicLimits.energyPerBlock(speedLevel) * conn.energyTaxMultiplier(),
                        SchematicLimits.projectionRange(rangeLevel),
                        netActive,
                        blockEntity.getBlueprintData(),
                        rows));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == BLUEPRINT_SLOT) {
            if (!moveItemStackTo(stack, PLAYER_INV_START, PLAYER_INV_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (stack.is(SchematicFeature.BLUEPRINT.get()) || stack.is(SchematicFeature.BLANK_BLUEPRINT.get())) {
                if (!moveItemStackTo(stack, BLUEPRINT_SLOT, BLUEPRINT_SLOT + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != owner || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        return blockEntity != null
                && !blockEntity.isRemoved()
                && blockEntity.getLevel() == player.level()
                && stillValid(
                        ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos()),
                        player,
                        SchematicFeature.PROJECTOR_BLOCK.get());
    }
}
