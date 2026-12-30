package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.potion.client.PotionDiffuserScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Client UI smoke check for Stage VIII's Alchemical Potion Diffuser screen. */
final class PotionDiffuserClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(164, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpen() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(4, 3, 2))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(1, 0, 0), PotionFeature.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);

                    var ctrl = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    ctrl.getEnergyStorage().setEnergyDirectly(100_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, ctrl.getNetwork());
                    ctrl.serverTick();

                    var diff = (PotionDiffuserBlockEntity) level.getBlockEntity(CTRL_POS.offset(1, 0, 0));
                    var swift =
                            BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace("swiftness")).orElseThrow();
                    var night =
                            BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace("night_vision")).orElseThrow();
                    diff.absorbManualBottle(PotionContents.createItemStack(Items.POTION, swift));
                    diff.absorbManualBottle(PotionContents.createItemStack(Items.POTION, night));
                    diff.executeDiffusionPulse(level);

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.connection.teleport(
                            CTRL_POS.getX() + 0.5, CTRL_POS.getY() + 1.5, CTRL_POS.getZ() - 3.0, 0, 10);
                    player.openMenu(diff, diff::writeOpeningData);
                });
    }

    void verifyAndCleanup() {
        var mc = Minecraft.getInstance();
        Screen scr = mc.gui.screen();
        check(scr instanceof PotionDiffuserScreen, "PotionDiffuserScreen opened cleanly");
        clickButtonStartingWith(scr, "+8");
        clickButtonStartingWith(scr, "Редстоун:");
        mc.gui.setScreen(null);

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(4, 3, 2))) {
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
                        .orElseThrow(() -> new AssertionError("Missing PotionDiffuser button: " + prefix));
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
        checks++;
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("PotionDiffuserClientChecks: " + msg);
        }
    }
}
