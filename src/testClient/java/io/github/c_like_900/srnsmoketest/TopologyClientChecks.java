package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.ControllerScreen;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.telemetry.NetworkTelemetrySnapshot;
import io.github.c_like_900.simpleresourcenetwork.telemetry.client.NetworkTelemetryScreen;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;
import io.github.c_like_900.simpleresourcenetwork.topology.client.NetworkTopologyScreen;
import io.github.c_like_900.simpleresourcenetwork.topology.client.NetworkWaypointRenderer;
import io.github.c_like_900.simpleresourcenetwork.topology.client.Topology3DScene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Real integrated-client UI smoke checks for the Controller's Blueprint CAD &amp; 3D Network Topology Map: opens
 * ControllerScreen, clicks «Схема сети», verifies pushScreenLayer + live server snapshot, switches to FE/t Heat Map and
 * 3D Isometric View, and clicks «Показать в мире» to verify the 3D X-Ray beacon &amp; HUD compass pill.
 */
final class TopologyClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(86, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createMultiFloorFixtureAndOpenController() {
        var minecraft = Minecraft.getInstance();
        NetworkWaypointRenderer.clear();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-3, -1, -3), CTRL_POS.offset(12, 5, 8))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    // Floor 1: Controller + L-bend cables + BulkStorage + Crafter + CraftingCable + PatternStorage +
                    // EnergyCell
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    for (int x = 1; x <= 4; x++) {
                        level.setBlock(
                                CTRL_POS.offset(x, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    }
                    for (int z = 1; z <= 3; z++) {
                        level.setBlock(
                                CTRL_POS.offset(4, 0, z), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    }
                    level.setBlock(
                            CTRL_POS.offset(4, 0, 4),
                            BulkStorageFeature.BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(0, 0, 1), ModBlocks.CRAFTER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(0, 0, 2),
                            ModBlocks.CRAFTING_CABLE.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(0, 0, 3),
                            ModBlocks.PATTERN_STORAGE.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(0, 1, 0),
                            EnergyCellFeature.BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);

                    // Floor 2: Synthesizer + Wireless Relay pair
                    level.setBlock(
                            CTRL_POS.offset(4, 2, 4),
                            GeneratorFeature.BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(4, 1, 4), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    BlockPos relayA = CTRL_POS.offset(0, 2, 0);
                    BlockPos relayB = CTRL_POS.offset(8, 2, 2);
                    level.setBlock(relayA, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(relayB, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            relayB.below(), ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), Block.UPDATE_ALL);
                    var rA = (WirelessTransceiverBlockEntity) level.getBlockEntity(relayA);
                    var rB = (WirelessTransceiverBlockEntity) level.getBlockEntity(relayB);
                    rA.addConnection(level.dimension(), relayB);
                    rB.addConnection(level.dimension(), relayA);

                    var controller = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    controller.getEnergyStorage().setEnergyDirectly(250_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, controller.getNetwork());
                    controller.serverTick();
                    var telemetry = controller.getNetwork().getTelemetry();
                    for (int s = 0; s < 12; s++) {
                        controller.getEnergyStorage().setEnergyDirectly(30_000 + s * 1_400);
                        telemetry.sampleNetwork(controller.getNetwork(), controller);
                    }
                    controller.getEnergyStorage().setEnergyDirectly(250_000);

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(
                            CTRL_POS.getX() + 2.5, CTRL_POS.getY() + 2.0, CTRL_POS.getZ() - 5.0, 0, 12);
                    player.openMenu(controller, CTRL_POS);
                });
    }

    void openTelemetryFromController() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof ControllerScreen, "ControllerScreen opened for telemetry test");
        clickButton(minecraft.gui.screen(), "Графики");
        check(
                minecraft.gui.screen() instanceof NetworkTelemetryScreen,
                "clicking Графики pushes NetworkTelemetryScreen layer");
    }

    void verifyTelemetryAndReturnToController() {
        var minecraft = Minecraft.getInstance();
        var screen = (NetworkTelemetryScreen) minecraft.gui.screen();
        var snap = (NetworkTelemetrySnapshot) readField(screen, "snapshot");
        check(
                snap != null && snap.series().size() >= 5 && snap.selectedPoints().length >= 5,
                "telemetry dashboard received live series and chart points");
        clickButton(screen, "Назад");
        check(minecraft.gui.screen() instanceof ControllerScreen, "Назад from telemetry pops back to Controller");
    }

    void openTopologyFromController() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof ControllerScreen, "ControllerScreen opened for topology test");
        clickButton(minecraft.gui.screen(), "Схема сети");
        check(
                minecraft.gui.screen() instanceof NetworkTopologyScreen,
                "clicking Схема сети pushes NetworkTopologyScreen layer");
    }

    void verify3DDefaultAndSwitchToHeatMap() {
        var screen = (NetworkTopologyScreen) Minecraft.getInstance().gui.screen();
        var snap = (NetworkTopologySnapshot) readField(screen, "snapshot");
        check(snap != null && snap.nodes().size() >= 9, "topology screen received live multi-floor snapshot");
        check(!snap.segments().isEmpty(), "topology snapshot includes compressed cable and wireless segments");
        check((boolean) readField(screen, "mode3D"), "topology screen opens in real 3D block mode by default");
        var scene = (Topology3DScene) readField(screen, "scene");
        check(
                scene != null && scene.blocks().size() >= 9 && !scene.conduits().isEmpty(),
                "GPU 3D scene resolved real 3D blocks and cable/wireless conduits");

        // Click the FE/t heat map filter chip (index 5)
        clickFilterChip(screen, "FE/т");
        check((int) readField(screen, "filterMode") == 5, "clicking FE/т chip switches to 3D Heat Map mode");
    }

    void switchTo2DTopDownPlan() {
        var screen = (NetworkTopologyScreen) Minecraft.getInstance().gui.screen();
        clickFilterChip(screen, "Все");
        int tab2DX = invokeIntMethod(screen, "tab2DX");
        int top = (int) readField(screen, "top");
        screen.mouseClicked(new MouseButtonEvent(tab2DX + 24, top + 12, new MouseButtonInfo(0, 0)), false);
        check(
                !(boolean) readField(screen, "mode3D"),
                "clicking 2D План switches cleanly to orthographic top-down plan");
    }

    void activateWorldWaypoint() {
        var screen = (NetworkTopologyScreen) Minecraft.getInstance().gui.screen();
        clickButton(screen, "Показать в мире");
        check(Minecraft.getInstance().gui.screen() == null, "Показать в мире closes menus to reveal X-Ray beacon");
        check(NetworkWaypointRenderer.getActive() != null, "Показать в мире activates 15-second X-Ray waypoint beacon");
    }

    void cleanup() {
        NetworkWaypointRenderer.clear();
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-3, -1, -3), CTRL_POS.offset(12, 5, 8))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                });
    }

    private void clickFilterChip(NetworkTopologyScreen screen, String label) {
        var chips = (java.util.List<?>) readField(screen, "filterChips");
        for (Object chip : chips) {
            try {
                var mLabel = chip.getClass().getDeclaredMethod("label");
                mLabel.setAccessible(true);
                String lbl = (String) mLabel.invoke(chip);
                if (label.equals(lbl)) {
                    var mX = chip.getClass().getDeclaredMethod("x");
                    var mY = chip.getClass().getDeclaredMethod("y");
                    mX.setAccessible(true);
                    mY.setAccessible(true);
                    int x = (int) mX.invoke(chip);
                    int y = (int) mY.invoke(chip);
                    screen.mouseClicked(new MouseButtonEvent(x + 6, y + 6, new MouseButtonInfo(0, 0)), false);
                    return;
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        throw new AssertionError("Missing filter chip: " + label);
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

    private static int invokeIntMethod(Object obj, String name) {
        try {
            var m = obj.getClass().getDeclaredMethod(name);
            m.setAccessible(true);
            return (int) m.invoke(obj);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object readField(Object obj, String name) {
        try {
            var f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(obj);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("TopologyClientChecks: " + msg);
        }
    }
}
