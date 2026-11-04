package io.github.c_like_900.simpleresourcenetwork.menu;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.menu.TerminalMenus;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A server-side capability tied to the exact held item and its original binding. */
public final class WirelessTerminalSession {
    public static final int CONTROLLER_MODE = 5;
    private static final int FIRST_MODE_BUTTON = 100;
    private static final int LAST_MODE_BUTTON = 105;

    private final Player owner;
    private final ItemStack terminal;
    private final InteractionHand hand;
    private final NetworkLinkData link;
    private final Level level;
    private final BlockPos pos;

    private WirelessTerminalSession(Player owner, ItemStack terminal, InteractionHand hand, Level level, BlockPos pos) {
        this.owner = owner;
        this.terminal = terminal;
        this.hand = hand;
        this.level = level;
        this.pos = pos.immutable();
        this.link = terminal.get(ModDataComponents.NETWORK_LINK.get());
    }

    public static WirelessTerminalSession capture(Player player, Level level, BlockPos pos) {
        return capture(player, level, pos, null);
    }

    public static WirelessTerminalSession capture(Player player, Level level, BlockPos pos, ItemStack expected) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (expected != null && stack != expected) {
                continue;
            }
            NetworkLinkData link = stack.get(ModDataComponents.NETWORK_LINK.get());
            if (stack.getItem() instanceof WirelessTerminalItem
                    && link != null
                    && link.pos().equals(pos)
                    && link.dimension().equals(level.dimension().identifier().toString())) {
                return new WirelessTerminalSession(player, stack, hand, level, pos);
            }
        }
        return null;
    }

    public ResourceNetwork network() {
        if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ControllerBlockEntity controller)) {
            return null;
        }
        return controller.getNetwork();
    }

    public TerminalData getTerminalData() {
        return TerminalData.get(terminal);
    }

    public ItemStack terminal() {
        return terminal;
    }

    public boolean canMode(int mode) {
        return switch (mode) {
            case 0, 3, 4, CONTROLLER_MODE -> true;
            case 1 -> getTerminalData().canPatterns();
            case 2 -> getTerminalData().canJobs();
            default -> false;
        };
    }

    public boolean valid(Player player) {
        // Identity is intentional: replacing the held stack must invalidate an already-open menu.
        if (player != owner
                || !player.isAlive()
                || player.isSpectator()
                || player.getItemInHand(hand) != terminal
                || terminal.isEmpty()
                || !link.equals(terminal.get(ModDataComponents.NETWORK_LINK.get()))) {
            return false;
        }
        ResourceNetwork network = network();
        if (network == null || !network.isActive()) {
            return false;
        }
        if (!player.level().dimension().equals(level.dimension())) {
            return network.getDimensionalTransceiverCount() > 0;
        }
        if (network.getTransceiverCount() > 0) {
            return true;
        }
        ControllerBlockEntity controller = network.getController();
        double range = controller.getWirelessTerminalRange();
        return player.blockPosition().distSqr(pos) <= range * range;
    }

    /** Vanilla menu buttons already include and validate the current container id. */
    public boolean switchMode(Player player, int button) {
        if (button < FIRST_MODE_BUTTON
                || button > LAST_MODE_BUTTON
                || !(player instanceof ServerPlayer serverPlayer)
                || !valid(player)) {
            return false;
        }
        int mode = button - FIRST_MODE_BUTTON;
        if (!canMode(mode)) {
            return false;
        }
        if (mode == 3 || mode == 4) {
            TerminalMenus.open(serverPlayer, terminal, hand, mode == 4);
            return true;
        }
        ((WirelessTerminalItem) terminal.getItem()).openMode(serverPlayer, terminal, (ServerLevel) level, pos, mode);
        return true;
    }
}
