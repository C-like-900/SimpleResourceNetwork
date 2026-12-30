package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.client.gui.PatternPresentation;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Isolated opt-in test mod, executed on a genuine dedicated-server thread. */
@Mod("srn_smoke_test")
public final class ServerSmokeMod {
    private int checks;
    private boolean finished;

    public ServerSmokeMod(IEventBus modEventBus) {
        modEventBus.addListener(CreativeEnergySourceChecks::registerCapabilities);
        modEventBus.addListener(CrafterEnergyTransferChecks::registerCapabilities);
        ProcessingSequenceChecks.register(modEventBus);
        FluidGasAutocraftChecks.register(modEventBus);
        NeoForge.EVENT_BUS.addListener(this::started);
    }

    private void started(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        try {
            run(server);
            ChunkLifecycleChecks.start(
                    server,
                    additional -> {
                        checks += additional;
                        finish(server, null);
                    },
                    failure -> finish(server, failure));
        } catch (Throwable failure) {
            finish(server, failure);
        }
    }

    private void finish(MinecraftServer server, Throwable failure) {
        if (finished) {
            return;
        }
        finished = true;
        String result = "PASS: " + checks + " dedicated-server integration checks\n";
        if (failure != null) {
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            result = "FAIL after " + checks + " checks\n" + trace;
        }
        try {
            Files.writeString(Path.of("integration-result.txt"), result);
        } catch (IOException writeFailure) {
            throw new UncheckedIOException(writeFailure);
        }
        System.out.println("SRN_INTEGRATION_RESULT " + result);
        server.halt(false);
    }

    private void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    private BlockEntity place(ServerLevel level, int x, int y, int z, BlockState state) {
        BlockPos position = new BlockPos(x, y, z);
        level.getChunkAt(position);
        level.setBlock(position, state, 3);
        return level.getBlockEntity(position);
    }

