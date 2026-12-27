package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.DarkButton;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintData;
import io.github.c_like_900.simpleresourcenetwork.schematic.BlueprintItem;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlock;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorMenu;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicClientBridge;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicFeature;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicStorage;
import io.github.c_like_900.simpleresourcenetwork.schematic.client.BlueprintConfigScreen;
import io.github.c_like_900.simpleresourcenetwork.schematic.client.BlueprintLibraryScreen;
import io.github.c_like_900.simpleresourcenetwork.schematic.client.MatterProjectorScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Real integrated-client UI &amp; interaction smoke checks for the Holographic Blueprint &amp; Matter Projector system:
 * verifies Blank Blueprint capture -> Blueprint conversion -> BlueprintConfigScreen (Position + 3D-Tiling tabs) ->
 * MatterProjectorScreen instant snapshot, pushScreenLayer `.nbt` picker (server container stays open!), auto-placement,
 * Materials tab, Start/Toggle controls, and real in-world hologram + HUD rendering.
 */
final class SchematicClientChecks {
    private static final BlockPos CONTROLLER_POS = new BlockPos(70, 100, 0);
    private static final BlockPos CABLE_POS = new BlockPos(71, 100, 0);
    private static final BlockPos PROJECTOR_POS = new BlockPos(72, 100, 0);
    private static final BlockPos DRAWER_BRICKS_POS = new BlockPos(70, 100, 1);
    private static final BlockPos DRAWER_LANTERN_POS = new BlockPos(70, 100, 2);
    private static final BlockPos SAMPLE_MIN = new BlockPos(75, 100, 0);
    private static final BlockPos SAMPLE_MAX = new BlockPos(77, 102, 2);
    private static final String SMOKE_SCHEMATIC_NAME = "srn_smoke_arch";

    private int checks;

    int getCheckCount() {
        return checks;
    }

