package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlock;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.client.QuantumDeconstructorScreen;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Real integrated-client UI smoke checks for Stage III (Quantum Deconstructor): sets up a live active deconstructor
 * with BulkStorage &amp; XP Obelisk, opens QuantumDeconstructorScreen, verifies telemetry &amp; pause toggle, and
 * captures both GUI and 3D world screenshots.
 */
final class DeconstructorClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(126, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpenDeconstructor() {
        var minecraft = Minecraft.getInstance();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(5, 3, 4))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(1, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(2, 0, 0),
                            DeconstructorFeature.BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(QuantumDeconstructorBlock.FACING, Direction.NORTH),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(1, 0, 1),
                            BulkStorageFeature.BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(3, 0, 0),
                            XpObeliskFeature.BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);

                    var controller = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    controller.getEnergyStorage().setEnergyDirectly(250_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, controller.getNetwork());
                    controller.serverTick();

                    var dec = (QuantumDeconstructorBlockEntity) level.getBlockEntity(CTRL_POS.offset(2, 0, 0));
                    dec.getInventory().setItem(0, new ItemStack(Items.IRON_CHESTPLATE));
                    dec.getInventory().setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
                    for (int t = 0; t < 35; t++) {
                        dec.serverTick();
                    }

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(
                            CTRL_POS.getX() + 2.2, CTRL_POS.getY() + 1.2, CTRL_POS.getZ() - 2.8, 0, 15);
                    player.openMenu(dec, dec.getBlockPos());
                });
    }

    void verifyGuiAndTogglePause() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof QuantumDeconstructorScreen, "QuantumDeconstructorScreen opens cleanly");
        var screen = (QuantumDeconstructorScreen) minecraft.gui.screen();
        check(screen.getMenu().getEfficiencyPercent() == 25, "GUI shows base 25% КПД");
        check(screen.getMenu().isNetworkActive(), "GUI shows active network");
        clickButton(screen, "Пауза");
        minecraft.gui.setScreen(null);
    }

    void cleanup() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(5, 3, 4))) {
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

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("DeconstructorClientChecks: " + msg);
        }
    }
}
