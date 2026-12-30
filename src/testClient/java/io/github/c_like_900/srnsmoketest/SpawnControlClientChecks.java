package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlFeature;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlMath;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlock;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.client.SpawnSuppressorScreen;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.client.SpawnerModulatorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;

/** Client UI smoke checks for Spawn Suppressor and Pheromone Spawner Modulator screens. */
final class SpawnControlClientChecks {
    private static final BlockPos CTRL_POS = new BlockPos(148, 100, 0);
    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureAndOpenSuppressor() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(6, 3, 4))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    level.setBlock(CTRL_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(1, 0, 0),
                            SpawnControlFeature.SUPPRESSOR_BLOCK.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            CTRL_POS.offset(2, 0, 0),
                            SpawnControlFeature.MODULATOR_BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(SpawnerModulatorBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
                    level.setBlock(CTRL_POS.offset(2, 0, 1), Blocks.SPAWNER.defaultBlockState(), Block.UPDATE_ALL);
                    var sp = (SpawnerBlockEntity) level.getBlockEntity(CTRL_POS.offset(2, 0, 1));
                    EntityType<?> creeperType =
                            BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("creeper"));
                    sp.setEntityId(creeperType, level.getRandom());

                    var ctrl = (ControllerBlockEntity) level.getBlockEntity(CTRL_POS);
                    ctrl.getEnergyStorage().setEnergyDirectly(100_000);
                    NetworkGraph.rebuildNetwork(level, CTRL_POS, ctrl.getNetwork());
                    ctrl.serverTick();

                    var sup = (SpawnSuppressorBlockEntity) level.getBlockEntity(CTRL_POS.offset(1, 0, 0));
                    sup.updateRuntimeState();
                    var mod = (SpawnerModulatorBlockEntity) level.getBlockEntity(CTRL_POS.offset(2, 0, 0));
                    mod.applyConfig(
                            new SpawnControlMath.ModulatorConfig(
                                    0, 0, false, true, false, false, SpawnControlMath.RS_ALWAYS));
                    mod.serverTick();

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.connection.teleport(
                            CTRL_POS.getX() + 1.5, CTRL_POS.getY() + 1.5, CTRL_POS.getZ() - 3.0, 0, 10);
                    player.openMenu(sup, sup::writeOpeningData);
                });
    }

    void verifySuppressorAndOpenModulator() {
        var mc = Minecraft.getInstance();
        check(mc.gui.screen() instanceof SpawnSuppressorScreen, "SpawnSuppressorScreen opened cleanly");
        clickButtonStartingWith(mc.gui.screen(), "Фильтр:");
        clickButtonStartingWith(mc.gui.screen(), "Граница зоны:");

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    var mod = (SpawnerModulatorBlockEntity) level.getBlockEntity(CTRL_POS.offset(2, 0, 0));
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.openMenu(mod, mod::writeOpeningData);
                });
    }

    void verifyModulatorAndCleanup() {
        var mc = Minecraft.getInstance();
        check(mc.gui.screen() instanceof SpawnerModulatorScreen, "SpawnerModulatorScreen opened cleanly");
        clickButtonStartingWith(mc.gui.screen(), "Без ИИ");
        mc.gui.setScreen(null);

        var server = mc.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(CTRL_POS.offset(-2, -1, -2), CTRL_POS.offset(6, 3, 4))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                });
    }

    private void clickButtonStartingWith(Screen screen, String prefix) {
        var button =
                screen.children().stream()
                        .filter(DarkButton.class::isInstance)
                        .map(DarkButton.class::cast)
                        .filter(b -> b.visible && b.getMessage().getString().startsWith(prefix))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing button starting with: " + prefix));
        check(button.active, "button clickable: " + prefix);
        button.mouseClicked(
                new MouseButtonEvent(button.getX() + 4, button.getY() + 4, new MouseButtonInfo(0, 0)), false);
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("SpawnControlClientChecks: " + msg);
        }
    }
}