    void createFixtureWithBlankSelection() {
        var minecraft = Minecraft.getInstance();
        var server = minecraft.getSingleplayerServer();
        SchematicStorage.deleteLocalSchematic(SMOKE_SCHEMATIC_NAME);
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(new BlockPos(69, 99, -2), new BlockPos(79, 105, 6))) {
                        level.getChunkAt(p);
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    // Decorative 3x3x3 arch to capture
                    level.setBlock(SAMPLE_MIN, Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(SAMPLE_MIN.above(), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(SAMPLE_MIN.above(2), Blocks.SEA_LANTERN.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(SAMPLE_MIN.east(2), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            SAMPLE_MIN.east(2).above(), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            SAMPLE_MIN.east(2).above(2), Blocks.SEA_LANTERN.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            SAMPLE_MIN.east().above(2), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);

                    // Network: Controller + Cable + MatterProjector + 2 Drawers
                    level.setBlock(CONTROLLER_POS, ModBlocks.CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(CABLE_POS, ModBlocks.CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            PROJECTOR_POS,
                            SchematicFeature.PROJECTOR_BLOCK
                                    .get()
                                    .defaultBlockState()
                                    .setValue(MatterProjectorBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
                    level.setBlock(
                            DRAWER_BRICKS_POS, ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(
                            DRAWER_LANTERN_POS, ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), Block.UPDATE_ALL);

                    var controller = (ControllerBlockEntity) level.getBlockEntity(CONTROLLER_POS);
                    controller.getEnergyStorage().setEnergyDirectly(500_000);
                    var brickDrawer = (StorageDrawerBlockEntity) level.getBlockEntity(DRAWER_BRICKS_POS);
                    var lanternDrawer = (StorageDrawerBlockEntity) level.getBlockEntity(DRAWER_LANTERN_POS);
                    try (Transaction tx = Transaction.openRoot()) {
                        brickDrawer.getItemHandler().insert(0, ItemResource.of(Items.STONE_BRICKS), 64, tx);
                        lanternDrawer.getItemHandler().insert(0, ItemResource.of(Items.SEA_LANTERN), 16, tx);
                        tx.commit();
                    }
                    NetworkGraph.rebuildNetwork(level, CONTROLLER_POS, controller.getNetwork());
                    controller.serverTick();

                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(GameType.CREATIVE);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    ItemStack blank = new ItemStack(SchematicFeature.BLANK_BLUEPRINT.get());
                    player.setItemInHand(InteractionHand.MAIN_HAND, blank);
                    BlueprintItem.setSelectionCorner(player, blank, SAMPLE_MIN, true);
                    BlueprintItem.setSelectionCorner(player, blank, SAMPLE_MAX, false);
                    player.connection.teleport(76.5, 101.4, -3.6, 0, 8);
                });
    }

    void openBlankSaveScreen() {
        var minecraft = Minecraft.getInstance();
        ItemStack held = minecraft.player.getMainHandItem();
        check(held.is(SchematicFeature.BLANK_BLUEPRINT.get()), "player holds Blank Blueprint with active selection");
        var sel = BlueprintItem.getSelection(held);
        check(sel.isComplete() && sel.sizeX() == 3 && sel.sizeY() == 3 && sel.sizeZ() == 3, "selection synced 3x3x3");
        SchematicClientBridge.openBlankBlueprintScreen(sel);
        check(minecraft.gui.screen() instanceof BlueprintLibraryScreen, "Blank Blueprint opens BlueprintLibraryScreen");
        var nameBox = (net.minecraft.client.gui.components.EditBox) readField(minecraft.gui.screen(), "nameBox");
        check(nameBox != null, "Save tab renders file name input box");
        nameBox.setValue(SMOKE_SCHEMATIC_NAME);
    }

    void clickSaveBlueprint() {
        var screen = Minecraft.getInstance().gui.screen();
        check(screen instanceof BlueprintLibraryScreen, "BlueprintLibraryScreen still open on Save tab");
        clickButton(screen, "Сохранить в чертёж");
        check(Minecraft.getInstance().gui.screen() == null, "saving closes BlueprintLibraryScreen cleanly");
    }

    void verifyCapturedBlueprintAndOpenConfig() {
        var minecraft = Minecraft.getInstance();
        ItemStack held = minecraft.player.getMainHandItem();
        check(
                held.is(SchematicFeature.BLUEPRINT.get()),
                "saving Blank Blueprint immediately converts held item into written Blueprint");
        BlueprintData data = BlueprintItem.getData(held);
        check(
                data.hasSchematic()
                        && data.schematicName().equals(SMOKE_SCHEMATIC_NAME)
                        && data.sizeX() == 3
                        && data.sizeY() == 3
                        && data.sizeZ() == 3,
                "written Blueprint carries captured schematic metadata");
        check(
                SchematicStorage.localSchematicExists(SMOKE_SCHEMATIC_NAME),
                "captured .nbt file saved locally to schematics/");

        // Place hologram cleanly in front of player & open BlueprintConfigScreen
        BlueprintData placed = data.withPlacement(new BlockPos(72, 100, 2), true);
        BlueprintItem.setData(held, placed);
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    BlueprintItem.setData(player.getMainHandItem(), placed);
                    player.inventoryMenu.broadcastChanges();
                });
        SchematicClientBridge.openBlueprintConfigScreen(placed);
        check(minecraft.gui.screen() instanceof BlueprintConfigScreen, "written Blueprint opens BlueprintConfigScreen");
    }

    void verifyConfigPositionAndSwitchToTiling() {
        var screen = (BlueprintConfigScreen) Minecraft.getInstance().gui.screen();
        clickButton(screen, "Поворот: 0°");
        BlueprintData afterRot = BlueprintItem.getData(Minecraft.getInstance().player.getMainHandItem());
        check(afterRot.transform().rotation() == 1, "clicking Поворот rotates blueprint by 90° immediately");

        // Click 3D-Шаблон custom tab (left + 140..264, top + 25..42)
        int left = (int) readField(screen, "left");
        int top = (int) readField(screen, "top");
        screen.mouseClicked(new MouseButtonEvent(left + 200, top + 33, new MouseButtonInfo(0, 0)), false);
        check((boolean) readField(screen, "tilingTab"), "clicking 3D-Шаблон tab switches to tiling view");
    }

    void closeConfigForHologramShot() {
        var screen = (BlueprintConfigScreen) Minecraft.getInstance().gui.screen();
        clickButton(screen, "Готово");
        check(Minecraft.getInstance().gui.screen() == null, "Готово closes BlueprintConfigScreen");
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(
                () -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.connection.teleport(73.5, 101.4, -2.5, 0, 12);
                });
    }

    void openProjectorWithBlankSlot() {
        var minecraft = Minecraft.getInstance();
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    var projector = (MatterProjectorBlockEntity) level.getBlockEntity(PROJECTOR_POS);
                    projector
                            .getBlueprintInventory()
                            .setStackInSlot(0, new ItemStack(SchematicFeature.BLANK_BLUEPRINT.get()));
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.openMenu(projector, PROJECTOR_POS);
                    if (player.containerMenu instanceof MatterProjectorMenu menu) {
                        menu.sendSnapshotNow(player);
                    }
                });
    }

    void verifyProjectorAndPushFilePickerLayer() {
        var minecraft = Minecraft.getInstance();
        check(minecraft.gui.screen() instanceof MatterProjectorScreen, "MatterProjectorScreen opened from server");
        var screen = (MatterProjectorScreen) minecraft.gui.screen();
        check(screen.getMenu().getClientSnapshot() != null, "MatterProjectorScreen received instant snapshot on open");
        clickButton(screen, "Файлы .nbt");
        check(
                minecraft.gui.screen() instanceof BlueprintLibraryScreen,
                "clicking Файлы .nbt pushes BlueprintLibraryScreen layer");
        check(
                minecraft.player.containerMenu instanceof MatterProjectorMenu,
                "pushScreenLayer keeps server MatterProjectorMenu alive!");
    }

    void selectFileAndLoadIntoProjector() {
        var minecraft = Minecraft.getInstance();
        var screen = (BlueprintLibraryScreen) minecraft.gui.screen();
        var searchBox = (net.minecraft.client.gui.components.EditBox) readField(screen, "searchBox");
        check(searchBox != null, "file picker layer shows search box");
        searchBox.setValue(SMOKE_SCHEMATIC_NAME);
        clickButton(screen, "Загрузить в проектор");
    }

    void verifyProjectorLoadedAndOpenMaterialsTab() {
        var minecraft = Minecraft.getInstance();
        check(
                minecraft.gui.screen() instanceof MatterProjectorScreen,
                "loading .nbt pops layer cleanly back to MatterProjectorScreen");
        var screen = (MatterProjectorScreen) minecraft.gui.screen();
        var snap = screen.getMenu().getClientSnapshot();
        check(
                snap != null
                        && snap.blueprint().hasSchematic()
                        && snap.blueprint().placed()
                        && !snap.materials().isEmpty(),
                "bound .nbt auto-placed hologram in front of Projector and computed material list");

        // Switch to Materials tab (leftPos + 126..240, topPos + 57..73)
        screen.mouseClicked(
                new MouseButtonEvent(screen.getLeftPos() + 180, screen.getTopPos() + 64, new MouseButtonInfo(0, 0)),
                false);
        check((boolean) readField(screen, "materialsTab"), "clicking Материалы tab opens materials list");
    }

    void verifyStartAndToggleButtonsAndCleanup() {
        var minecraft = Minecraft.getInstance();
        var screen = (MatterProjectorScreen) minecraft.gui.screen();
        // Switch back to Control tab (leftPos + 8..122, topPos + 57..73)
        screen.mouseClicked(
                new MouseButtonEvent(screen.getLeftPos() + 60, screen.getTopPos() + 64, new MouseButtonInfo(0, 0)),
                false);
        check(!(boolean) readField(screen, "materialsTab"), "clicking Управление returns to control tab");

        clickButton(screen, "Голо: Вкл");
        clickButton(screen, "▶ Старт");

        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    var projector = (MatterProjectorBlockEntity) level.getBlockEntity(PROJECTOR_POS);
                    if (projector != null) {
                        for (int i = 0;
                                i < 160 && projector.getStatus() != MatterProjectorBlockEntity.STATUS_COMPLETED;
                                i++) {
                            projector.serverTick();
                        }
                    }
                });
    }

    void verifyBuildCompletedAndCleanup() {
        var minecraft = Minecraft.getInstance();
        var screen = (MatterProjectorScreen) minecraft.gui.screen();
        var snap = screen.getMenu().getClientSnapshot();
        check(snap != null && !snap.showHologram(), "clicking Голо: Вкл toggled showHologram to OFF on server");
        check(
                snap.statusCode() == MatterProjectorBlockEntity.STATUS_COMPLETED
                        || snap.statusCode() == MatterProjectorBlockEntity.STATUS_BUILDING,
                "clicking ▶ Старт really started Matter Projector construction (status=" + snap.statusCode() + ")");

        minecraft.gui.setScreen(null);
        SchematicStorage.deleteLocalSchematic(SMOKE_SCHEMATIC_NAME);
        var server = minecraft.getSingleplayerServer();
        server.execute(
                () -> {
                    var level = server.overworld();
                    for (BlockPos p : BlockPos.betweenClosed(new BlockPos(69, 99, -2), new BlockPos(79, 105, 6))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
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
            throw new AssertionError("SchematicClientChecks: " + msg);
        }
    }
}
