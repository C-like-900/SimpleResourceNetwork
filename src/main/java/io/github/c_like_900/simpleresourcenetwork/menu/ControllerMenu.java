package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModMenuTypes;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ControllerSnapshotPayload;
import io.github.c_like_900.simpleresourcenetwork.progression.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Server-bound management menu. Payment uses the network, so it exposes no upgrade or ghost slots. */
public class ControllerMenu extends AbstractContainerMenu {
    public static final int UPGRADE_STRIDE=32, FILTERS_BUTTON=1024;
    private final ControllerBlockEntity blockEntity;
    private final Player player;
    private final ContainerLevelAccess access;
    private ControllerSnapshotPayload snapshot;
    private String message = "";
    private int ticks;

    public ControllerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id,inventory,inventory.player.level().getBlockEntity(extra.readBlockPos()) instanceof ControllerBlockEntity c ? c : null);
    }
    public ControllerMenu(int id, Inventory inventory, ControllerBlockEntity controller) {
        super(ModMenuTypes.CONTROLLER_MENU.get(), id);
        blockEntity = controller;
        player = inventory.player;
        access = controller != null && controller.getLevel() != null
                ? ContainerLevelAccess.create(controller.getLevel(),controller.getBlockPos()) : ContainerLevelAccess.NULL;
    }
    public ControllerBlockEntity getBlockEntity() { return blockEntity; }
    public ControllerSnapshotPayload getSnapshot() { return snapshot; }
    public void applySnapshot(ControllerSnapshotPayload incoming) {
        if (incoming.containerId() == containerId) snapshot = incoming;
    }
    @Override public boolean stillValid(Player p) {
        if (p.level().isClientSide()) return true;
        return p == player && blockEntity != null && !blockEntity.isRemoved()
                && p.level().getBlockEntity(blockEntity.getBlockPos()) == blockEntity
                && stillValid(access,p,ModBlocks.CONTROLLER.get());
    }
    @Override public boolean clickMenuButton(Player p, int button) {
        if (!(p instanceof ServerPlayer sp) || !stillValid(p)) return false;
        if (button == FILTERS_BUTTON) { FilterManagerMenu.open(sp,blockEntity); return true; }
        if(button<0) return false;
        int feature = button % UPGRADE_STRIDE, expectedLevel = button / UPGRADE_STRIDE;
        if (feature >= DevelopmentAttribute.COUNT || expectedLevel > 5) return false;
        message = blockEntity.purchaseDevelopment(DevelopmentAttribute.values()[feature],expectedLevel);
        sendSnapshot(sp);
        return true;
    }
    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer sp && (++ticks == 1 || ticks % 20 == 0) && stillValid(player)) sendSnapshot(sp);
    }
    private void sendSnapshot(ServerPlayer target) {
        ResourceNetwork net = blockEntity.getNetwork();
        List<DevelopmentView> views = new ArrayList<>();
        for (DevelopmentAttribute branch:DevelopmentAttribute.values()) {
            int level=blockEntity.getDevelopmentLevel(branch), maximum=DevelopmentConfig.maxLevel(branch);
            List<DevelopmentView.Cost> costs=new ArrayList<>();
            boolean affordable=false;
            String availability="Достигнут максимум";
            String next="Максимальный уровень";
            if (level < maximum) {
                next=DevelopmentConfig.describe(branch,level+1);
                try {
                    List<ItemStack> price=DevelopmentConfig.cost(branch,level+1);
                    for (ItemStack item:price) costs.add(new DevelopmentView.Cost(item,item.getCount(),net != null ? net.getUpgradeResourceCount(item) : 0));
                    affordable=net != null && !blockEntity.hasConflict() && net.consumeUpgradeCost(price,true);
                    availability=net == null || !net.isActive() ? "Для оплаты нужна работающая сеть" : affordable ? "Ресурсов хватает" : "Недостаточно ресурсов";
                } catch (IllegalArgumentException invalidCost) { availability="Ошибка стоимости в конфигурации"; }
            }
            views.add(new DevelopmentView(level,Math.max(level,maximum),DevelopmentConfig.describe(branch,level),next,costs,affordable,availability));
        }
        snapshot=new ControllerSnapshotPayload(containerId,blockEntity.getEnergyStorage().getEnergyStored(),
                blockEntity.getEnergyStorage().getMaxEnergyStored(),blockEntity.getLastDrain(),
                net != null ? net.getFunctionalNodeCount() : 0, blockEntity.hasConflict() ? 2 : net != null && net.isActive() ? 1 : 0,
                List.copyOf(views),message);
        PacketDistributor.sendToPlayer(target,snapshot);
    }
    @Override public ItemStack quickMoveStack(Player p,int index) { return ItemStack.EMPTY; }
}
