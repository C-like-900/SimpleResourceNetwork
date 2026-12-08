package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.GridBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.FilterFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.FilteredMenu;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilterState;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncCraftablePayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncGridItemsPayload;
import io.github.c_like_900.simpleresourcenetwork.network.payload.SyncNetworkResourcesPayload;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Container menu for the Storage Grid Terminal (both stationary block and wireless handheld item). */
public class GridMenu extends AbstractContainerMenu implements FilteredMenu {
    private static final int PLAYER_INVENTORY_SLOTS = 36;
    private static final int PLAYER_INVENTORY_COLUMNS = 9;
    private static final int PLAYER_INVENTORY_ROWS = 3;
    private static final int CRAFTING_GRID_WIDTH = 3;
    private static final int SLOT_SPACING = 18;
    private static final int ITEM_SYNC_THRESHOLD_TICKS = 10;

    private final TerminalFilterState filterState = new TerminalFilterState();

    @Override
    public TerminalFilterState terminalFilterState() {
        return filterState;
    }

    protected final GridBlockEntity blockEntity;
    protected final BlockPos targetPos;
    protected final boolean isWireless;
    protected final ContainerLevelAccess access;
    protected final Player player;
    private final Level networkLevel;
    public static final int RESULT_SLOT = PLAYER_INVENTORY_SLOTS;
    public static final int CRAFT_START = RESULT_SLOT + 1;
    public static final int CRAFT_END = CRAFT_START + CRAFTING_GRID_WIDTH * CRAFTING_GRID_WIDTH;
    public static final int OPEN_FILTERS_BUTTON = 200;
    private final TransientCraftingContainer craftSlots =
            new TransientCraftingContainer(this, CRAFTING_GRID_WIDTH, CRAFTING_GRID_WIDTH);
    private final ResultContainer resultSlots = new ResultContainer();
    private WirelessTerminalSession wirelessSession;
    private TerminalData clientTerminalData = TerminalData.LEGACY;
    private List<ItemStack> clientStoredItems = new ArrayList<>();
    private List<PatternData> clientCraftablePatterns = new ArrayList<>();
    private List<ResourceNetwork.FluidEntry> clientStoredFluids = List.of();
    private List<ResourceNetwork.PoolSummary> clientNetworkPools = List.of();
    private int syncTicks = 0;

