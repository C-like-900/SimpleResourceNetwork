package io.github.c_like_900.simpleresourcenetwork.monitor;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Configuration-only container; it never moves the player's items. */
public class MonitorMenu extends AbstractContainerMenu {
    private final Player player;
    private final BlockPos clickedPos;
    private final BlockPos anchorPos;
    private MonitorSettings settings;
    private int revision;
    private String message = "";
    private int replySerial;

    public MonitorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(MonitorFeature.MENU.get(), id);
        player = inventory.player;
        clickedPos = buffer.readBlockPos();
        anchorPos = buffer.readBlockPos();
        revision = buffer.readVarInt();
        settings = MonitorSettings.read(buffer);
    }

    public MonitorMenu(int id, Inventory inventory, MonitorBlockEntity entity) {
        super(MonitorFeature.MENU.get(), id);
        player = inventory.player;
        clickedPos = entity.getBlockPos();
        MonitorBlockEntity anchor = entity.resolveAnchor();
        anchorPos = anchor.getBlockPos();
        settings = anchor.getSettings();
        revision = anchor.getSettingsRevision();
    }

    public BlockPos getAnchorPos() {
        return anchorPos;
    }

    public MonitorSettings getSettings() {
        return settings;
    }

    public int getRevision() {
        return revision;
    }

    public int getReplySerial() {
        return replySerial;
    }

    public String getMessage() {
        return message;
    }

    public MonitorBlockEntity getAnchor() {
        return player.level().isLoaded(anchorPos)
                        && player.level().getBlockEntity(anchorPos) instanceof MonitorBlockEntity monitor
                ? monitor
                : null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) {
            return true;
        }
        return player.level().isLoaded(clickedPos)
                && player.level().getBlockEntity(clickedPos) instanceof MonitorBlockEntity monitor
                && monitor.resolveAnchor().getBlockPos().equals(anchorPos)
                && player.distanceToSqr(clickedPos.getX() + .5, clickedPos.getY() + .5, clickedPos.getZ() + .5) <= 64;
    }

    public void apply(MonitorSettingsPayload payload, Player sender) {
        if (!(sender instanceof ServerPlayer serverPlayer)
                || !stillValid(sender)
                || !payload.anchor().equals(anchorPos)) {
            return;
        }
        MonitorBlockEntity anchor = getAnchor();
        if (anchor == null) {
            return;
        }
        boolean saved = anchor.updateSettings(payload.settings(), payload.revision());
        PacketDistributor.sendToPlayer(
                serverPlayer,
                new MonitorMenuStatePayload(
                        containerId,
                        anchor.getSettingsRevision(),
                        anchor.getSettings(),
                        saved
                                ? "Настройки сохранены для всей панели"
                                : "Панель изменилась. Настройки обновлены; повторите правку"));
    }

    public void receive(MonitorMenuStatePayload payload) {
        settings = payload.settings();
        revision = payload.revision();
        message = payload.message();
        replySerial++;
    }
}
