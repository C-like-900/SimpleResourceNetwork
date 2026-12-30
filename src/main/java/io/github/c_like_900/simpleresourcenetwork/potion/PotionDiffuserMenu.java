package io.github.c_like_900.simpleresourcenetwork.potion;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import org.jetbrains.annotations.Nullable;

/**
 * Container menu for the Alchemical Potion Diffuser (4 potion filter channels + player inventory for easy clicking).
 */
public final class PotionDiffuserMenu extends AbstractContainerMenu {
    public static final int WIDTH = 276;
    public static final int HEIGHT = 262;
    public static final int INV_X = 57;
    public static final int INV_Y = 178;

    private final ContainerLevelAccess access;
    private final BlockPos pos;
    private final @Nullable PotionDiffuserBlockEntity serverBe;
    private final @Nullable ServerPlayer serverViewer;

    private PotionDiffuserMath.DiffuserConfig config;
    private boolean active;
    private boolean networkActive;
    private String statusText;
    private final ItemStack[] templates = new ItemStack[PotionDiffuserMath.CHANNEL_COUNT];
    private final int[] charges = new int[PotionDiffuserMath.CHANNEL_COUNT];
    private int serial;
    private int syncTicker;

    public PotionDiffuserMenu(int containerId, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(PotionFeature.MENU.get(), containerId);
        this.pos = buf.readBlockPos();
        this.access = ContainerLevelAccess.create(inv.player.level(), this.pos);
        this.serverBe = null;
        this.serverViewer = null;
        this.config = PotionDiffuserMath.DiffuserConfig.read(buf);
        this.active = buf.readBoolean();
        this.networkActive = buf.readBoolean();
        this.statusText = buf.readUtf(PotionFeature.DiffuserStatePayload.MAX_STR);
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            templates[i] = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            charges[i] = buf.readVarInt();
        }
        addPlayerInventory(inv);
    }

    public PotionDiffuserMenu(int containerId, Inventory inv, PotionDiffuserBlockEntity be) {
        super(PotionFeature.MENU.get(), containerId);
        this.pos = be.getBlockPos().immutable();
        this.access = ContainerLevelAccess.create(be.getLevel(), this.pos);
        this.serverBe = be;
        this.serverViewer = inv.player instanceof ServerPlayer sp ? sp : null;
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            templates[i] = ItemStack.EMPTY;
        }
        applyState(be.createStatePayload(containerId));
        addPlayerInventory(inv);
    }

    private void addPlayerInventory(Inventory inv) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    public BlockPos getPos() {
        return pos;
    }

    public PotionDiffuserMath.DiffuserConfig getConfig() {
        return config;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isNetworkActive() {
        return networkActive;
    }

    public String getStatusText() {
        return statusText;
    }

    public ItemStack getTemplate(int slot) {
        return (slot >= 0 && slot < templates.length) ? templates[slot] : ItemStack.EMPTY;
    }

    public int getCharge(int slot) {
        return (slot >= 0 && slot < charges.length) ? charges[slot] : 0;
    }

    public int getSerial() {
        return serial;
    }

    public void applyState(PotionFeature.DiffuserStatePayload payload) {
        if (payload == null || !payload.pos().equals(pos)) {
            return;
        }
        this.config = payload.config();
        this.active = payload.active();
        this.networkActive = payload.networkActive();
        this.statusText = payload.statusText();
        for (int i = 0; i < PotionDiffuserMath.CHANNEL_COUNT; i++) {
            templates[i] = i < payload.templates().size() ? payload.templates().get(i).copy() : ItemStack.EMPTY;
            charges[i] = i < payload.charges().length ? payload.charges()[i] : 0;
        }
        serial++;
    }

    public void handleConfigUpdate(PotionDiffuserMath.DiffuserConfig next) {
        if (serverBe != null) {
            serverBe.applyConfig(next);
            pushState();
        }
    }

    public void handleChannelFilter(int slot, ItemStack sample) {
        if (serverBe != null) {
            serverBe.setChannelFilter(slot, sample);
            pushState();
        }
    }

    private void pushState() {
        if (serverBe != null && serverViewer != null) {
            PotionFeature.DiffuserStatePayload payload = serverBe.createStatePayload(containerId);
            applyState(payload);
            PacketDistributor.sendToPlayer(serverViewer, payload);
        }
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (serverBe != null && ++syncTicker >= 10) {
            syncTicker = 0;
            pushState();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (serverBe != null && index >= 0 && index < slots.size()) {
            Slot slot = slots.get(index);
            if (slot.hasItem()) {
                ItemStack stack = slot.getItem();
                if (serverBe.absorbManualBottle(stack)) {
                    if (!player.isCreative()) {
                        stack.shrink(1);
                        player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE));
                    }
                    pushState();
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, PotionFeature.BLOCK.get());
    }
}