    private void run(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.getChunkAt(new BlockPos(0, 100, 0));
        // Inspect the previous run before resetting fixtures: this exercises a real world save and reload.
        if (level.getBlockEntity(new BlockPos(0, 100, 0)) instanceof ControllerBlockEntity previous) {
            check(
                    previous.getDevelopmentLevel(DevelopmentAttribute.IMPORT_SPEED) == 1,
                    "purchased level survives actual server restart");
            ControllerBlockEntity carried = (ControllerBlockEntity) level.getBlockEntity(new BlockPos(12, 100, 0));
            check(
                    carried.getDevelopmentLevels().equals(ControllerData.migrateLegacyLevels(List.of(5, 1, 2, 3, 4, 5)))
                            && carried.getTerminalFilters().size() == 1,
                    "migrated/relocated controller survives actual restart with categories");
            MonitorBlockEntity persisted = (MonitorBlockEntity) level.getBlockEntity(new BlockPos(1, 100, 3));
            check(
                    persisted.getSettings().widgets().getFirst().label().equals("Железо")
                            && persisted.getSettings().widgets().getFirst().target() == 128,
                    "monitor widget and progress target survive actual server restart");
        }
        // Reset just the isolated fixture blocks, so the suite is repeatable after a restart.
        for (BlockPos position : BlockPos.betweenClosed(0, 100, 0, 20, 102, 3)) {
            level.getChunkAt(position);
            level.setBlock(position, Blocks.AIR.defaultBlockState(), 2);
        }
        ServerLevel resetNether = server.getLevel(Level.NETHER);
        for (BlockPos position : BlockPos.betweenClosed(2, 100, 0, 3, 100, 0)) {
            resetNether.getChunkAt(position);
            resetNether.setBlock(position, Blocks.AIR.defaultBlockState(), 2);
        }
        ControllerBlockEntity controller =
                (ControllerBlockEntity) place(level, 0, 100, 0, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(level, 1, 100, 0, ModBlocks.CABLE.get().defaultBlockState());
        place(
                level,
                2,
                100,
                0,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST));
        Container barrel = (Container) place(level, 3, 100, 0, Blocks.BARREL.defaultBlockState());
        List<ItemStack> importCost = DevelopmentConfig.cost(DevelopmentAttribute.IMPORT_SPEED, 1);
        for (int index = 0; index < importCost.size(); index++) {
            barrel.setItem(index, importCost.get(index).copy());
        }
        controller.getEnergyStorage().setEnergyDirectly(50_000);
        controller.serverTick();
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        check(controller.getNetwork().isActive(), "fixture network active");
        check(
                controller.getDevelopmentLevels().equals(Collections.nCopies(DevelopmentAttribute.COUNT, 0)),
                "new controller starts undeveloped");
        // Verify Survival connected-block gating before attaching ImportBus/Crafter/ExportBus
        controller.purchaseDevelopment(DevelopmentAttribute.IMPORT_SPEED, 0);
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.IMPORT_SPEED) == 0 && !barrel.isEmpty(),
                "survival purchase is blocked when no matching device block is connected");
        place(
                level,
                1,
                100,
                1,
                ModBlocks.IMPORT_BUS.get().defaultBlockState().setValue(ImportBusBlock.FACING, Direction.SOUTH));
        place(level, 1, 101, 0, ModBlocks.CRAFTER.get().defaultBlockState());
        place(
                level,
                0,
                101,
                0,
                ModBlocks.EXPORT_BUS.get().defaultBlockState().setValue(ExportBusBlock.FACING, Direction.UP));
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        List<Integer> hubCounts = controller.getUpgradeDeviceHubCounts();
        check(
                hubCounts.get(UpgradeDeviceHub.IMPORT_BUS.ordinal()) == 1
                        && hubCounts.get(UpgradeDeviceHub.EXPORT_BUS.ordinal()) == 1
                        && hubCounts.get(UpgradeDeviceHub.STORAGE_BUS.ordinal()) == 1
                        && hubCounts.get(UpgradeDeviceHub.BUSES.ordinal()) == 3
                        && hubCounts.get(UpgradeDeviceHub.CRAFTER.ordinal()) == 1
                        && hubCounts.get(UpgradeDeviceHub.SYNTHESIZER.ordinal()) == 0,
                "network tracks exact connected device hub counts");
        controller.purchaseDevelopment(DevelopmentAttribute.IMPORT_SPEED, 0);
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.IMPORT_SPEED) == 1,
                "real server purchase increases chosen branch");
        check(barrel.isEmpty(), "real vanilla barrel payment consumes every configured ingredient");
        check(
                controller.getImportInterval() == 12 && controller.getImportStackSize() == 4,
                "buying import speed leaves import batch at its fresh baseline");
        check(
                controller.getCraftingInterval() == 40
                        && controller.getCraftingStackSize() == 4
                        && controller.getCraftingPatternSlots() == 9,
                "fresh crafting attributes start independently");
        for (DevelopmentAttribute attribute :
                List.of(
                        DevelopmentAttribute.CRAFTING_SPEED,
                        DevelopmentAttribute.PATTERN_CAPACITY,
                        DevelopmentAttribute.CRAFTING_BATCH)) {
            int beforeSlots = controller.getCraftingPatternSlots(),
                    beforeSpeed = controller.getCraftingInterval(),
                    beforeBatch = controller.getCraftingStackSize();
            List<ItemStack> craftingCost = DevelopmentConfig.cost(attribute, 1);
            for (int index = 0; index < craftingCost.size(); index++) {
                barrel.setItem(index, craftingCost.get(index).copy());
            }
            controller.purchaseDevelopment(attribute, 0);
            check(
                    controller.getDevelopmentLevel(attribute) == 1,
                    "server buys independent crafting attribute " + attribute);
            if (attribute != DevelopmentAttribute.CRAFTING_SPEED) {
                check(controller.getCraftingInterval() == beforeSpeed, "capacity/batch purchase never speeds crafting");
            }
            if (attribute != DevelopmentAttribute.PATTERN_CAPACITY) {
                check(controller.getCraftingPatternSlots() == beforeSlots, "speed/batch purchase never unlocks slots");
            }
            if (attribute != DevelopmentAttribute.CRAFTING_BATCH) {
                check(controller.getCraftingStackSize() == beforeBatch, "speed/capacity purchase never enlarges batch");
            }
        }
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.ENERGY_CAPACITY) == 0
                        && controller.getDevelopmentLevel(DevelopmentAttribute.EXPORT_SPEED) == 0,
                "other levels independent");
        barrel.setItem(0, new ItemStack(Items.IRON_BLOCK, 1));
        controller.purchaseDevelopment(DevelopmentAttribute.EXPORT_SPEED, 0);
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.EXPORT_SPEED) == 0,
                "shortage does not grant an upgrade");
        check(barrel.getItem(0).getCount() == 1, "shortage rolls back first ingredient in real vanilla wrapper");
        controller.purchaseDevelopment(DevelopmentAttribute.IMPORT_SPEED, 0);
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.IMPORT_SPEED) == 1
                        && barrel.getItem(0).getCount() == 1,
                "stale purchase cannot advance or spend");

        ControllerBlockEntity legacy =
                (ControllerBlockEntity) place(level, 8, 100, 0, ModBlocks.CONTROLLER.get().defaultBlockState());
        CompoundTag old = new CompoundTag();
        old.putInt("Energy", 1_000_000);
        List<net.minecraft.world.item.Item> tiers =
                List.of(
                        ModItems.UPGRADE_END.get(),
                        ModItems.UPGRADE_IRON.get(),
                        ModItems.UPGRADE_GOLD.get(),
                        ModItems.UPGRADE_DIAMOND.get(),
                        ModItems.UPGRADE_NETHERITE.get(),
                        ModItems.UPGRADE_END.get());
        for (int i = 0; i < 6; i++) {
            old.put(
                    "Upgrade_" + i,
                    ItemStack.CODEC
                            .encodeStart(
                                    RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()),
                                    new ItemStack(tiers.get(i)))
                            .getOrThrow());
        }
        legacy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), old));
        check(
                legacy.getDevelopmentLevels().equals(ControllerData.migrateLegacyLevels(List.of(5, 1, 2, 3, 4, 5))),
                "actual legacy block data migrates six slots to eighteen independent attributes");
        check(
                legacy.getStorageDrawerCapacity() == 2_097_152
                        && legacy.getEnergyStorage().getMaxEnergyStored() == 1_050_000,
                "old maximum capabilities survive");
        TerminalFilter filter =
                new TerminalFilter(
                        UUID.randomUUID().toString(),
                        "Только доски",
                        "minecraft:oak_planks",
                        0,
                        List.of(new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "minecraft:planks", false)));
        legacySevenBranchChecks(level, filter);
        check(filter.validateForServer().isEmpty(), "explicit tag exists in loaded server registries");
        check(
                filter.matches(new ItemStack(Items.OAK_PLANKS))
                        && !filter.matches(new ItemStack(Items.OAK_LOG))
                        && !filter.matches(new ItemStack(Items.COBBLESTONE)),
                "explicit tag rejects other shared-tag building blocks");
        legacy.setTerminalFilters(List.of(filter));
        List<ItemStack> drops = Block.getDrops(legacy.getBlockState(), level, legacy.getBlockPos(), legacy);
        check(drops.size() == 1, "normal controller loot creates one item");
        ControllerData carried = drops.getFirst().get(ModDataComponents.CONTROLLER_DATA.get());
        check(
                carried != null
                        && carried.levels().equals(legacy.getDevelopmentLevels())
                        && carried.filters().equals(List.of(filter)),
                "loot copies real development component and filters");
        ControllerBlockEntity moved =
                (ControllerBlockEntity) place(level, 12, 100, 0, ModBlocks.CONTROLLER.get().defaultBlockState());
        moved.applyComponentsFromItemStack(drops.getFirst());
        check(
                moved.getDevelopmentLevels().equals(legacy.getDevelopmentLevels())
                        && moved.getTerminalFilters().equals(List.of(filter)),
                "placement component restores progression and categories");
        check(moved.getEnergyStorage().getEnergyStored() == 1_000_000, "carried energy survives placement");
        var saved = moved.saveCustomOnly(level.registryAccess());
        ControllerBlockEntity reloaded = new ControllerBlockEntity(moved.getBlockPos(), moved.getBlockState());
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                reloaded.getDevelopmentLevels().equals(moved.getDevelopmentLevels())
                        && reloaded.getTerminalFilters().equals(moved.getTerminalFilters()),
                "actual ValueInput/ValueOutput save round trip");
        NetworkGraph.rebuildNetwork(level, moved.getBlockPos(), moved.getNetwork());
        check(
                moved.getDevelopmentLevels().equals(legacy.getDevelopmentLevels()),
                "graph rebuild never resets development");

        place(level, 0, 100, 1, ModBlocks.CABLE.get().defaultBlockState());
        place(level, 0, 100, 2, ModBlocks.CABLE.get().defaultBlockState());
        place(level, 0, 100, 3, ModBlocks.CABLE.get().defaultBlockState());
        for (int x = 1; x <= 2; x++) {
            for (int y = 100; y <= 101; y++) {
                place(
                        level,
                        x,
                        y,
                        3,
                        MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.SOUTH));
            }
        }
        MonitorBlockEntity first = (MonitorBlockEntity) level.getBlockEntity(new BlockPos(1, 100, 3));
        first.serverTick();
        MonitorBlockEntity anchor = first.resolveAnchor();
        anchor.serverTick();
        check(
                anchor.isRectangular() && anchor.getPanelWidth() == 2 && anchor.getPanelHeight() == 2,
                "real 2x2 monitors form one rectangle");
        check(anchor.getBlockPos().equals(new BlockPos(1, 101, 3)), "monitor renderer anchor is upper left");
        MonitorSettings custom =
                new MonitorSettings(
                        List.of(
                                new MonitorSettings.Widget(
                                        MonitorSettings.ITEM,
                                        MonitorSettings.BAR,
                                        "minecraft:iron_block",
                                        "Железо",
                                        128)),
                        175);
        check(
                anchor.updateSettings(custom, anchor.getSettingsRevision()),
                "server GUI update accepts current revision");
        check(
                !anchor.updateSettings(MonitorSettings.preset(0), anchor.getSettingsRevision() - 1),
                "stale monitor edit rejected");
        for (int x = 1; x <= 2; x++) {
            place(
                    level,
                    x,
                    102,
                    3,
                    MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.SOUTH));
        }
        MonitorBlockEntity top = (MonitorBlockEntity) level.getBlockEntity(new BlockPos(1, 102, 3));
        top.serverTick();
        top = top.resolveAnchor();
        check(
                top.getPanelWidth() == 2 && top.getPanelHeight() == 3 && top.getSettings().equals(custom),
                "expanding upward changes anchor but preserves widgets");
        for (int x = 1; x <= 2; x++) {
            for (int y = 101; y <= 102; y++) {
                level.setBlock(new BlockPos(x, y, 3), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        first.serverTick();
        anchor = first.resolveAnchor();
        check(
                anchor.getPanelWidth() == 2 && anchor.getPanelHeight() == 1 && anchor.getSettings().equals(custom),
                "removing former anchors preserves remaining panel settings");
        MonitorBlockEntity restoredMonitor = new MonitorBlockEntity(anchor.getBlockPos(), anchor.getBlockState());
        restoredMonitor.loadWithComponents(
                TagValueInput.create(
                        ProblemReporter.DISCARDING,
                        level.registryAccess(),
                        anchor.saveCustomOnly(level.registryAccess())));
        check(restoredMonitor.getSettings().equals(custom), "monitor save/load preserves widgets and targets");
        check(
                restoredMonitor.getSettings().scalePercent() == 175,
                "monitor scale survives block save/load and anchor changes");

        InterfaceBlockEntity buffer =
                (InterfaceBlockEntity) place(level, 1, 100, 1, ModBlocks.INTERFACE.get().defaultBlockState());
        buffer.getFilterInventory().setItem(0, new ItemStack(Items.IRON_BLOCK, 3));
        buffer.getBufferInventory().setItem(0, new ItemStack(Items.IRON_BLOCK, 3));
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        ResourceNetwork network = controller.getNetwork();
        var ironId = net.minecraft.resources.Identifier.withDefaultNamespace("iron_block");
        check(network.getMonitorItemCount(ironId) == 4, "monitor count includes actual interface buffers");
        ServerLevel nether = server.getLevel(Level.NETHER);
        place(
                nether,
                2,
                100,
                0,
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST));
        Container netherBarrel = (Container) place(nether, 3, 100, 0, Blocks.BARREL.defaultBlockState());
        netherBarrel.setItem(0, new ItemStack(Items.IRON_BLOCK, 5));
        network.addNode((INetworkNode) nether.getBlockEntity(new BlockPos(2, 100, 0)));
        check(
                network.getMonitorItemCount(ironId) == 9,
                "same coordinates in different worlds do not collapse monitor counts");
        check(
                network.getUpgradeResourceCount(new ItemStack(Items.IRON_BLOCK)) == 9,
                "purchase availability matches complete network stock");
        // The same transaction spans vanilla inventories in two dimensions and the interface buffer.
        check(
                network.consumeUpgradeCost(List.of(new ItemStack(Items.IRON_BLOCK, 9)), true),
                "simulate real cross-world/buffer transaction");
        check(
                barrel.getItem(0).getCount() == 1
                        && netherBarrel.getItem(0).getCount() == 5
                        && buffer.getBufferInventory().getItem(0).getCount() == 3,
                "simulation preserves every real backend");
        check(
                network.consumeUpgradeCost(List.of(new ItemStack(Items.IRON_BLOCK, 9)), false),
                "commit real cross-world/buffer transaction");
        check(
                network.getMonitorItemCount(ironId) == 0
                        && barrel.getItem(0).isEmpty()
                        && netherBarrel.getItem(0).isEmpty()
                        && buffer.getBufferInventory().getItem(0).isEmpty(),
                "exact committed payment empties all real backends once");
        patternAndDrawerChecks(level, controller, moved);
        liveEnergyChecks(level);
        checks += DeviceAttributeChecks.run(level);
        checks += UnifiedTerminalChecks.run(level);
        checks += NativeStorageNetworkChecks.run(level);
        checks += MatterSynthesizerChecks.run(level);
        checks += AntimatterCondenserChecks.run(level);
        checks += BalanceCostChecks.run(level);
        checks += BulkStorageChecks.run(level);
        checks += WirelessBlockPickChecks.run(level);
        checks += TerminalDevelopmentChecks.run(level);
        checks += QuantumLinkChecks.run(level);
        checks += TerminalSettingsChecks.run(level);
        checks += ControllerCreativeChecks.run(level);
        checks += CreativeEnergySourceChecks.run(level);
        checks += PatternEditorChecks.run(level);
        checks += RelayChecks.run(level);
        checks += EntangledNetworkChecks.run(level);
        checks += ProcessingSequenceChecks.run(level);
        checks += MultiplayerAdversarialChecks.run(level);
        checks += WirelessControllerChecks.run(level);
        checks += CentralMachineDevelopmentChecks.run(level);
        checks += GatewayChecks.run(level);
        checks += FilterSystemChecks.run(level);
        checks += FluidStorageChecks.run(level);
        checks += GasStorageChecks.run(level);
        checks += EnergyAndXpStorageChecks.run(level);
        checks += EssenceStorageChecks.run(level);
        checks += MonitorAndTerminalResourceChecks.run(level);
        checks += NetworkAnchorChecks.run(level);
        checks += CrafterEnergyTransferChecks.run(level);
        checks += LogisticPipeChecks.run(level);
        checks += UniversalBusGatewayChecks.run(level);
        checks += StockKeeperChecks.run(level);
        checks += FluidGasAutocraftChecks.run(level);
        checks += SchematicProjectorChecks.run(level);
        checks += NetworkTopologyChecks.run(level);
        checks += TouchCommandCenterChecks.run(level);
        checks += QuantumDeconstructorChecks.run(level);
        checks += SpawnControlChecks.run(level);
        checks += QuantumCapsuleChecks.run(level);
        checks += TeleportChecks.run(level);
        checks += PotionDiffuserChecks.run(level);
        checks += AutomationChecks.run(level);
        checks += SpatialQuarryChecks.run(level);
        checks += JeiCompatChecks.run(level);
    }

    private void legacySevenBranchChecks(ServerLevel level, TerminalFilter filter) {
        var registryOps = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        CompoundTag oldData = new CompoundTag();
        ListTag oldLevels = new ListTag();
        List<Integer> branches = List.of(5, 4, 3, 2, 1, 4, 5);
        branches.forEach(branchLevel -> oldLevels.add(IntTag.valueOf(branchLevel)));
        oldData.put("levels", oldLevels);
        oldData.put("filters", TerminalFilter.LIST_CODEC.encodeStart(registryOps, List.of(filter)).getOrThrow());
        oldData.putInt("energy", 1_000_000);
        CompoundTag blockTag = new CompoundTag();
        blockTag.put("ControllerDevelopment", oldData);
        ControllerBlockEntity legacy =
                (ControllerBlockEntity) place(level, 10, 100, 0, ModBlocks.CONTROLLER.get().defaultBlockState());
        legacy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), blockTag));
        check(
                legacy.getDevelopmentLevels().equals(ControllerData.migrateBranchLevels(branches)),
                "seven-branch block NBT expands into independent attributes");
        check(
                legacy.getCraftingPatternSlots() == 27 && legacy.getInterfaceBatchSize() == 64,
                "old seven-branch controller retains former 27/64 baseline");
        check(
                legacy.getEnergyStorage().getEnergyStored() == 1_000_000
                        && legacy.getTerminalFilters().equals(List.of(filter)),
                "old seven-branch NBT preserves energy and filters");
        // Decode a real ItemStack component encoded by the preceding release.
        CompoundTag itemTag = new CompoundTag();
        itemTag.putString("id", "simple_resource_network:controller");
        itemTag.putInt("count", 1);
        CompoundTag components = new CompoundTag();
        components.put("simple_resource_network:controller_data", oldData.copy());
        itemTag.put("components", components);
        ItemStack item = ItemStack.CODEC.parse(registryOps, itemTag).getOrThrow();
        ControllerBlockEntity restored = new ControllerBlockEntity(legacy.getBlockPos(), legacy.getBlockState());
        restored.applyComponentsFromItemStack(item);
        check(
                restored.getDevelopmentLevels().equals(legacy.getDevelopmentLevels())
                        && restored.getTerminalFilters().equals(List.of(filter)),
                "old item component migrates through actual registry-aware ItemStack codec");
        check(
                restored.getCraftingPatternSlots() == 27
                        && restored.getInterfaceBatchSize() == 64
                        && restored.getEnergyStorage().getEnergyStored() == 1_000_000,
                "migrated item restores all previous capacity and energy");
    }

    private void liveEnergyChecks(ServerLevel level) {
        for (BlockPos position : BlockPos.betweenClosed(24, 100, 0, 30, 100, 0)) {
            level.getChunkAt(position);
            level.setBlock(position, Blocks.AIR.defaultBlockState(), 2);
        }
        ControllerBlockEntity controller =
                (ControllerBlockEntity) place(level, 24, 100, 0, ModBlocks.CONTROLLER.get().defaultBlockState());
        for (int x = 25; x <= 28; x++) {
            place(level, x, 100, 0, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        }
        place(level, 29, 100, 0, ModBlocks.CABLE.get().defaultBlockState());
        place(level, 30, 100, 0, ModBlocks.INTERFACE.get().defaultBlockState());
        List<Integer> levels = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        levels.set(DevelopmentAttribute.DRAWER_EFFICIENCY.ordinal(), 5);
        levels.set(DevelopmentAttribute.ENERGY_EFFICIENCY.ordinal(), 5);
        ItemStack configured = new ItemStack(ModItems.CONTROLLER.get());
        configured.set(ModDataComponents.CONTROLLER_DATA.get(), new ControllerData(levels, List.of(), 50_000));
        controller.applyComponentsFromItemStack(configured);
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        check(
                controller.getNetwork().getFunctionalNodeCount() == 5,
                "actual graph counts four drawers and interface, excluding cable and the controller root");
        check(
                controller.getNetwork().getFunctionalEnergyDrain() == 4.0,
                "live network applies drawer discount only to four drawer nodes");
        int energyBeforeTick = controller.getEnergyStorage().getEnergyStored();
        controller.serverTick();
        check(
                controller.getLastDrain() == 3
                        && energyBeforeTick - controller.getEnergyStorage().getEnergyStored() == 3,
                "server tick applies global saving to aggregate upkeep and consumes exact FE");
        levels.set(DevelopmentAttribute.DRAWER_EFFICIENCY.ordinal(), 1);
        levels.set(DevelopmentAttribute.ENERGY_EFFICIENCY.ordinal(), 0);
        configured.set(ModDataComponents.CONTROLLER_DATA.get(), new ControllerData(levels, List.of(), 50_000));
        controller.applyComponentsFromItemStack(configured);
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        check(
                Math.abs(controller.getNetwork().getFunctionalEnergyDrain() - 8.8) < 0.0001,
                "small drawer savings are aggregated before final rounding");
        energyBeforeTick = controller.getEnergyStorage().getEnergyStored();
        controller.serverTick();
        check(
                controller.getLastDrain() == 9
                        && energyBeforeTick - controller.getEnergyStorage().getEnergyStored() == 9,
                "live server receives aggregate one-FE saving from low drawer efficiency");
    }

    private void patternAndDrawerChecks(
            ServerLevel level, ControllerBlockEntity controller, ControllerBlockEntity developed) {
        ItemStack pattern = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(
                pattern, new PatternData(List.of(new ItemStack(Items.OAK_LOG)), new ItemStack(Items.OAK_PLANKS, 4)));
        ItemStack icon = PatternPresentation.icon(pattern);
        check(icon.is(Items.OAK_PLANKS) && icon.getCount() == 4, "encoded pattern renders its recipe output count");
        icon.setCount(64);
        check(
                pattern.is(ModItems.CRAFTING_PATTERN.get())
                        && pattern.getCount() == 1
                        && CraftingPatternItem.getPatternData(pattern).output().getCount() == 4
                        && CraftingPatternItem.getPatternData(pattern).inputs().getFirst().getCount() == 1,
                "display icon cannot mutate physical pattern or recipe");
        check(
                PatternPresentation.tooltip(pattern).size() >= 6,
                "pattern tooltip contains recipe details for local and referenced views");

        PatternStorageBlockEntity vault =
                (PatternStorageBlockEntity)
                        place(level, 16, 100, 0, ModBlocks.PATTERN_STORAGE.get().defaultBlockState());
        vault.getInventory().setStackInSlot(107, pattern.copy());
        var player = FakePlayerFactory.getMinecraft(level);
        PatternStorageMenu menu = new PatternStorageMenu(41, player.getInventory(), vault);
        check(
                menu.getPageCount() == 1 && menu.getCurrentPage() == 0,
                "sparse real vault does not expose empty second page");
        check(
                menu.slots.get(107).x == 8 && menu.slots.get(107).y == 18,
                "legacy sparse backing slot is visible without moving actual pattern");
        check(
                vault.getInventory().getStackInSlot(107).is(ModItems.CRAFTING_PATTERN.get())
                        && vault.getInventory().getStackInSlot(0).isEmpty(),
                "pagination only rearranges display coordinates");
        for (int i = 0; i < 53; i++) {
            vault.getInventory().setStackInSlot(i, pattern.copy());
        }
        check(menu.getPageCount() == 2, "full real first page offers next page for insertion");
        menu.setPage(1);
        check(
                menu.getCurrentPage() == 1 && menu.slots.get(53).x == 8,
                "second page contains a real empty inventory slot for new pattern");
        vault.getInventory().setStackInSlot(0, ItemStack.EMPTY);
        check(
                menu.getPageCount() == 1 && menu.getCurrentPage() == 0,
                "removing a pattern collapses and clamps the active page");
        check(
                menu.slots.get(107).getItem().is(ModItems.CRAFTING_PATTERN.get()),
                "switching/collapsing pages never replaces a pattern with its icon");

        StorageDrawerBlockEntity drawer =
                (StorageDrawerBlockEntity) place(level, 18, 100, 0, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        drawer.setNetwork(controller.getNetwork());
        ItemResource logs = ItemResource.of(new ItemStack(Items.OAK_LOG));
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    drawer.getItemHandler().insert(0, logs, 100, transaction) == 100,
                    "transaction inserts into real drawer");
            transaction.commit();
        }
        check(
                drawer.getStoredCount() == 100
                        && drawer.getUpdateTag(level.registryAccess()).getIntOr("StoredCount", -1) == 100,
                "drawer count is present in client snapshot after commit");
        try (Transaction transaction = Transaction.openRoot()) {
            drawer.getItemHandler().extract(0, logs, 40, transaction);
        }
        check(drawer.getStoredCount() == 100, "simulated extraction does not alter drawer label count");
        try (Transaction transaction = Transaction.openRoot()) {
            drawer.getItemHandler().extract(0, logs, 40, transaction);
            transaction.commit();
        }
        check(
                drawer.getStoredCount() == 60
                        && drawer.getUpdateTag(level.registryAccess()).getIntOr("StoredCount", -1) == 60,
                "committed extraction updates client label data");
        developed.getNetwork().setActive(true);
        drawer.setNetwork(developed.getNetwork());
        check(
                drawer.getUpdateTag(level.registryAccess()).getIntOr("DisplayCapacity", -1) == 2_097_152,
                "drawer snapshot carries developed network capacity");
        drawer.setNetwork(null);
        check(
                drawer.getUpdateTag(level.registryAccess()).getIntOr("DisplayCapacity", -1) == 2_048,
                "unlinked drawer snapshot carries base capacity");

        PatternTerminalBlockEntity encoder =
                (PatternTerminalBlockEntity)
                        place(level, 19, 100, 0, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState());
        player.setPos(19.5, 100, 1.5);
        encoder.setInputPattern(new ItemStack(ModItems.BLANK_PATTERN.get(), 2));
        encoder.setGhostSlot(0, new ItemStack(Items.OAK_LOG));
        PatternTerminalMenu editor = new PatternTerminalMenu(42, player.getInventory(), encoder);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setHealth(player.getMaxHealth());
        player.containerMenu = editor;
        check(editor.clickMenuButton(player, 0), "server encodes a valid crafting-table recipe from new editor");
        check(
                encoder.getInputPattern().getCount() == 1
                        && encoder.getOutputPattern().is(ModItems.CRAFTING_PATTERN.get())
                        && CraftingPatternItem.getPatternData(encoder.getOutputPattern()).output().is(Items.OAK_PLANKS),
                "encoding consumes exactly one blank card and creates a recipe card");
        check(encoder.getGhostSlot(0).getCount() == 1, "encoding does not consume the ingredient sample");
        encoder.setOutputPattern(ItemStack.EMPTY);
        encoder.clearGrid();
        editor.broadcastChanges();
        check(
                !editor.clickMenuButton(player, 0) && encoder.getInputPattern().getCount() == 1,
                "invalid recipe cannot spend the blank card");
        encoder.setProcessingMode(true);
        encoder.setGhostSlot(80, new ItemStack(Items.COAL, 32));
        editor.broadcastChanges();
        editor.clicked(80, 0, ContainerInput.THROW, player);
        check(encoder.getGhostSlot(80).isEmpty(), "Q clears a processing ghost cell without touching real items");
        player.containerMenu = player.inventoryMenu;
    }
}
