package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorFeature;
import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorStatus;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorMenu;
import io.github.c_like_900.simpleresourcenetwork.anchor.client.AnchorClientCache;
import io.github.c_like_900.simpleresourcenetwork.anchor.client.NetworkAnchorScreen;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;

import java.util.Set;

/** Verifies the Network Anchor screen, live metrics, overlay toggle button, and client chunk highlight cache. */
final class NetworkAnchorClientChecks {
    private static final BlockPos CONTROLLER_POS = new BlockPos(63, 100, 0);
    private static final BlockPos ANCHOR_POS = new BlockPos(64, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixture() {
        var minecraft = Minecraft.getInstance();
        minecraft.player.closeContainer();
        AnchorClientCache.clear();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.getChunkAt(CONTROLLER_POS);
                    level.getChunkAt(ANCHOR_POS);
                    level.removeBlock(ANCHOR_POS, false);
                    level.removeBlock(CONTROLLER_POS, false);
                    level.setBlock(CONTROLLER_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(ANCHOR_POS, AnchorFeature.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
                    var controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER_POS);
                    controller.getEnergyStorage().setEnergyDirectly(50_000);
                    NetworkGraph.rebuildNetwork(level, CONTROLLER_POS, controller.getNetwork());
                    controller.serverTick();
                    var anchor = (NetworkAnchorBlockEntity) level.getBlockEntity(ANCHOR_POS);
                    anchor.serverTick();
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    player.connection.teleport(64.5, 100, -2.5, 0, 12);
                    player.openMenu(anchor, anchor::writeOpeningData);
                });
    }

    void verifyOpenAndToggleOn() {
        var screen = screen();
        var menu = menu();
        check(screen.getTitle().getString().equals("Сетевой якорь"), "network anchor screen shows Russian title");
        check(menu.getStatus() == AnchorStatus.ACTIVE, "powered network anchor reports active status");
        check(
                menu.getLoadedChunksTotal() == 2
                        && menu.getLoadedChunksInDim() == 2
                        && menu.getLoadedChunksOtherDims() == 0,
                "network anchor reports both chunks spanned by the controller and anchor");
        check(
                menu.getAnchorRawDrain() > 0 && menu.getNetworkTotalDrain() >= menu.getAnchorEffectiveDrain(),
                "network anchor reports positive energy drain included in total network drain");
        check(!menu.isOverlayEnabled(), "chunk highlight overlay starts disabled");
        check(
                AnchorClientCache.getHighlightedChunks().isEmpty(),
                "client overlay cache is empty while highlight is disabled");

        var button = findToggleButton(screen);
        check(
                button.getMessage().getString().equals("Подсветка чанков: ВЫКЛ"),
                "overlay toggle button initially reads OFF");
        check(
                button.getX() >= screen.getLeftPos()
                        && button.getRight() <= screen.getLeftPos() + screen.getImageWidth()
                        && button.getY() >= screen.getTopPos()
                        && button.getBottom() <= screen.getTopPos() + screen.getImageHeight(),
                "overlay toggle button fits inside the network anchor panel");
        check(
                Minecraft.getInstance().font.width(button.getMessage()) <= button.getWidth() - 6,
                "overlay toggle button label fits within button width");

        clickButton(button);
    }

    void verifyOverlayOnAndToggleOff() {
        var screen = screen();
        var menu = menu();
        check(menu.isOverlayEnabled(), "clicking toggle enables overlay state on server and syncs menu");
        var button = findToggleButton(screen);
        check(
                button.getMessage().getString().equals("Подсветка чанков: ВКЛ"),
                "overlay toggle button updates live to ON");

        Set<ChunkPos> cached = AnchorClientCache.getHighlightedChunks();
        check(
                cached.size() == 2
                        && cached.contains(ChunkPos.containing(CONTROLLER_POS))
                        && cached.contains(ChunkPos.containing(ANCHOR_POS)),
                "client overlay cache receives both force-loaded chunk coordinates");

        clickButton(button);
    }

    void verifyOverlayOffAndCleanup() {
        var menu = menu();
        check(!menu.isOverlayEnabled(), "second click disables chunk highlight overlay");
        check(
                AnchorClientCache.getHighlightedChunks().isEmpty(),
                "disabling overlay clears highlighted chunks from client cache");

        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.removeBlock(ANCHOR_POS, false);
                    level.removeBlock(CONTROLLER_POS, false);
                });
    }

    private NetworkAnchorScreen screen() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.gui.screen() instanceof NetworkAnchorScreen,
                "registered network anchor screen opens from server packet");
        return (NetworkAnchorScreen) minecraft.gui.screen();
    }

    private NetworkAnchorMenu menu() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.player.containerMenu instanceof NetworkAnchorMenu, "real network anchor container is active");
        return (NetworkAnchorMenu) minecraft.player.containerMenu;
    }

    private DarkButton findToggleButton(NetworkAnchorScreen screen) {
        return screen.children().stream()
                .filter(DarkButton.class::isInstance)
                .map(DarkButton.class::cast)
                .filter(button -> button.getMessage().getString().startsWith("Подсветка чанков:"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing chunk highlight toggle button"));
    }

    private void clickButton(DarkButton button) {
        check(button.active, "overlay toggle button is clickable");
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
    }

    private void check(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
