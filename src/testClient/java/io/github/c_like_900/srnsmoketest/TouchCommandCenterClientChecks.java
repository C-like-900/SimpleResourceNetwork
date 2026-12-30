package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorScreen;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlock;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMode;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.redstone.client.RedstoneBeaconScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Real integrated-client UI smoke checks for Stage II (Touch Command Center): opens RedstoneBeaconScreen, toggles mode
 * &amp; signal strength, opens MonitorScreen with the «Пульт» preset, opens the «Кнопки (6)» source tab, and previews
 * interactive touch buttons in both GUI preview and live 3D world view.
 */
final class TouchCommandCenterClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(106, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpenBeacon() {
        var minecraft = Minecraft.getInstance();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(6, 4, 4))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(1, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(2, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(3, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);

                    // 2x2 Monitor facing NORTH so player stands at z = -4 looking SOUTH
                    for (int x = 1; x <= 2; x++) {
                        for (int y = 1; y <= 2; y++) {
                            level.setBlock(
                                    CTRL_POS.offset(x, y, 0),
                                    MonitorFeature.BLOCK
                                            .get()
                                            .defaultBlockState()
                                            .setValue(MonitorBlock.FACING, Direction.NORTH),
                                    Block.UPDATE_ALL);
                        }
                    }

                    BlockPos beaconPos = CTRL_POS.offset(3, 1, 0);
                    level.setBlock(
                            beaconPos,
                            RedstoneFeature.BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(RedstoneBeaconBlock.FACING, Direction.DOWN),
                            Block.UPDATE_ALL);
                    var beacon = (RedstoneBeaconBlockEntity) level.getBlockEntity(beaconPos);
                    beacon.applyConfig("Канал 1", RedstoneBeaconMode.TOGGLE, 15);
                    beacon.trigger();

                    var controller = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    controller.getEnergyStorage().setEnergyDirectly(100_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, controller.getNetwork());
                    controller.serverTick();

                    var mon = (MonitorBlockEntity) level.getBlockEntity(CTRL_POS.offset(1, 2, 0));
                    mon.serverTick();
                    MonitorBlockEntity anchor = mon.resolveAnchor();
                    anchor.updateSettings(MonitorSettings.preset(4), anchor.getSettingsRevision());
                    anchor.refreshSnapshotNow();

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(
                            CTRL_POS.getX() + 1.8, CTRL_POS.getY() + 1.5, CTRL_POS.getZ() - 3.2, 0, 5);
                    player.openMenu(beacon, beacon::writeOpeningData);
                });
    }

    void verifyBeaconAndOpenMonitorPreset() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof RedstoneBeaconScreen, "RedstoneBeaconScreen opens cleanly");
        var beaconScreen = (RedstoneBeaconScreen) minecraft.gui.screen();
        clickButtonStartingWith(beaconScreen, "Режим:");
        // Switch through Logic Beacon tabs (Ресурс -> FE % -> Крафт -> Игрок -> back to Ручной) to verify layout
        int left = beaconScreen.getLeftPos();
        int top = beaconScreen.getTopPos();
        for (int tab = 1; tab <= 4; tab++) {
            beaconScreen.mouseClicked(
                    new MouseButtonEvent(left + 12 + tab * 55 + 20, top + 30, new MouseButtonInfo(0, 0)), false);
        }
        beaconScreen.mouseClicked(new MouseButtonEvent(left + 32, top + 30, new MouseButtonInfo(0, 0)), false);
        clickButton(beaconScreen, "Сохранить");

        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    var mon = (MonitorBlockEntity) level.getBlockEntity(CTRL_POS.offset(1, 2, 0));
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.openMenu(
                            mon,
                            buf -> {
                                buf.writeBlockPos(mon.getBlockPos());
                                MonitorBlockEntity anchor = mon.resolveAnchor();
                                buf.writeBlockPos(anchor.getBlockPos());
                                buf.writeVarInt(anchor.getSettingsRevision());
                                anchor.getSettings().write(buf);
                            });
                });
    }

    void openMonitorCommandActionsTab() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof MonitorScreen, "MonitorScreen opens with Пульт preset");
        clickButton(minecraft.gui.screen(), "Пульт");
        clickButton(minecraft.gui.screen(), "Вид и масштаб");
    }

    void switchToActionsSourceTab() {
        var minecraft = Minecraft.getInstance();
        var screen = (MonitorScreen) minecraft.gui.screen();
        clickButton(screen, "Назад");
        clickButton(screen, "+ Добавить строку");
        clickButtonStartingWith(screen, "Количество предмета");
        clickButtonStartingWith(screen, "Кнопки");
    }

    void closeForWorldView() {
        Minecraft.getInstance().gui.setScreen(null);
    }

    void cleanup() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(6, 4, 4))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                });
    }

    private void clickButton(Screen screen, String label) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(b -> b.visible && b.getMessage().getString().equals(label))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing visible button: " + label));
        check(button.active, "button is clickable: " + label);
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
    }

    private void clickButtonStartingWith(Screen screen, String prefix) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(b -> b.visible && b.getMessage().getString().startsWith(prefix))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing visible button starting with: " + prefix));
        check(button.active, "button is clickable: " + prefix);
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("TouchCommandCenterClientChecks: " + msg);
        }
    }
}
