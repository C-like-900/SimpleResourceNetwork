package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorStatus;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerData;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerMenu;
import io.github.c_like_900.simpleresourcenetwork.generator.client.MatterSynthesizerRenderState;
import io.github.c_like_900.simpleresourcenetwork.generator.client.MatterSynthesizerRenderer;
import io.github.c_like_900.simpleresourcenetwork.generator.client.MatterSynthesizerScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Exercises the actual opening packet, container data and renderer in the disposable client world. */
final class SynthesizerClientChecks {
    private static final BlockPos POSITION = new BlockPos(40, 100, 0);
    private static final long LARGE_CONTRIBUTION = 123_456_789_012L;
    private static final long LARGE_THRESHOLD = 1_000_000_000_000L;
    private static final int START_ENERGY = 80_000;

    private int checks;
    private float previousAngleX;
    private float previousAngleY;
    private float previousAngleZ;

    int getCheckCount() {
        return checks;
    }

    void createEmptyFixture() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    level.getChunkAt(POSITION);
                    level.removeBlock(POSITION, false);
                    for (int x = -1; x <= 1; x++) {
                        for (int z = -1; z <= 1; z++) {
                            level.setBlock(
                                    POSITION.offset(x, -1, z),
                                    Blocks.SMOOTH_STONE.defaultBlockState(),
                                    Block.UPDATE_ALL);
                        }
                    }
                    level.setBlock(POSITION, GeneratorFeature.BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(40.5, 100, -2.5, 0, 12);
                    player.openMenu((MatterSynthesizerBlockEntity) level.getBlockEntity(POSITION), POSITION);
                });
    }

    void verifyEmptyMenu() {
        var menu = menu();
        check(menu.getSample().isEmpty(), "new synthesizer has no sample after real menu opening");
        check(menu.getContributed() == 0 && menu.getRequired() == 0, "new contribution counters synchronize as zero");
        check(menu.getStatus() == GeneratorStatus.NO_SAMPLE, "empty machine has a clear status");
        check(!menu.hasActiveNetwork(), "standalone GUI correctly reports no network");
        check(menu.slots.size() == 39, "sample, input, output and 36 player slots are present");
        check(
                !menu.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && !menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive()
                        && !visibleButton("Внести из сети")
                        && !visibleButton("Пауза"),
                "empty view exposes sample selection without unrelated machine slots or controls");
        for (int index = 0; index < menu.slots.size(); index++) {
            var slot = menu.slots.get(index);
            check(
                    slot.x >= 0
                            && slot.x + 16 <= MatterSynthesizerMenu.WIDTH
                            && slot.y >= 0
                            && slot.y + 16 <= MatterSynthesizerMenu.HEIGHT,
                    "synthesizer slot fits the panel: " + index);
        }
    }

    void openLargeContribution() {
        openSavedState(
                new MatterSynthesizerData(
                        new ItemStack(Items.COBBLESTONE),
                        LARGE_CONTRIBUTION,
                        LARGE_THRESHOLD,
                        false,
                        false,
                        START_ENERGY,
                        0,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY));
    }

    void verifyLargeContribution() {
        var menu = menu();
        check(
                menu.getContributed() == LARGE_CONTRIBUTION && menu.getRequired() == LARGE_THRESHOLD,
                "64-bit invested and required counts survive real menu synchronization above int range");
        check(menu.getSample().is(Items.COBBLESTONE), "sample synchronized through the actual opening packet");
        check(menu.getEnergy() == START_ENERGY, "receiving GUI state does not spend FE before unlocking");
        check(
                !menu.isUnlocked() && menu.getStatus() == GeneratorStatus.COLLECTING,
                "partially funded synthesizer stays locked");
        check(
                visibleButton("Внести из сети")
                        && !visibleButton("Пауза")
                        && menu.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && !menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive(),
                "training view contains donation controls without the production output");
        check(
                !menu.hasActiveNetwork()
                        && Minecraft.getInstance().player.isCreative()
                        && Minecraft.getInstance().gui.screen().children().stream()
                                .filter(DarkButton.class::isInstance)
                                .map(DarkButton.class::cast)
                                .anyMatch(
                                        button ->
                                                button.getMessage().getString().equals("Внести из сети")
                                                        && button.active),
                "the unchanged donation button remains enabled for creative learning without a network");
    }

    void openUnlocked() {
        openSavedState(
                new MatterSynthesizerData(
                        new ItemStack(Items.DIAMOND),
                        LARGE_THRESHOLD,
                        LARGE_THRESHOLD,
                        true,
                        false,
                        START_ENERGY,
                        0,
                        ItemStack.EMPTY,
                        new ItemStack(Items.DIAMOND, 4)));
    }

    void verifyUnlocked() {
        var menu = menu();
        check(
                menu.isUnlocked() && menu.getSample().is(Items.DIAMOND),
                "unlocked state arrives without another investment");
        check(menu.getStatus() == GeneratorStatus.READY, "powered unlocked machine reports synthesis");
        check(
                !visibleButton("Внести из сети")
                        && visibleButton("Пауза")
                        && !menu.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive(),
                "synthesis view replaces donation controls with pause and the output slot");
        check(
                menu.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).getItem().is(Items.DIAMOND),
                "actual output slot displays synthesized resource");
        check(
                menu.getEnergy() > 0 && menu.getEnergy() < START_ENERGY,
                "running server generator consumes energy while the GUI is open: energy="
                        + menu.getEnergy()
                        + ", progress="
                        + menu.getProgressTicks()
                        + ", status="
                        + menu.getStatus());
    }

    void togglePause() {
        var minecraft = Minecraft.getInstance();
        minecraft.gameMode.handleInventoryButtonClick(menu().containerId, MatterSynthesizerMenu.BUTTON_PAUSE);
    }

    void verifyPaused() {
        check(
                menu().isPaused() && menu().getStatus() == GeneratorStatus.PAUSED,
                "pause action reaches the server and synchronized status returns");
        check(
                visibleButton("Пуск") && !visibleButton("Внести из сети"),
                "paused synthesis exposes resume without reopening training controls");
    }

    void showInWorld() {
        var minecraft = Minecraft.getInstance();
        minecraft.player.closeContainer();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var generator = (MatterSynthesizerBlockEntity) server.overworld().getBlockEntity(POSITION);
                    generator.applyComponentsFromItemStack(
                            stateItem(
                                    new MatterSynthesizerData(
                                            new ItemStack(Items.COBBLESTONE),
                                            LARGE_THRESHOLD,
                                            LARGE_THRESHOLD,
                                            true,
                                            false,
                                            START_ENERGY,
                                            0,
                                            ItemStack.EMPTY,
                                            ItemStack.EMPTY)));
                    server.overworld()
                            .sendBlockUpdated(
                                    POSITION, generator.getBlockState(), generator.getBlockState(), Block.UPDATE_ALL);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.SPECTATOR);
                    player.connection.teleport(38.5, 100, -2.5, -31, 15);
                });
    }

    void rememberAnimation() {
        var state = renderState();
        check(!state.sample.isEmpty(), "world renderer resolves the selected resource model");
        check(state.running, "world renderer sees an active powered synthesizer");
        check(
                MatterSynthesizerRenderer.itemLightCoords(state) == LightCoordsUtil.FULL_BRIGHT,
                "active synthesizer illuminates its floating sample at full brightness");
        state.running = false;
        check(
                MatterSynthesizerRenderer.itemLightCoords(state) == state.lightCoords
                        && LightCoordsUtil.sky(state.lightCoords) == 15,
                "idle synthesizer sample uses surrounding world light instead of a darkened constant");
        previousAngleX = state.angleX;
        previousAngleY = state.angleY;
        previousAngleZ = state.angleZ;
    }

    void verifyAnimation() {
        var state = renderState();
        check(
                state.angleX != previousAngleX && state.angleY != previousAngleY && state.angleZ != previousAngleZ,
                "resource rotation advances independently on all three axes between rendered frames");
        check(state.angleX != state.angleY && state.angleY != state.angleZ, "three-axis rotation uses distinct phases");
    }

    private MatterSynthesizerRenderState renderState() {
        var minecraft = Minecraft.getInstance();
        var generator = (MatterSynthesizerBlockEntity) minecraft.level.getBlockEntity(POSITION);
        check(generator != null, "world synthesizer exists on the client");
        BlockEntityRenderer<MatterSynthesizerBlockEntity, MatterSynthesizerRenderState> renderer =
                minecraft.getBlockEntityRenderDispatcher().getRenderer(generator);
        check(renderer != null, "synthesizer renderer is registered");
        var state = renderer.createRenderState();
        renderer.extractRenderState(generator, state, .5f, Vec3.ZERO, null);
        return state;
    }

    private void openSavedState(MatterSynthesizerData state) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var generator = (MatterSynthesizerBlockEntity) server.overworld().getBlockEntity(POSITION);
                    generator.applyComponentsFromItemStack(stateItem(state));
                    server.overworld()
                            .sendBlockUpdated(
                                    POSITION, generator.getBlockState(), generator.getBlockState(), Block.UPDATE_ALL);
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.openMenu(generator, POSITION);
                });
    }

    private static ItemStack stateItem(MatterSynthesizerData state) {
        var item = new ItemStack(GeneratorFeature.ITEM.get());
        item.set(GeneratorFeature.DATA.get(), state);
        return item;
    }

    private MatterSynthesizerMenu menu() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.gui.screen() instanceof MatterSynthesizerScreen,
                "real generator menu opens its registered screen");
        check(minecraft.player.containerMenu instanceof MatterSynthesizerMenu, "real generator menu is synchronized");
        return (MatterSynthesizerMenu) minecraft.player.containerMenu;
    }

    private boolean visibleButton(String message) {
        return Minecraft.getInstance().gui.screen().children().stream()
                .filter(DarkButton.class::isInstance)
                .map(DarkButton.class::cast)
                .anyMatch(button -> button.visible && button.getMessage().getString().equals(message));
    }

    private void check(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
