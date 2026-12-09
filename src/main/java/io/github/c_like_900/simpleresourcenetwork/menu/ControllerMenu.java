package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.UpgradeResourcePayment;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentView;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.List;

/** Survival pays from available network storage and player inventory; creative requires no resources. */
public class ControllerMenu extends AbstractContainerMenu {
    private static final int MAX_ATTRIBUTE_LEVEL = 5;
    private static final int SNAPSHOT_INTERVAL_TICKS = 20;
    private static final int STATUS_INACTIVE = 0;
    private static final int STATUS_ACTIVE = 1;
    private static final int STATUS_CONFLICT = 2;

    public static final int UPGRADE_STRIDE = 64;
    public static final int FILTERS_BUTTON = 1024;
    public static final int WIRELESS_MODE_BUTTON_BASE = 2048;
    private final ControllerBlockEntity blockEntity;
    private final Player player;
    private final ContainerLevelAccess access;
    private WirelessTerminalSession wirelessSession;
    private boolean isWireless;
    private TerminalData clientTerminalData = TerminalData.LEGACY;
    private ControllerSnapshotPayload snapshot;
    private String message = "";
    private int ticks;

    public ControllerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(extra.readBlockPos())
                                instanceof ControllerBlockEntity controller
                        ? controller
                        : null);
        isWireless = extra.isReadable() && extra.readBoolean();
        if (isWireless) {
            clientTerminalData = TerminalData.STREAM_CODEC.decode(extra);
        }
    }

    public ControllerMenu(
            int id, Inventory inventory, ControllerBlockEntity controller, WirelessTerminalSession session) {
        this(id, inventory, controller);
        wirelessSession = session;
        isWireless = true;
    }

    public boolean isWireless() {
        return isWireless;
    }

    public TerminalData getTerminalData() {
        return player.level().isClientSide()
                ? clientTerminalData
                : wirelessSession == null ? TerminalData.LEGACY : wirelessSession.getTerminalData();
    }

    public ControllerMenu(int id, Inventory inventory, ControllerBlockEntity controller) {
        super(ModMenuTypes.CONTROLLER_MENU.get(), id);
        blockEntity = controller;
        player = inventory.player;
        access =
                controller != null && controller.getLevel() != null
                        ? ContainerLevelAccess.create(controller.getLevel(), controller.getBlockPos())
                        : ContainerLevelAccess.NULL;
    }

    public ControllerBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public ControllerSnapshotPayload getSnapshot() {
        return snapshot;
    }

    public void applySnapshot(ControllerSnapshotPayload incoming) {
        if (incoming.containerId() == containerId) {
            snapshot = incoming;
        }
    }

    @Override
    public boolean stillValid(Player requestingPlayer) {
        if (requestingPlayer.level().isClientSide()) {
            return requestingPlayer == player;
        }
        if (requestingPlayer != player
                || !requestingPlayer.isAlive()
                || requestingPlayer.isSpectator()
                || blockEntity == null
                || blockEntity.isRemoved()) {
            return false;
        }
        if (isWireless) {
            return wirelessSession != null
                    && wirelessSession.valid(requestingPlayer)
                    && wirelessSession.network() != null
                    && wirelessSession.network().getController() == blockEntity;
        }
        return blockEntity.getLevel() == requestingPlayer.level()
                && requestingPlayer.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(access, requestingPlayer, ModBlocks.CONTROLLER.get());
    }

    @Override
    public boolean clickMenuButton(Player requestingPlayer, int button) {
        if (!(requestingPlayer instanceof ServerPlayer serverPlayer)
                || requestingPlayer.containerMenu != this
                || !stillValid(requestingPlayer)) {
            return false;
        }
        if (button == FILTERS_BUTTON) {
            FilterManagerMenu.open(serverPlayer, blockEntity, wirelessSession);
            return true;
        }
        // Upgrade ids encode the expected level and overlap the ordinary terminal tab button range.
        if (isWireless && button >= WIRELESS_MODE_BUTTON_BASE && button <= WIRELESS_MODE_BUTTON_BASE + 5) {
            return wirelessSession.switchMode(requestingPlayer, 100 + button - WIRELESS_MODE_BUTTON_BASE);
        }
        if (button < 0) {
            return false;
        }
        int feature = button % UPGRADE_STRIDE;
        int expectedLevel = button / UPGRADE_STRIDE;
        if (feature >= DevelopmentAttribute.COUNT || expectedLevel > MAX_ATTRIBUTE_LEVEL) {
            return false;
        }
        message = blockEntity.purchaseDevelopment(DevelopmentAttribute.values()[feature], expectedLevel, serverPlayer);
        sendSnapshot(serverPlayer);
        return true;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer serverPlayer
                && (++ticks == 1 || ticks % SNAPSHOT_INTERVAL_TICKS == 0)
                && stillValid(player)) {
            sendSnapshot(serverPlayer);
        }
    }

    private void sendSnapshot(ServerPlayer target) {
        ResourceNetwork net = blockEntity.getNetwork();
        ResourceNetwork paymentNetwork = blockEntity.hasConflict() || net == null || !net.isActive() ? null : net;
        List<Integer> hubCounts = blockEntity.getUpgradeDeviceHubCounts();
        boolean creative = target.isCreative();
        List<DevelopmentView> views = new ArrayList<>();
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int level = blockEntity.getDevelopmentLevel(attribute);
            int maximum = DevelopmentConfig.maxLevel(attribute);
            boolean deviceUnlocked = creative || UpgradeDeviceHub.isAttributeUnlocked(attribute, hubCounts);
            List<DevelopmentView.Cost> costs = new ArrayList<>();
            boolean affordable = false;
            String availability = "Достигнут максимум";
            String next = "Максимальный уровень";
            if (level < maximum) {
                next = DevelopmentConfig.describe(attribute, level + 1);
                try {
                    List<ItemStack> price = DevelopmentConfig.cost(attribute, level + 1);
                    for (ItemStack item : price) {
                        int available =
                                UpgradeResourcePayment.countAvailable(paymentNetwork, target, ItemResource.of(item));
                        costs.add(
                                new DevelopmentView.Cost(
                                        item,
                                        item.getCount(),
                                        creative ? Math.max(item.getCount(), available) : available));
                    }
                    if (!deviceUnlocked) {
                        affordable = false;
                        availability = "Сначала подключите к сети: " + UpgradeDeviceHub.requirementHint(attribute);
                    } else {
                        affordable = creative || UpgradeResourcePayment.canAfford(price, paymentNetwork, target);
                        availability =
                                creative
                                        ? "Творческий режим: ресурсы и блоки не требуются"
                                        : affordable
                                                ? paymentNetwork == null
                                                        ? "Ресурсов инвентаря хватает"
                                                        : "Ресурсов сети и инвентаря хватает"
                                                : "Недостаточно ресурсов в инвентаре и доступной сети";
                    }
                } catch (IllegalArgumentException invalidCost) {
                    availability = "Ошибка стоимости в конфигурации";
                }
            }
            views.add(
                    new DevelopmentView(
                            level,
                            Math.max(level, maximum),
                            DevelopmentConfig.describe(attribute, level),
                            next,
                            costs,
                            affordable,
                            availability));
        }
        snapshot =
                new ControllerSnapshotPayload(
                        containerId,
                        blockEntity.getEnergyStorage().getEnergyStored(),
                        blockEntity.getEnergyStorage().getMaxEnergyStored(),
                        blockEntity.getLastDrain(),
                        net != null ? net.getFunctionalNodeCount() : 0,
                        blockEntity.hasConflict()
                                ? STATUS_CONFLICT
                                : net != null && net.isActive() ? STATUS_ACTIVE : STATUS_INACTIVE,
                        List.copyOf(views),
                        hubCounts,
                        message);
        PacketDistributor.sendToPlayer(target, snapshot);
    }

    @Override
    public ItemStack quickMoveStack(Player requestingPlayer, int index) {
        return ItemStack.EMPTY;
    }
}
