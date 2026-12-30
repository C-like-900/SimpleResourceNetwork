package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.autocraft.SyncPinnedCraftsPayload;
import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSnapshot;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorTextLayout;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconConfig;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconKind;
import io.github.c_like_900.simpleresourcenetwork.redstone.LogicBeaconResourceType;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlock;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconMode;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneFeature;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologyBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.List;

/**
 * Dedicated-server integration checks for Stage II (Touch Command Center): Redstone Beacon channels/modes/power-loss,
 * real 3D touch hit-testing on a multi-block Monitor toggling redstone channels, synthesizers, condensers, gateways,
 * and ordering one-click autocraft jobs directly from the screen wall.
 */
final class TouchCommandCenterChecks {
    private static final BlockPos ORIGIN = new BlockPos(30_000, 120, 30_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new TouchCommandCenterChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -2, -2), ORIGIN.offset(12, 5, 6))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        // Core network: Controller + Cable spine + Machines + Beacons + 2x2 Monitor facing SOUTH
        BlockPos ctrlPos = ORIGIN;
        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        for (int x = 1; x <= 6; x++) {
            level.setBlock(ORIGIN.offset(x, 0, 0), ModBlocks.CABLE.get().defaultBlockState(), 3);
        }

        // 2x2 Monitor wall at (1..2, 1..2, 0) facing SOUTH
        for (int x = 1; x <= 2; x++) {
            for (int y = 1; y <= 2; y++) {
                level.setBlock(
                        ORIGIN.offset(x, y, 0),
                        MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.SOUTH),
                        3);
            }
        }

        // Two Redstone Beacons on different channels: "Ферма" (TOGGLE, strength 11) and "Двери" (PULSE_1S, strength 15)
        BlockPos stoneBelowA = ORIGIN.offset(4, -1, 0);
        BlockPos beaconAPos = ORIGIN.offset(4, 1, 0);
        BlockPos beaconBPos = ORIGIN.offset(5, 1, 0);
        level.setBlock(stoneBelowA, Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(
                beaconAPos,
                RedstoneFeature.BLOCK.get().defaultBlockState().setValue(RedstoneBeaconBlock.FACING, Direction.DOWN),
                3);
        level.setBlock(
                beaconBPos,
                RedstoneFeature.BLOCK.get().defaultBlockState().setValue(RedstoneBeaconBlock.FACING, Direction.DOWN),
                3);
        var beaconA = (RedstoneBeaconBlockEntity) level.getBlockEntity(beaconAPos);
        var beaconB = (RedstoneBeaconBlockEntity) level.getBlockEntity(beaconBPos);
        beaconA.applyConfig("Ферма", RedstoneBeaconMode.TOGGLE, 11);
        beaconB.applyConfig("Двери", RedstoneBeaconMode.PULSE_1S, 15);

        // Connected Synthesizer, Condenser, Gateway, Crafter + StorageDrawer with Oak Logs
        BlockPos synthPos = ORIGIN.offset(3, 1, 0);
        BlockPos condPos = ORIGIN.offset(6, 1, 0);
        BlockPos gwPos = ORIGIN.offset(6, 0, 1);
        BlockPos crafterPos = ORIGIN.offset(0, 0, 1);
        BlockPos drawerPos = ORIGIN.offset(0, 1, 0);
        level.setBlock(synthPos, GeneratorFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(condPos, AntimatterFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(gwPos, GatewayFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(
                crafterPos,
                ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.SOUTH),
                3);
        level.setBlock(ORIGIN.offset(0, 0, 2), Blocks.CRAFTER.defaultBlockState(), 3);
        level.setBlock(drawerPos, ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), 3);

        var drawer = (StorageDrawerBlockEntity) level.getBlockEntity(drawerPos);
        try (Transaction tx = Transaction.openRoot()) {
            drawer.getItemHandler().insert(0, ItemResource.of(new ItemStack(Items.OAK_LOG)), 16, tx);
            tx.commit();
        }

        // Load Oak Log -> 4 Oak Planks pattern into Crafter
        var crafter = (CrafterBlockEntity) level.getBlockEntity(crafterPos);
        ItemStack pattern = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        pattern.set(
                ModDataComponents.PATTERN_DATA.get(),
                new PatternData(List.of(new ItemStack(Items.OAK_LOG)), new ItemStack(Items.OAK_PLANKS, 4), false));
        crafter.getPatternInventory().setStackInSlot(0, pattern);

        var controller = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        controller.getEnergyStorage().setEnergyDirectly(100_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();

        check(
                controller.getNetwork().getRedstoneBeaconsSnapshot().size() == 2,
                "network discovers both redstone beacons");

        // Configure 2x2 Monitor anchor with 5 interactive buttons
        var monAny = (MonitorBlockEntity) level.getBlockEntity(ORIGIN.offset(2, 1, 0));
        monAny.serverTick();
        MonitorBlockEntity anchor = monAny.resolveAnchor();
        check(
                anchor.getPanelWidth() == 2 && anchor.getPanelHeight() == 2 && anchor.isRectangular(),
                "2x2 monitor panel assembled");

        MonitorSettings commandSettings =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.ACTION_REDSTONE,
                                        MonitorSettings.ICON,
                                        MonitorSettings.defaultItemForSource(MonitorSettings.ACTION_REDSTONE),
                                        "Ферма"),
                                MonitorSettings.widget(MonitorSettings.ACTION_SYNTHESIZER, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.ACTION_CONDENSER, MonitorSettings.ICON),
                                MonitorSettings.widget(MonitorSettings.ACTION_GATEWAY, MonitorSettings.ICON),
                                new MonitorSettings.Widget(
                                        MonitorSettings.ACTION_CRAFT,
                                        MonitorSettings.ICON,
                                        "minecraft:oak_planks",
                                        "Доски",
                                        4),
                                new MonitorSettings.Widget(
                                        MonitorSettings.ACTION_REDSTONE,
                                        MonitorSettings.ICON,
                                        MonitorSettings.defaultItemForSource(MonitorSettings.ACTION_REDSTONE),
                                        "Двери")),
                        100);
        check(anchor.updateSettings(commandSettings, anchor.getSettingsRevision()), "monitor accepts action widgets");
        anchor.refreshSnapshotNow();
        check(
                anchor.getSnapshot().rows().size() == 6
                        && anchor.getSnapshot().rows().stream().allMatch(MonitorSnapshot.Row::isButton),
                "snapshot emits interactive button metadata for all 6 action rows");

        // 1. Perform REAL 3D touch hit on Row 0 (Redstone channel "Ферма") on SOUTH face
        BlockHitResult row0Hit = buildFrontFaceHit(anchor, 0);
        check(monAny.handleTouchClick(null, row0Hit), "3D touch click on row 0 triggers redstone button");
        check(
                beaconA.isEffectivelyPowered()
                        && beaconA.getEffectiveSignal() == 11
                        && level.getBlockState(beaconAPos).getValue(RedstoneBeaconBlock.POWERED),
                "clicking Ферма button powers beaconA with exact strength 11");
        check(!beaconB.isEffectivelyPowered(), "channel filter leaves Двери beacon untouched");
        check(
                level.getSignal(beaconAPos, Direction.NORTH) == 11,
                "powered beacon emits configured weak redstone signal 11");

        // Verify clicking back face NEVER triggers a button
        BlockHitResult backHit =
                new BlockHitResult(row0Hit.getLocation(), Direction.NORTH, anchor.getBlockPos(), false);
        check(!monAny.handleTouchClick(null, backHit), "clicking monitor back face never triggers action");

        // 2. Touch click Row 1 -> pauses Synthesizer; second click -> resumes Synthesizer
        var synth = (MatterSynthesizerBlockEntity) level.getBlockEntity(synthPos);
        check(!synth.isPaused(), "synthesizer starts unpaused");
        check(
                anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 1)),
                "row 1 touch click triggers synthesizer button");
        check(synth.isPaused(), "first synthesizer button press pauses synthesizer");
        check(anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 1)), "second synthesizer button press resumes");
        check(!synth.isPaused(), "second press unpauses synthesizer");

        // 3. Touch click Row 2 -> pauses Condenser
        var cond = (AntimatterCondenserBlockEntity) level.getBlockEntity(condPos);
        check(!cond.isPaused(), "condenser starts unpaused");
        check(anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 2)), "row 2 touch click pauses condenser");
        check(cond.isPaused(), "condenser paused by touch button");

        // 4. Touch click Row 3 -> toggles Gateway EXTRACT -> INSERT -> EXTRACT
        var gw = (NetworkGatewayBlockEntity) level.getBlockEntity(gwPos);
        check(gw.getMode() == GatewayMode.EXTRACT, "gateway starts in EXTRACT mode");
        check(anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 3)), "row 3 touch click toggles gateway");
        check(gw.getMode() == GatewayMode.INSERT, "gateway switched to INSERT mode");

        // 5. Touch click Row 4 -> orders 4 Oak Planks autocraft directly from the wall
        check(controller.getNetwork().getActiveCraftJobs().isEmpty(), "no craft jobs before wall click");
        check(anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 4)), "row 4 touch click orders oak planks craft");
        check(
                !controller.getNetwork().getActiveCraftJobs().isEmpty(),
                "wall craft button scheduled live autocraft job");

        // 6. Touch click Row 5 -> fires 1-second pulse (20 ticks) on beaconB ("Двери")
        check(anchor.handleTouchClick(null, buildFrontFaceHit(anchor, 5)), "row 5 touch click fires pulse beacon");
        check(beaconB.isEffectivelyPowered() && beaconB.getPulseTicksRemaining() == 20, "pulse beacon active for 20t");
        for (int t = 0; t < 20; t++) {
            beaconB.serverTick();
        }
        check(
                !beaconB.isEffectivelyPowered()
                        && !level.getBlockState(beaconBPos).getValue(RedstoneBeaconBlock.POWERED),
                "pulse beacon automatically resets OFF after 20 ticks");

        // 7. Topology Map sees connected Redstone Beacons with active status
        var topo = NetworkTopologyBuilder.build(controller, 91);
        check(
                topo.nodes().stream().anyMatch(n -> n.blockId().equals("simple_resource_network:redstone_beacon")),
                "NetworkTopologyBuilder includes connected redstone beacons");

        // 8. Controller power loss cleanly shuts off powered TOGGLE beacon
        controller.getNetwork().setActive(false);
        check(
                !beaconA.isEffectivelyPowered()
                        && !level.getBlockState(beaconAPos).getValue(RedstoneBeaconBlock.POWERED),
                "network power loss turns off powered redstone beacon");
        controller.getNetwork().setActive(true);
        check(
                beaconA.isEffectivelyPowered() && level.getBlockState(beaconAPos).getValue(RedstoneBeaconBlock.POWERED),
                "restoring network power restores active toggle beacon");

        // 9. Logic Beacon automatic modes: RESOURCE (threshold + analog), ENERGY_HYSTERESIS (blackout-safe), AUTOCRAFT
        LogicBeaconConfig resCfg =
                new LogicBeaconConfig(
                        "Ресурс",
                        RedstoneBeaconMode.TOGGLE,
                        12,
                        LogicBeaconKind.RESOURCE,
                        LogicBeaconResourceType.ITEM,
                        "minecraft:oak_log",
                        32L,
                        LogicBeaconConfig.OP_LESS,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12);
        beaconB.applyLogicConfig(resCfg, null);
        // Drawer has 15 oak logs (16 - 1 consumed by craft) < 32 -> powered with strength 12!
        check(
                beaconB.isEffectivelyPowered() && beaconB.getEffectiveSignal() == 12,
                "Logic Beacon RESOURCE mode triggers strength 12 when oak logs < 32");

        LogicBeaconConfig analogResCfg =
                new LogicBeaconConfig(
                        "Ресурс",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.RESOURCE,
                        LogicBeaconResourceType.ITEM,
                        "minecraft:oak_log",
                        30L,
                        LogicBeaconConfig.OP_LESS,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12);
        beaconB.applyLogicConfig(analogResCfg, null);
        check(
                beaconB.getEffectiveSignal() >= 6 && beaconB.getEffectiveSignal() <= 9,
                "Logic Beacon RESOURCE analog mode emits proportional signal ~7-8 (got "
                        + beaconB.getEffectiveSignal()
                        + ")");

        // Energy Hysteresis mode: 20%..90% survives blackout (0% FE -> latches ON to start backup generators!)
        LogicBeaconConfig hystCfg =
                new LogicBeaconConfig(
                        "Энергия",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.ENERGY_HYSTERESIS,
                        LogicBeaconResourceType.ENERGY,
                        "",
                        100L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12);
        int maxFe = controller.getEnergyStorage().getMaxEnergyStored();
        controller.getEnergyStorage().setEnergyDirectly(0);
        controller.getNetwork().setActive(false);
        beaconB.applyLogicConfig(hystCfg, null);
        check(
                beaconB.isEffectivelyPowered() && beaconB.getEffectiveSignal() == 15 && beaconB.isHysteresisLatched(),
                "Logic Beacon ENERGY_HYSTERESIS latches ON even during 0% network blackout");

        // Recharging to 55% stays latched ON (no flicker), then reaching 95% turns OFF
        controller.getEnergyStorage().setEnergyDirectly((int) (maxFe * 0.55));
        controller.getNetwork().setActive(true);
        beaconB.evaluateAutomaticNow(true);
        check(
                beaconB.isEffectivelyPowered() && beaconB.isHysteresisLatched(),
                "Logic Beacon ENERGY_HYSTERESIS stays ON at 55% until maxPercent 90%");
        controller.getEnergyStorage().setEnergyDirectly((int) (maxFe * 0.95));
        beaconB.evaluateAutomaticNow(true);
        check(
                !beaconB.isEffectivelyPowered() && !beaconB.isHysteresisLatched(),
                "Logic Beacon ENERGY_HYSTERESIS turns OFF at 95%");

        // Autocraft mode sees the active Oak Planks craft job
        LogicBeaconConfig craftCfg =
                new LogicBeaconConfig(
                        "Крафт",
                        RedstoneBeaconMode.TOGGLE,
                        14,
                        LogicBeaconKind.AUTOCRAFT,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        LogicBeaconConfig.CRAFT_ANY_ACTIVE,
                        12);
        beaconB.applyLogicConfig(craftCfg, null);
        check(
                beaconB.isEffectivelyPowered() && beaconB.getEffectiveSignal() == 14,
                "Logic Beacon AUTOCRAFT mode fires strength 14 while job is active");

        // 10. SyncPinnedCraftsPayload StreamCodec round-trip for HUD-pinned autocraft orders
        var pinPayload =
                new SyncPinnedCraftsPayload(
                        List.of(
                                new SyncPinnedCraftsPayload.PinnedCraftEntry(
                                        7, new ItemStack(Items.OAK_PLANKS), 16, 4, 0, 2, false)));
        var pinBuf =
                new net.minecraft.network.RegistryFriendlyByteBuf(
                        io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        try {
            SyncPinnedCraftsPayload.STREAM_CODEC.encode(pinBuf, pinPayload);
            var decodedPin = SyncPinnedCraftsPayload.STREAM_CODEC.decode(pinBuf);
            check(
                    decodedPin.entries().size() == 1
                            && decodedPin.entries().getFirst().jobId() == 7
                            && decodedPin.entries().getFirst().remaining() == 4
                            && !decodedPin.entries().getFirst().completed(),
                    "SyncPinnedCraftsPayload StreamCodec round-trips cleanly");
        } finally {
            pinBuf.release();
        }

        // Stage VI — Wireless Redstone Radio Bridge (Transmitter -> Receiver across network + anti-feedback check!)
        BlockPos redstoneBlockPos = beaconAPos.north();
        beaconB.applyLogicConfig(
                new LogicBeaconConfig(
                        "РадиоА",
                        RedstoneBeaconMode.TOGGLE,
                        14,
                        LogicBeaconKind.RADIO_RECEIVER,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        true,
                        false,
                        20,
                        90,
                        0,
                        12,
                        "",
                        LogicBeaconConfig.RADIO_OP_DIRECT,
                        0),
                null);
        beaconA.applyLogicConfig(
                new LogicBeaconConfig(
                        "РадиоА",
                        RedstoneBeaconMode.TOGGLE,
                        15,
                        LogicBeaconKind.RADIO_TRANSMITTER,
                        LogicBeaconResourceType.ITEM,
                        "",
                        1L,
                        0,
                        false,
                        false,
                        20,
                        90,
                        0,
                        12,
                        "",
                        LogicBeaconConfig.RADIO_OP_DIRECT,
                        0),
                null);
        check(beaconA.getEffectiveSignal() == 0, "Radio Transmitter never outputs redstone itself");
        check(beaconB.getEffectiveSignal() == 0, "Radio Receiver starts at 0 while channel silent");

        level.setBlock(redstoneBlockPos, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        beaconA.onNeighborRedstoneChanged();
        check(beaconA.getTransmittedRadioSignal() == 15, "Radio Transmitter detects adjacent Redstone Block (15/15)");
        check(beaconB.getEffectiveSignal() == 15, "Radio Receiver mirrors 15/15 wirelessly in same tick");

        level.setBlock(redstoneBlockPos, Blocks.AIR.defaultBlockState(), 3);
        beaconA.onNeighborRedstoneChanged();
        check(beaconB.getEffectiveSignal() == 0, "Radio Receiver turns OFF immediately when transmitter loses signal");
    }

    private static BlockHitResult buildFrontFaceHit(MonitorBlockEntity anchor, int rowIndex) {
        Direction facing = anchor.getBlockState().getValue(MonitorBlock.FACING);
        Direction right = facing.getCounterClockWise();
        List<MonitorSnapshot.Row> rows = anchor.getSnapshot().rows();
        int[] heights = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            heights[i] = MonitorTextLayout.rowHeight(rows.get(i).style(), rows.get(i).isButton());
        }
        var layout =
                MonitorTextLayout.measure(
                        anchor.getPanelWidth(), anchor.getPanelHeight(), heights, anchor.getSettings().scalePercent());
        MonitorTextLayout.Cell target =
                layout.cells().stream()
                        .filter(c -> c.row() == rowIndex)
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Row not laid out: " + rowIndex));
        float scale = MonitorTextLayout.scale(anchor.getSettings().scalePercent());
        double rightBlocks = (target.x() + target.width() * 0.5f) * scale - 0.47;
        double downBlocks = (target.y() + target.height() * 0.5f) * scale - 0.47;
        BlockPos ap = anchor.getBlockPos();
        Vec3 hitLoc =
                new Vec3(
                        ap.getX() + 0.5 + rightBlocks * right.getStepX() + facing.getStepX() * 0.5,
                        ap.getY() + 0.5 - downBlocks,
                        ap.getZ() + 0.5 + rightBlocks * right.getStepZ() + facing.getStepZ() * 0.5);
        return new BlockHitResult(hitLoc, facing, ap, false);
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("TouchCommandCenterChecks: " + msg);
        }
    }
}