    // Client constructor
    public GridMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(
                ModMenuTypes.GRID_MENU.get(),
                containerId,
                playerInventory,
                null,
                extraData.readBlockPos(),
                extraData.readableBytes() > 0 && extraData.readBoolean());
        FilterFeature.readOpeningData(extraData, filterState);
        if (isWireless) {
            clientTerminalData = TerminalData.STREAM_CODEC.decode(extraData);
        }
    }

    // Server constructor for Block
    public GridMenu(int containerId, Inventory playerInventory, GridBlockEntity blockEntity) {
        this(
                ModMenuTypes.GRID_MENU.get(),
                containerId,
                playerInventory,
                blockEntity,
                blockEntity != null ? blockEntity.getBlockPos() : BlockPos.ZERO,
                false);
    }

    // Server constructor for Wireless Item
    public GridMenu(int containerId, Inventory playerInventory, BlockPos controllerPos, boolean isWireless) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, playerInventory, null, controllerPos, isWireless);
    }

    public GridMenu(
            int containerId,
            Inventory playerInventory,
            BlockPos controllerPos,
            boolean isWireless,
            Level networkLevel) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, playerInventory, null, controllerPos, isWireless, networkLevel);
    }

    public GridMenu(int containerId, Inventory inventory, BlockPos pos, Level level, WirelessTerminalSession session) {
        this(ModMenuTypes.GRID_MENU.get(), containerId, inventory, null, pos, true, level, session);
    }

    // Master constructor
    protected GridMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInventory,
            @Nullable GridBlockEntity blockEntity,
            BlockPos targetPos,
            boolean isWireless) {
        this(
                menuType,
                containerId,
                playerInventory,
                blockEntity,
                targetPos,
                isWireless,
                playerInventory.player.level());
    }

    private GridMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInventory,
            @Nullable GridBlockEntity blockEntity,
            BlockPos targetPos,
            boolean isWireless,
            Level networkLevel) {
        this(menuType, containerId, playerInventory, blockEntity, targetPos, isWireless, networkLevel, null);
    }

    private GridMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInventory,
            @Nullable GridBlockEntity blockEntity,
            BlockPos targetPos,
            boolean isWireless,
            Level networkLevel,
            @Nullable WirelessTerminalSession session) {
        super(menuType, containerId);
        this.blockEntity = blockEntity;
        this.targetPos = targetPos;
        this.isWireless = isWireless;
        this.player = playerInventory.player;
        this.networkLevel = networkLevel;
        this.wirelessSession =
                session != null
                        ? session
                        : isWireless && !player.level().isClientSide()
                                ? WirelessTerminalSession.capture(player, networkLevel, targetPos)
                                : null;
        this.access =
                !isWireless && blockEntity != null && blockEntity.getLevel() != null
                        ? ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos())
                        : ContainerLevelAccess.NULL;

        addInventorySlots(playerInventory);
        addSlot(
                new ResultSlot(player, craftSlots, resultSlots, 0, 354, 92) {
                    @Override
                    public boolean isActive() {
                        return canCraft();
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return canCraft() && super.mayPickup(player);
                    }
                });
        for (int row = 0; row < CRAFTING_GRID_WIDTH; row++) {
            for (int col = 0; col < CRAFTING_GRID_WIDTH; col++) {
                addSlot(
                        new Slot(
                                craftSlots,
                                col + row * CRAFTING_GRID_WIDTH,
                                292 + col * SLOT_SPACING,
                                56 + row * SLOT_SPACING) {
                            @Override
                            public boolean isActive() {
                                return canCraft();
                            }

                            @Override
                            public boolean mayPlace(ItemStack stack) {
                                return canCraft();
                            }

                            @Override
                            public boolean mayPickup(Player player) {
                                return canCraft();
                            }
                        });
            }
        }

        if (!player.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            syncToPlayer(serverPlayer);
        }
    }

    protected void addInventorySlots(Inventory playerInventory) {
        // Player Inventory (3 rows x 9 columns) at startY = 176, centered in width 254 (startX = 46)
        int startX = 46;
        int startY = 176;
        for (int row = 0; row < PLAYER_INVENTORY_ROWS; row++) {
            for (int col = 0; col < PLAYER_INVENTORY_COLUMNS; col++) {
                this.addSlot(
                        new Slot(
                                playerInventory,
                                col + row * PLAYER_INVENTORY_COLUMNS + PLAYER_INVENTORY_COLUMNS,
                                startX + col * SLOT_SPACING,
                                startY + row * SLOT_SPACING));
            }
        }

        // Player Hotbar (1 row x 9 columns) at hotbarY = 234
        int hotbarY = 234;
        for (int col = 0; col < PLAYER_INVENTORY_COLUMNS; col++) {
            this.addSlot(new Slot(playerInventory, col, startX + col * SLOT_SPACING, hotbarY));
        }
    }

    public @Nullable ResourceNetwork getNetwork() {
        if (this.player.level().isClientSide()) {
            return null;
        }
        if (isWireless) {
            // The captured session checks the exact held terminal and its original binding.
            return wirelessSession != null && wirelessSession.valid(player) ? wirelessSession.network() : null;
        }
        if (blockEntity != null && blockEntity.getNetwork() != null) {
            return blockEntity.getNetwork();
        }
        if (targetPos != null && networkLevel.isLoaded(targetPos)) {
            BlockEntity targetEntity = networkLevel.getBlockEntity(targetPos);
            if (targetEntity instanceof ControllerBlockEntity controller) {
                return controller.getNetwork();
            } else if (targetEntity instanceof GridBlockEntity gridEntity) {
                return gridEntity.getNetwork();
            }
        }
        return null;
    }

    public GridBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public BlockPos getTargetPos() {
        return targetPos;
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return player.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null
                        ? isWireless ? TerminalData.FRESH : TerminalData.LEGACY
                        : wirelessSession.getTerminalData();
    }

    public boolean canCraft() {
        return !isWireless || getTerminalData().canCraft();
    }

    public boolean canRequestCraft() {
        return !isWireless || getTerminalData().canJobs();
    }

    public void setClientStoredItems(List<ItemStack> items) {
        this.clientStoredItems = items;
    }

    public void setClientCraftablePatterns(List<PatternData> patterns) {
        this.clientCraftablePatterns = patterns;
    }

    public void setClientNetworkResources(
            List<ResourceNetwork.FluidEntry> fluids, List<ResourceNetwork.PoolSummary> pools) {
        this.clientStoredFluids = fluids == null ? List.of() : List.copyOf(fluids);
        this.clientNetworkPools = pools == null ? List.of() : List.copyOf(pools);
    }

    public List<ResourceNetwork.FluidEntry> getStoredFluids() {
        if (this.player.level().isClientSide()) {
            return clientStoredFluids;
        }
        ResourceNetwork net = getNetwork();
        return net != null ? net.getAllStoredFluids() : List.of();
    }

    public List<ResourceNetwork.PoolSummary> getNetworkPools() {
        if (this.player.level().isClientSide()) {
            return clientNetworkPools;
        }
        ResourceNetwork net = getNetwork();
        return net != null ? collectNetworkPools(net) : List.of();
    }

    public static List<ResourceNetwork.PoolSummary> collectNetworkPools(ResourceNetwork net) {
        if (net == null) {
            return List.of();
        }
        ControllerBlockEntity controller = net.getController();
        ResourceNetwork.PoolSummary cellEnergy = net.getPoolSummary(NetworkPoolType.ENERGY);
        long controllerStored =
                controller != null && !controller.isRemoved() ? controller.getEnergyStorage().getEnergyStored() : 0L;
        long controllerCapacity =
                controller != null && !controller.isRemoved() ? controller.getEnergyStorage().getMaxEnergyStored() : 0L;
        long totalEnergyStored = addSaturated(controllerStored, cellEnergy.stored());
        long totalEnergyCapacity = addSaturated(controllerCapacity, cellEnergy.capacity());
        long energyRate = cellEnergy.netRatePerTick();
        if (controller != null && !controller.isRemoved() && cellEnergy.nodeCount() == 0) {
            energyRate = -controller.getLastDrain();
        }
        ResourceNetwork.PoolSummary combinedEnergy =
                new ResourceNetwork.PoolSummary(
                        NetworkPoolType.ENERGY,
                        totalEnergyStored,
                        totalEnergyCapacity,
                        energyRate,
                        cellEnergy.nodeCount());
        return List.of(
                combinedEnergy,
                net.getPoolSummary(NetworkPoolType.EXPERIENCE),
                net.getPoolSummary(NetworkPoolType.SOURCE),
                net.getPoolSummary(NetworkPoolType.SOULS));
    }

    private static long addSaturated(long a, long b) {
        if (b <= 0L) {
            return a;
        }
        return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b;
    }

    public List<ItemStack> getStoredItems() {
        if (this.player.level().isClientSide()) {
            return clientStoredItems;
        }
        ResourceNetwork net = getNetwork();
        if (net != null) {
            return net.getAllStoredItems();
        }
        return Collections.emptyList();
    }

    public List<PatternData> getCraftablePatterns() {
        if (!canRequestCraft()) {
            return Collections.emptyList();
        }
        if (this.player.level().isClientSide()) {
            return clientCraftablePatterns;
        }
        ResourceNetwork net = getNetwork();
        if (net != null) {
            return net.getAllAvailablePatterns();
        }
        return Collections.emptyList();
    }

    @Override
    public void broadcastChanges() {
        if (!canCraft() && !resultSlots.isEmpty()) {
            slotsChanged(craftSlots);
        }
        super.broadcastChanges();
        if (!this.player.level().isClientSide() && this.player instanceof ServerPlayer serverPlayer) {
            syncTicks++;
            if (syncTicks >= ITEM_SYNC_THRESHOLD_TICKS || syncTicks == 1) {
                syncTicks = 1;
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void syncToPlayer(ServerPlayer serverPlayer) {
        ResourceNetwork net = getNetwork();
        FilterFeature.sync(serverPlayer, this, this, net == null ? null : net.getController());
        if (net != null) {
            List<ItemStack> items = net.getAllStoredItems();
            List<PatternData> patterns = canRequestCraft() ? net.getAllAvailablePatterns() : List.of();
            PacketDistributor.sendToPlayer(serverPlayer, new SyncGridItemsPayload(containerId, items));
            PacketDistributor.sendToPlayer(serverPlayer, new SyncCraftablePayload(containerId, patterns));
            PacketDistributor.sendToPlayer(
                    serverPlayer,
                    new SyncNetworkResourcesPayload(containerId, net.getAllStoredFluids(), collectNetworkPools(net)));
        }
    }

    public void handleRequestCraft(PatternData pattern, int count, ServerPlayer serverPlayer) {
        if (serverPlayer != player
                || serverPlayer.containerMenu != this
                || !stillValid(serverPlayer)
                || !canRequestCraft()) {
            return;
        }
        ResourceNetwork net = getNetwork();
        if (net != null) {
            boolean started = net.requestCraft(pattern, count);
            if (started) {
                syncToPlayer(serverPlayer);
            }
        }
    }

    public void insertFromHand(Player player) {
        if (player != this.player || player.containerMenu != this || !stillValid(player)) {
            return;
        }
        ResourceNetwork net = getNetwork();
        if (net == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            ItemStack remaining = net.insertItem(carried, false);
            setCarried(remaining);
        }
    }

    public void extractToHand(ItemStack target, int amount) {
        if (player.containerMenu != this || !stillValid(player) || target.isEmpty() || amount <= 0) {
            return;
        }
        ResourceNetwork net = getNetwork();
        if (net == null) {
            return;
        }
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            ItemStack extracted = net.extractItem(target, Math.min(amount, target.getMaxStackSize()), false);
            setCarried(extracted);
        } else if (ItemStack.isSameItemSameComponents(carried, target)) {
            int toExtract = Math.min(amount, carried.getMaxStackSize() - carried.getCount());
            if (toExtract > 0) {
                ItemStack extracted = net.extractItem(target, toExtract, false);
                carried.grow(extracted.getCount());
            }
        }
    }

    /** Server-authoritative bucket/tank click inside GridScreen's Resources tab. */
    public boolean handleFluidClick(ServerPlayer serverPlayer, FluidResource targetFluid, int button) {
        if (serverPlayer != player
                || serverPlayer.containerMenu != this
                || !stillValid(serverPlayer)
                || (button != 0 && button != 1)) {
            return false;
        }
        ResourceNetwork net = getNetwork();
        if (net == null || !net.isActive()) {
            return false;
        }
        ItemAccess cursorAccess = ItemAccess.forPlayerCursor(serverPlayer, this).oneByOne();
        ResourceHandler<FluidResource> itemFluid = cursorAccess.getCapability(Capabilities.Fluid.ITEM);
        if (itemFluid == null) {
            return false;
        }
        FluidResource safeTarget = targetFluid == null ? FluidResource.EMPTY : targetFluid;
        FluidResource moved = FluidResource.EMPTY;
        boolean filledItem = false;
        try (Transaction transaction = Transaction.openRoot()) {
            if (safeTarget.isEmpty()) {
                moved = drainItemIntoNetwork(itemFluid, net, transaction);
            } else if (button == 1) {
                if (fillItemFromNetwork(itemFluid, net, safeTarget, transaction)) {
                    moved = safeTarget;
                    filledItem = true;
                } else {
                    moved = drainItemIntoNetwork(itemFluid, net, transaction);
                }
            } else {
                moved = drainItemIntoNetwork(itemFluid, net, transaction);
                if (moved.isEmpty() && fillItemFromNetwork(itemFluid, net, safeTarget, transaction)) {
                    moved = safeTarget;
                    filledItem = true;
                }
            }
            if (moved.isEmpty()) {
                return false;
            }
            transaction.commit();
        }
        FluidUtil.triggerSoundAndGameEvent(
                moved, serverPlayer.level(), serverPlayer.position(), serverPlayer, filledItem);
        syncToPlayer(serverPlayer);
        broadcastChanges();
        return true;
    }

    private static FluidResource drainItemIntoNetwork(
            ResourceHandler<FluidResource> itemFluid, ResourceNetwork net, TransactionContext tx) {
        for (int slot = 0, size = itemFluid.size(); slot < size; slot++) {
            FluidResource resource = itemFluid.getResource(slot);
            if (resource == null || resource.isEmpty()) {
                continue;
            }
            int available = (int) Math.min(Integer.MAX_VALUE, itemFluid.getAmountAsLong(slot));
            if (available <= 0) {
                continue;
            }
            int canAccept;
            try (Transaction probe = Transaction.open(tx)) {
                canAccept = net.insertFluid(resource, available, probe);
            }
            if (canAccept <= 0) {
                continue;
            }
            try (Transaction attempt = Transaction.open(tx)) {
                int extracted = itemFluid.extract(slot, resource, canAccept, attempt);
                if (extracted > 0) {
                    int inserted = net.insertFluid(resource, extracted, attempt);
                    if (inserted == extracted) {
                        attempt.commit();
                        return resource;
                    }
                }
            }
        }
        return FluidResource.EMPTY;
    }

    private static boolean fillItemFromNetwork(
            ResourceHandler<FluidResource> itemFluid,
            ResourceNetwork net,
            FluidResource targetFluid,
            TransactionContext tx) {
        if (targetFluid.isEmpty()) {
            return false;
        }
        int transferable;
        try (Transaction probe = Transaction.open(tx)) {
            int available = net.extractFluid(targetFluid, Integer.MAX_VALUE, probe);
            transferable = available > 0 ? insertIntoFluidHandler(itemFluid, targetFluid, available, probe) : 0;
        }
        if (transferable <= 0) {
            return false;
        }
        try (Transaction attempt = Transaction.open(tx)) {
            int extracted = net.extractFluid(targetFluid, transferable, attempt);
            if (extracted == transferable) {
                int inserted = insertIntoFluidHandler(itemFluid, targetFluid, extracted, attempt);
                if (inserted == extracted) {
                    attempt.commit();
                    return true;
                }
            }
        }
        return false;
    }

    private static int insertIntoFluidHandler(
            ResourceHandler<FluidResource> handler, FluidResource resource, int amount, TransactionContext tx) {
        int remaining = amount;
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
            int inserted = handler.insert(slot, resource, remaining, tx);
            if (inserted > 0) {
                remaining -= inserted;
            }
        }
        return amount - remaining;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0
                || index >= slots.size()
                || player != this.player
                || player.containerMenu != this
                || !stillValid(player)) {
            return ItemStack.EMPTY;
        }
        if (index >= RESULT_SLOT) {
            if (!canCraft()) {
                return ItemStack.EMPTY;
            }
            Slot slot = slots.get(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = slot.getItem();
            ItemStack originalStack = stack.copy();
            if (index == RESULT_SLOT) {
                stack.getItem().onCraftedBy(stack, player);
            }
            if (!moveItemStackTo(stack, 0, PLAYER_INVENTORY_SLOTS, true)) {
                return ItemStack.EMPTY;
            }
            if (index == RESULT_SLOT) {
                slot.onQuickCraft(stack, originalStack);
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == originalStack.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
            if (index == RESULT_SLOT) {
                player.drop(stack, false);
            }
            return originalStack;
        }
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            ItemStack originalStack = stackInSlot.copy();

            // Quick move (Shift-Click) from player inventory into the resource network!
            ResourceNetwork net = getNetwork();
            if (net != null) {
                ItemStack remaining = net.insertItem(stackInSlot, false);
                if (remaining.getCount() == originalStack.getCount()) {
                    return ItemStack.EMPTY;
                }
                slot.set(remaining);
                if (remaining.isEmpty()) {
                    slot.onTake(player, stackInSlot);
                } else {
                    slot.setChanged();
                }
                if (player instanceof ServerPlayer serverPlayer) {
                    syncToPlayer(serverPlayer);
                }
                return originalStack;
            }
        }
        return ItemStack.EMPTY;
    }

    protected boolean isHoldingWirelessTerminal(Player player) {
        return player.getMainHandItem().getItem() instanceof WirelessTerminalItem
                || player.getOffhandItem().getItem() instanceof WirelessTerminalItem;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != this.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        if (isWireless) {
            return wirelessSession != null && wirelessSession.valid(player);
        }
        return blockEntity != null
                && !blockEntity.isRemoved()
                && blockEntity.getLevel() == player.level()
                && player.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(this.access, player, ModBlocks.GRID.get());
    }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (!player.level().isClientSide() && (player.containerMenu != this || !stillValid(player))) {
            return;
        }
        if (slot >= RESULT_SLOT && slot < CRAFT_END && !canCraft()) {
            return;
        }
        super.clicked(slot, button, input, player);
    }

    @Override
    public void slotsChanged(Container container) {
        if (!(player.level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack result = ItemStack.EMPTY;
        if (canCraft()) {
            var input = craftSlots.asCraftInput();
            var match = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
            if (match.isPresent() && resultSlots.setRecipeUsed(serverPlayer, match.get())) {
                ItemStack assembled = match.get().value().assemble(input);
                if (assembled.isItemEnabled(level.enabledFeatures())) {
                    result = assembled;
                }
            }
        }
        resultSlots.setItem(0, result);
        setRemoteSlot(RESULT_SLOT, result);
        serverPlayer.connection.send(
                new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(
                        containerId, incrementStateId(), RESULT_SLOT, result));
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot slot) {
        return slot.container != resultSlots
                && (slot.container != craftSlots || canCraft())
                && super.canTakeItemForPickAll(carried, slot);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) {
            clearContainer(player, craftSlots);
            resultSlots.clearContent();
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        if (id == OPEN_FILTERS_BUTTON && player instanceof ServerPlayer serverPlayer) {
            ResourceNetwork net = getNetwork();
            ControllerBlockEntity controller = net == null ? null : net.getController();
            if (controller != null) {
                if (isWireless && wirelessSession != null) {
                    FilterManagerMenu.open(serverPlayer, controller, wirelessSession);
                    return true;
                }
                if (blockEntity != null) {
                    FilterManagerMenu.openFromGrid(serverPlayer, controller, blockEntity);
                    return true;
                }
            }
            return false;
        }
        return wirelessSession != null && wirelessSession.switchMode(player, id);
    }
}
