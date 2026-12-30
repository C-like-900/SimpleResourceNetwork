package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.quarry.QuarryFeature;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryMath;
import io.github.c_like_900.simpleresourcenetwork.quarry.client.SpatialQuarryScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Client UI smoke check for Stage X's Clean Spatial Quarry screen (including field wireless link badge). */
final class SpatialQuarryClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(188, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpen() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(6, 3, 2))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    BlockPos relayPos = CTRL_POS.offset(1, 0, 0);
                    BlockPos quarryPos = CTRL_POS.offset(4, 0, 0);
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            relayPos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(quarryPos, QuarryFeature.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);

                    var ctrl = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    ctrl.getEnergyStorage().setEnergyDirectly(200_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, ctrl.getNetwork());
                    ctrl.serverTick();

                    var quarry = (SpatialQuarryBlockEntity) level.getBlockEntity(quarryPos);
                    quarry.setRemoteRelay(new NetworkLinkData(relayPos, level.dimension().identifier().toString()));
                    quarry.setFilterTemplate(new ItemStack(Items.DEEPSLATE_DIAMOND_ORE));
                    quarry.applyConfig(
                            new SpatialQuarryMath.QuarryConfig(
                                    16,
                                    SpatialQuarryMath.MODE_CLEAN_REPLACE,
                                    2,
                                    SpatialQuarryMath.ENCHANT_SILK,
                                    true,
                                    true,
                                    SpatialQuarryMath.RS_ALWAYS));

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.connection.teleport(
                            quarryPos.getX() + 0.5, quarryPos.getY() + 1.5, quarryPos.getZ() - 3.0, 0, 10);
                    player.openMenu(quarry, quarry::writeOpeningData);
                });
    }

    void verifyAndCleanup() {
        var mc = Minecraft.getInstance();
        Screen scr = mc.gui.screen();
        check(scr instanceof SpatialQuarryScreen, "SpatialQuarryScreen opened cleanly");
        clickButtonStartingWith(scr, "Режим:");
        clickButtonStartingWith(scr, "Рамка 3D:");
        mc.gui.setScreen(null);

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    if (level.getBlockEntity(CTRL_POS.offset(4, 0, 0)) instanceof SpatialQuarryBlockEntity q) {
                        q.setRemoteRelay(null);
                    }
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(6, 3, 2))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                });
    }

    private void clickButtonStartingWith(Screen screen, String prefix) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(b -> b.getMessage().getString().startsWith(prefix))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing SpatialQuarry button: " + prefix));
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
        checks++;
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("SpatialQuarryClientChecks: " + msg);
        }
    }
}
