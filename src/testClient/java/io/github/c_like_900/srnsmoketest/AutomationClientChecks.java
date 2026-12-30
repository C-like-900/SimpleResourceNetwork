package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.automation.AutomationFeature;
import io.github.c_like_900.simpleresourcenetwork.automation.AutomationMath;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlock;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.client.BlockBreakerScreen;
import io.github.c_like_900.simpleresourcenetwork.automation.client.TickAcceleratorScreen;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Client UI smoke check for Stage IX Automation Trio (Tick Accelerator + Block Breaker screens). */
final class AutomationClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(176, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpenAccelerator() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(5, 3, 3))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    BlockPos accelPos = CTRL_POS.offset(1, 0, 0);
                    BlockPos breakerPos = CTRL_POS.offset(2, 0, 0);
                    level.setBlock(
                            accelPos,
                            AutomationFeature.TICK_ACCELERATOR_BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(TickAcceleratorBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            breakerPos,
                            AutomationFeature.BLOCK_BREAKER_BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(BlockBreakerBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
                    level.setBlock(accelPos.south(), Blocks.FURNACE.defaultBlockState(), Block.UPDATE_ALL);

                    var ctrl = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    ctrl.getEnergyStorage().setEnergyDirectly(100_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, ctrl.getNetwork());
                    ctrl.serverTick();

                    var accel = (TickAcceleratorBlockEntity) level.getBlockEntity(accelPos);
                    accel.applyConfig(new AutomationMath.TickAcceleratorConfig(2, AutomationMath.RS_ALWAYS));
                    accel.executeAccelerationTick(level);

                    var breaker = (BlockBreakerBlockEntity) level.getBlockEntity(breakerPos);
                    breaker.setFilterTemplate(new ItemStack(Items.DIAMOND_ORE));
                    breaker.applyConfig(
                            new AutomationMath.BreakerConfig(
                                    15, true, AutomationMath.ENCHANT_FORTUNE, true, AutomationMath.RS_ALWAYS));

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.connection.teleport(
                            CTRL_POS.getX() + 1.0, CTRL_POS.getY() + 1.5, CTRL_POS.getZ() - 3.0, 0, 10);
                    player.openMenu(accel, accel::writeOpeningData);
                });
    }

    void verifyAcceleratorAndOpenBreaker() {
        var mc = Minecraft.getInstance();
        Screen scr = mc.gui.screen();
        check(scr instanceof TickAcceleratorScreen, "TickAcceleratorScreen opened cleanly");
        clickButtonStartingWith(scr, "×8");
        mc.gui.setScreen(null);

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    var breaker = (BlockBreakerBlockEntity) level.getBlockEntity(CTRL_POS.offset(2, 0, 0));
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.openMenu(breaker, breaker::writeOpeningData);
                });
    }

    void verifyBreakerAndCleanup() {
        var mc = Minecraft.getInstance();
        Screen scr = mc.gui.screen();
        check(scr instanceof BlockBreakerScreen, "BlockBreakerScreen opened cleanly");
        clickButtonStartingWith(scr, "Инструмент:");
        mc.gui.setScreen(null);

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-1, -1, -1), CTRL_POS.offset(5, 3, 3))) {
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
                        .orElseThrow(() -> new AssertionError("Missing Automation button: " + prefix));
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
        checks++;
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("AutomationClientChecks: " + msg);
        }
    }
}
