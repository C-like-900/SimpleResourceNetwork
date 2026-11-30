package io.github.c_like_900.srndemo;

import com.mojang.math.Transformation;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserData;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ExportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.ImportBusBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayFeature;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlock;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorConfig;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerData;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.NetworkLinkData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlock;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorFeature;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorSettings;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageData;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.QuantumRule;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalData;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalFeature;
import io.github.c_like_900.simpleresourcenetwork.terminal.TerminalUpgrade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Offline-copy-only exhibition builder. It never modifies players or writes beyond the two old exhibit bounds. */
public final class EndgameShowcaseBuilder {
    public static final BlockPos CONTROLLER = new BlockPos(38, -55, 25);
    public static final String ENTITY_TAG = "srn_endgame";
    private static final int FLOOR = -56;
    private static final int DECK = -55;
    private static final int GANTRY = -51;
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    private static final BlockPos RESOURCE_HUB = new BlockPos(56, -54, 31);
    private static final BlockPos ORANGE_HUB = new BlockPos(22, -54, 44);
    private static final BlockPos GREEN_HUB = new BlockPos(44, -54, 44);
    private static final BlockPos NETHER_RELAY = new BlockPos(20, 201, 20);
    private static final BlockPos PASSTHROUGH_CONDENSER = new BlockPos(40, -53, 52);
    private static final List<BlockPos> RECOVERY_CHESTS = new ArrayList<>();

    private record Attachment(ServerLevel level, BlockPos pos) {}

    private static final List<Attachment> ATTACHMENTS = new ArrayList<>();

    private EndgameShowcaseBuilder() {}

    /** Call on the server thread of a disposable world copy with the legacy datapack disabled. */
    /**
     * Adds new feature stands and updated terminal filter examples to an existing exhibition world non-destructively.
     */
    private static ControllerBlockEntity findLiveController(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(16, -60, 16), new BlockPos(60, -45, 60))) {
            if (level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                return controller;
            }
        }
        throw new IllegalStateException(
                "No ControllerBlockEntity found in exhibition bounds (16..60, -60..-45, 16..60)");
    }

    /**
     * Adds new feature stands and updated terminal filter examples to an existing exhibition world non-destructively.
     */
    public static String patchShowcase(MinecraftServer server) throws IOException {
        requireServerThread(server);
        ServerLevel level = server.overworld();
        loadBounds(level, 16, 60, 16, 60);
        ATTACHMENTS.clear();

        ControllerBlockEntity controller = findLiveController(level);
        BlockPos controllerPos = controller.getBlockPos();
        // Merge updated example filters preserving any user-created filters on the controller.
        List<TerminalFilter> mergedFilters = new ArrayList<>(controller.getTerminalFilters());
        for (TerminalFilter preset : sharedFilters()) {
            boolean exists = mergedFilters.stream().anyMatch(existing -> existing.id().equals(preset.id()));
            if (!exists) {
                mergedFilters.add(preset);
            } else if (preset.expression().isPresent()) {
                mergedFilters.replaceAll(existing -> existing.id().equals(preset.id()) ? preset : existing);
            }
        }
        // Preserve player development levels while upgrading GATEWAY_EFFICIENCY to max.
        List<Integer> upgradedLevels = new ArrayList<>();
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int current = controller.getDevelopmentLevel(attribute);
            upgradedLevels.add(
                    attribute == DevelopmentAttribute.GATEWAY_EFFICIENCY
                            ? DevelopmentConfig.maxLevel(attribute)
                            : current);
        }
        CompoundTag ctrlTag = new CompoundTag();
        ctrlTag.put(
                "ControllerDevelopment",
                ControllerData.CODEC
                        .encodeStart(
                                RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()),
                                new ControllerData(upgradedLevels, mergedFilters, controller.getFilterRevision() + 1))
                        .getOrThrow());
        controller.loadWithComponents(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), ctrlTag));

        // Ensure cable gantry segment at X=58 spans Z=25..28
        line(level, new BlockPos(58, GANTRY, 24), new BlockPos(58, GANTRY, 30), ModBlocks.CABLE.get());

        // Clear only the compact gateway exhibit slots (X=55..56, Z=25..28) and add both gateway modes + hoppers
        BlockPos extractGw = new BlockPos(55, DECK + 1, 25);
        put(
                level,
                extractGw,
                GatewayFeature.BLOCK.get().defaultBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT));
        connect(level, extractGw);
        BlockPos extractHopperPos = new BlockPos(55, DECK, 25);
        put(level, extractHopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        Container extractHopper = entity(level, extractHopperPos, HopperBlockEntity.class);
        for (int slot = 0; slot < 5; slot++) {
            extractHopper.setItem(slot, new ItemStack(Items.COBBLESTONE, 1));
        }
        ItemStack[] extractBarrelContents = new ItemStack[27];
        extractBarrelContents[0] = new ItemStack(Items.COBBLESTONE, 1);
        for (int slot = 1; slot < 27; slot++) {
            extractBarrelContents[slot] = new ItemStack(Items.PAPER, 1);
        }
        barrel(level, new BlockPos(56, DECK, 25), extractBarrelContents);

        BlockPos insertGw = new BlockPos(55, DECK, 28);
        put(
                level,
                insertGw,
                GatewayFeature.BLOCK.get().defaultBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.INSERT));
        connect(level, insertGw);
        put(
                level,
                new BlockPos(56, DECK, 28),
                Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        barrel(level, new BlockPos(56, DECK + 1, 28), new ItemStack(Items.COBBLESTONE, 32));
        billboard(level, 55.5, -52.0, 26.8, 90, 1.0, "Сетевой шлюз (ПКМ: режим)\nВыдача (вниз) | Приём (сбоку)");

        controller.getEnergyStorage().setEnergyDirectly(controller.getEnergyStorage().getMaxEnergyStored());
        NetworkGraph.rebuildNetwork(level, controllerPos, controller.getNetwork());
        controller.serverTick();
        for (Attachment attachment : ATTACHMENTS) {
            BlockState state = attachment.level().getBlockState(attachment.pos());
            attachment.level().updateNeighborsAt(attachment.pos(), state.getBlock());
        }
        String summary =
                "Patched endgame showcase with Network Gateway stands (X=55..56, Z=25..28) and updated filters.\n";
        Files.writeString(reportPath(server, "srn-endgame-patch.txt"), summary, StandardCharsets.UTF_8);
        return summary;
    }

    /** Verifies non-destructively patched Network Gateway stands and updated filters after real ticks. */
    public static String verifyPatch(MinecraftServer server) throws IOException {
        requireServerThread(server);
        ServerLevel level = server.overworld();
        loadBounds(level, 16, 60, 16, 60);
        StringBuilder report = new StringBuilder("# SRN live patch verification\n");
        List<String> failures = new ArrayList<>();
        ControllerBlockEntity controller = findLiveController(level);
        check(
                report,
                failures,
                "gateway efficiency upgraded to max",
                controller.getDevelopmentLevel(DevelopmentAttribute.GATEWAY_EFFICIENCY)
                        == DevelopmentConfig.maxLevel(DevelopmentAttribute.GATEWAY_EFFICIENCY));
        NetworkGatewayBlockEntity extractGateway =
                entity(level, new BlockPos(55, DECK + 1, 25), NetworkGatewayBlockEntity.class);
        NetworkGatewayBlockEntity insertGateway =
                entity(level, new BlockPos(55, DECK, 28), NetworkGatewayBlockEntity.class);
        Container extractBarrel = (Container) level.getBlockEntity(new BlockPos(56, DECK, 25));
        Container insertBarrel = (Container) level.getBlockEntity(new BlockPos(56, DECK + 1, 28));
        check(
                report,
                failures,
                "gateway extract pulled cobblestone into barrel",
                extractGateway.getMode() == GatewayMode.EXTRACT && extractBarrel.getItem(0).getCount() > 1);
        check(
                report,
                failures,
                "gateway insert drained cobblestone barrel into network",
                insertGateway.getMode() == GatewayMode.INSERT && insertBarrel.getItem(0).getCount() < 32);
        check(
                report,
                failures,
                "controller persisted updated semantic and negated-group filters",
                controller.getTerminalFilters().stream()
                        .anyMatch(f -> f.expression().isPresent() && f.name().equals("Без угля и алмазов")));
        Path path = reportPath(server, "srn-endgame-verification.txt");
        Files.writeString(path, report, StandardCharsets.UTF_8);
        if (!failures.isEmpty()) {
            throw new IllegalStateException("Patch verification failed: " + failures + "; report: " + path);
        }
        return report.toString();
    }

    public static String build(MinecraftServer server) throws IOException {
        requireServerThread(server);
        ServerLevel level = server.overworld();
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether == null) {
            throw new IllegalStateException("The existing Nether is required");
        }
        if (Files.exists(reportPath(server, "srn-endgame-built.txt"))) {
            throw new IllegalStateException(
                    "Already rebuilt: use the original copy to rebuild again without duplication");
        }
        loadBounds(level, 16, 60, 16, 60);
        loadBounds(nether, 16, 24, 16, 24);
        List<ItemStack> recovered = new ArrayList<>();
        StringBuilder archive = new StringBuilder("# Original showcase block entities; prior to any removal\n");
        archive(level, new BlockPos(16, -57, 16), new BlockPos(60, -51, 60), recovered, archive);
        archive(nether, new BlockPos(16, 200, 16), new BlockPos(24, 203, 24), recovered, archive);
        if (recovered.size() > 18 * 27) {
            throw new IllegalStateException("Recovery bank too small; nothing has been removed");
        }
        Files.writeString(reportPath(server, "srn-endgame-original-blocks.snbt"), archive, StandardCharsets.UTF_8);
        removeOwnedDisplays(level);
        removeOwnedDisplays(nether);
        clear(level, new BlockPos(16, -57, 16), new BlockPos(60, -51, 60));
        clear(nether, new BlockPos(16, 200, 16), new BlockPos(24, 203, 24));
        ATTACHMENTS.clear();
        RECOVERY_CHESTS.clear();
        foundation(level);
        gantries(level);
        controlCourt(level);
        storageGallery(level);
        logisticsGallery(level);
        craftingGallery(level);
        greenWorkshop(level);
        matterLaboratory(level);
        remoteStations(level, nether);
        recoveryBank(level, recovered);
        wayfinding(level);
        // Cables are visible above the deck; network membership is derived from physical
        // connections.
        NetworkGraph.findControllerAndRebuild(level, CONTROLLER);
        var controller = entity(level, CONTROLLER, ControllerBlockEntity.class);
        controller.getEnergyStorage().setEnergyDirectly(controller.getEnergyStorage().getMaxEnergyStored());
        NetworkGraph.rebuildNetwork(level, CONTROLLER, controller.getNetwork());
        controller.serverTick();
        for (Attachment attachment : ATTACHMENTS) {
            BlockState state = attachment.level().getBlockState(attachment.pos());
            attachment.level().updateNeighborsAt(attachment.pos(), state.getBlock());
        }
        String result =
                "Endgame showcase built in the old bounds.\n"
                        + "Controller: "
                        + CONTROLLER.toShortString()
                        + "\n"
                        + "Preserved original block entities as packed items: "
                        + recovered.size()
                        + "\n"
                        + "Recovery barrels: X20..54 step2, Y-55, Z59.\n"
                        + "All resource cables are Y-51 or visible vertical/side drops; none"
                        + " beneath floorY-56.\n"
                        + "No player position, mode, inventory, or ability was changed.\n"
                        + "Call startDemonstrations(server) after 120 normal ticks; verify after at"
                        + " least 900 ticks.\n";
        Files.writeString(reportPath(server, "srn-endgame-built.txt"), result, StandardCharsets.UTF_8);
        return result;
    }

    private static void requireServerThread(MinecraftServer server) {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Builder must execute on the Minecraft server thread");
        }
    }

    private static Path reportPath(MinecraftServer server, String name) {
        return server.getWorldPath(LevelResource.ROOT).resolve(name);
    }

    private static void loadBounds(ServerLevel level, int x1, int x2, int z1, int z2) {
        for (int x = x1 >> 4; x <= x2 >> 4; x++) {
            for (int z = z1 >> 4; z <= z2 >> 4; z++) {
                level.getChunk(x, z);
            }
        }
    }

    private static void archive(
            ServerLevel level, BlockPos low, BlockPos high, List<ItemStack> items, StringBuilder report) {
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            BlockEntity original = level.getBlockEntity(pos);
            if (original == null) {
                continue;
            }
            CompoundTag saved = original.saveCustomOnly(level.registryAccess());
            report.append(level.dimension().identifier())
                    .append(' ')
                    .append(pos.toShortString())
                    .append(' ')
                    .append(level.getBlockState(pos))
                    .append(' ')
                    .append(saved)
                    .append('\n');
            ItemStack packed = new ItemStack(level.getBlockState(pos).getBlock().asItem());
            if (packed.isEmpty()) {
                throw new IllegalStateException("Cannot preserve block entity at " + pos);
            }
            packed.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(original.getType(), saved));
            if (original instanceof ControllerBlockEntity controller) {
                packed.set(ModDataComponents.CONTROLLER_DATA.get(), controller.getDevelopmentData());
            } else if (original instanceof BulkStorageBlockEntity bulk) {
                packed.set(BulkStorageFeature.DATA.get(), bulk.getStorageData());
            } else if (original instanceof MatterSynthesizerBlockEntity synthesizer) {
                packed.set(GeneratorFeature.DATA.get(), synthesizer.getSynthesizerData());
            } else if (original instanceof AntimatterCondenserBlockEntity condenser) {
                packed.set(AntimatterFeature.DATA.get(), condenser.getCondenserData());
            } else if (original instanceof WirelessTransceiverBlockEntity relay) {
                packed.set(RelayFeature.LEVEL.get(), relay.getUpgradeLevel());
            }
            packed.set(DataComponents.CUSTOM_NAME, Component.literal("Архив " + pos.toShortString()));
            items.add(packed);
        }
    }

    private static void removeOwnedDisplays(ServerLevel level) {
        List<Entity> owned = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity.entityTags().contains("srn_showcase") || entity.entityTags().contains(ENTITY_TAG)) {
                owned.add(entity);
            }
        }
        owned.forEach(Entity::discard);
    }

    private static void clear(ServerLevel level, BlockPos low, BlockPos high) {
        // Removal effects would spill contents already owned by the packed recovery items.
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
        }
    }

    private static void foundation(ServerLevel level) {
        for (int x = 16; x <= 60; x++) {
            for (int z = 16; z <= 60; z++) {
                put(level, x, -57, z, Blocks.POLISHED_DEEPSLATE);
                boolean edge = x == 16 || x == 60 || z == 16 || z == 60;
                boolean aisle = x >= 34 && x <= 42 || z >= 35 && z <= 40;
                Block floor =
                        edge ? Blocks.POLISHED_DEEPSLATE : aisle ? Blocks.SMOOTH_QUARTZ : vanilla("gray_concrete");
                put(level, x, FLOOR, z, floor);
                if ((x % 8 == 0 && z % 8 == 0) || edge && (x + z) % 8 == 0) {
                    put(level, x, FLOOR, z, Blocks.SEA_LANTERN);
                }
            }
        }
        zoneBorder(level, 19, 33, 20, 33, vanilla("cyan_concrete"));
        zoneBorder(level, 43, 57, 20, 33, vanilla("yellow_concrete"));
        zoneBorder(level, 19, 33, 42, 56, vanilla("orange_concrete"));
        zoneBorder(level, 43, 57, 42, 56, vanilla("lime_concrete"));
        for (int x : new int[] {16, 60}) {
            for (int z = 16; z <= 60; z += 8) {
                for (int y = DECK; y <= GANTRY; y++) {
                    put(level, x, y, z, Blocks.POLISHED_DEEPSLATE_WALL);
                }
                put(level, x, GANTRY, z, Blocks.SEA_LANTERN);
            }
        }
    }

    private static void zoneBorder(ServerLevel level, int x1, int x2, int z1, int z2, Block color) {
        for (int x = x1; x <= x2; x++) {
            put(level, x, FLOOR, z1, color);
            put(level, x, FLOOR, z2, color);
        }
        for (int z = z1; z <= z2; z++) {
            put(level, x1, FLOOR, z, color);
            put(level, x2, FLOOR, z, color);
        }
    }

    private static void gantries(ServerLevel level) {
        line(level, new BlockPos(18, GANTRY, 18), new BlockPos(58, GANTRY, 18), ModBlocks.CABLE.get());
        line(level, new BlockPos(18, GANTRY, 18), new BlockPos(18, GANTRY, 58), ModBlocks.CABLE.get());
        line(level, new BlockPos(58, GANTRY, 18), new BlockPos(58, GANTRY, 58), ModBlocks.CABLE.get());
        line(level, new BlockPos(18, GANTRY, 58), new BlockPos(58, GANTRY, 58), ModBlocks.CABLE.get());
        line(level, new BlockPos(18, GANTRY, 34), new BlockPos(58, GANTRY, 34), ModBlocks.CABLE.get());
        line(level, new BlockPos(38, GANTRY, 18), new BlockPos(38, GANTRY, 58), ModBlocks.CABLE.get());
    }

    private static void controlCourt(ServerLevel level) {
        put(level, CONTROLLER, ModBlocks.CONTROLLER.get().defaultBlockState());
        ControllerBlockEntity controller = entity(level, CONTROLLER, ControllerBlockEntity.class);
        List<Integer> levels = Arrays.stream(DevelopmentAttribute.values()).map(DevelopmentConfig::maxLevel).toList();
        ControllerData developed = new ControllerData(levels, sharedFilters(), 0);
        CompoundTag tag = new CompoundTag();
        tag.put(
                "ControllerDevelopment",
                ControllerData.CODEC
                        .encodeStart(RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()), developed)
                        .getOrThrow());
        controller.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        connect(level, CONTROLLER);
        put(level, 38, DECK, 24, CreativeEnergyFeature.BLOCK.get());
        put(level, 36, DECK, 28, ModBlocks.GRID.get());
        put(level, 38, DECK, 28, ModBlocks.PATTERN_TERMINAL.get());
        put(level, 40, DECK, 28, ModBlocks.AUTOCRAFT_TERMINAL.get());
        connect(level, new BlockPos(36, DECK, 28));
        connect(level, new BlockPos(38, DECK, 28));
        connect(level, new BlockPos(40, DECK, 28));
        monitorPanel(level, 36, -54, 20, 5, 2, 0);
        billboard(
                level,
                38.5,
                -52.0,
                31.0,
                0,
                1.8,
                "ЦЕНТР УПРАВЛЕНИЯ\n" + DevelopmentAttribute.values().length + " параметров: максимум");
        billboard(level, 38.5, -53.5, 29.2, 0, 1.05, "Склад  |  Шаблоны  |  Задания");
    }

    private static void storageGallery(ServerLevel level) {
        // All banks have the blue capacity connection; only explicit buses expose their real
        // contents.
        Item[] stocked = {Items.IRON_INGOT, Items.OAK_LOG, Items.COBBLESTONE, Items.REDSTONE};
        for (int i = 0; i < stocked.length; i++) {
            BlockPos drawerPos = new BlockPos(21 + 3 * i, DECK, 23);
            put(level, drawerPos, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
            StorageDrawerBlockEntity drawer = entity(level, drawerPos, StorageDrawerBlockEntity.class);
            drawer.setStoredItem(ItemResource.of(stocked[i]), 12_000 + i * 1_000);
            drawer.setLocked(true);
            connect(level, drawerPos);
            storageBus(level, drawerPos.south(), Direction.NORTH, 200 - i);
        }
        BlockPos synthesized = new BlockPos(24, DECK, 26);
        put(level, synthesized, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        StorageDrawerBlockEntity diamondBuffer = entity(level, synthesized, StorageDrawerBlockEntity.class);
        diamondBuffer.setStoredItem(ItemResource.of(Items.DIAMOND), 0);
        diamondBuffer.setLocked(true);
        connect(level, synthesized);
        storageBus(level, synthesized.south(), Direction.NORTH, 500);
        BlockPos passive = new BlockPos(21, DECK, 29);
        put(level, passive, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        entity(level, passive, StorageDrawerBlockEntity.class).setStoredItem(ItemResource.of(Items.EMERALD), 777);
        connect(level, passive);
        BlockPos bulkPos = new BlockPos(26, DECK, 29);
        put(level, bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState());
        entity(level, bulkPos, BulkStorageBlockEntity.class)
                .restoreData(
                        new BulkStorageData(
                                List.of(
                                        new BulkStorageData.Cell(0, ItemResource.of(Items.DIAMOND), 512),
                                        new BulkStorageData.Cell(1, ItemResource.of(Items.GOLD_INGOT), 2_048),
                                        new BulkStorageData.Cell(2, ItemResource.of(Items.COAL), 2_048),
                                        new BulkStorageData.Cell(3, ItemResource.of(Items.SAND), 2_048),
                                        new BulkStorageData.Cell(4, ItemResource.of(Items.RAW_IRON), 1_024),
                                        new BulkStorageData.Cell(5, ItemResource.of(Items.OAK_PLANKS), 1_024),
                                        new BulkStorageData.Cell(6, ItemResource.of(Items.NETHERRACK), 2_048),
                                        new BulkStorageData.Cell(7, ItemResource.of(Items.ENDER_PEARL), 256),
                                        new BulkStorageData.Cell(8, ItemResource.of(ModItems.CABLE.get()), 256),
                                        new BulkStorageData.Cell(9, ItemResource.of(ModItems.STORAGE_BUS.get()), 32),
                                        new BulkStorageData.Cell(
                                                10, ItemResource.of(ModItems.BLANK_PATTERN.get()), 64))));
        connect(level, bulkPos);
        storageBus(level, bulkPos.south(), Direction.NORTH, 100);
        BlockPos passiveBulk = new BlockPos(31, DECK, 29);
        put(level, passiveBulk, BulkStorageFeature.BLOCK.get().defaultBlockState());
        entity(level, passiveBulk, BulkStorageBlockEntity.class)
                .restoreData(
                        new BulkStorageData(
                                List.of(new BulkStorageData.Cell(0, ItemResource.of(Items.LAPIS_LAZULI), 333))));
        connect(level, passiveBulk);
        barrel(level, new BlockPos(31, DECK, 26), new ItemStack(Items.BOOK, 16));
        storageBus(level, new BlockPos(31, DECK, 27), Direction.NORTH, -20);
        monitorPanel(level, 25, -54, 32, 4, 2, 2, Direction.NORTH);
        billboard(level, 26.5, -52.0, 21.0, 0, 1.65, "01  ХРАНИЛИЩЕ\nШина = доступ к содержимому");
        billboard(level, 21.5, -53.3, 31.4, 0, 0.95, "777 изумрудов\nКабель: только ёмкость");
        billboard(level, 30.7, -53.3, 31.4, 0, 0.95, "333 лазурита\nБез шины: вне списка");
    }

    private static void logisticsGallery(ServerLevel level) {
        BlockPos input = new BlockPos(45, DECK, 25);
        barrel(level, input, new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.DIRT, 12));
        ImportBusBlockEntity importer = importBus(level, input.east(), Direction.WEST);
        importer.getFilterInventory().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        importer.setBlacklist(false);
        importer.setFilterMode(0);
        importer.setRedstoneMode(1);
        lever(level, input.east().south(), true);
        BlockPos output = new BlockPos(51, DECK, 25);
        barrel(level, output);
        ExportBusBlockEntity exporter = exportBus(level, output.east(), Direction.WEST);
        exporter.getFilterInventory().setStackInSlot(0, new ItemStack(Items.OAK_PLANKS));
        exporter.setBlacklist(false);
        exporter.setFilterMode(0);
        exporter.setRedstoneMode(1);
        lever(level, output.east().south(), false);
        BlockPos maintained = new BlockPos(45, DECK, 30);
        put(level, maintained, ModBlocks.INTERFACE.get().defaultBlockState());
        InterfaceBlockEntity buffer = entity(level, maintained, InterfaceBlockEntity.class);
        buffer.getFilterInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 32));
        buffer.getFilterInventory().setItem(1, new ItemStack(Items.REDSTONE, 16));
        buffer.getFilterInventory().setItem(2, new ItemStack(Items.OAK_LOG, 16));
        connect(level, maintained);
        ItemStack terminal = new ItemStack(ModItems.WIRELESS_TERMINAL.get());
        terminal.set(
                ModDataComponents.NETWORK_LINK.get(),
                new NetworkLinkData(CONTROLLER, level.dimension().identifier().toString()));
        TerminalData data = TerminalData.FRESH;
        for (TerminalUpgrade upgrade : TerminalUpgrade.values()) {
            data = data.withLevel(upgrade, upgrade.maxLevel());
        }
        data =
                data.withRules(
                                List.of(
                                        new QuantumRule(
                                                0, ItemResource.of(Items.IRON_INGOT), QuantumRule.SUPPLY, 32, true),
                                        new QuantumRule(
                                                1, ItemResource.of(Items.COBBLESTONE), QuantumRule.KEEP, 64, true),
                                        new QuantumRule(
                                                2, ItemResource.of(Items.DIRT), QuantumRule.DEPOSIT_ALL, 1, true)))
                        .withEnabled(false);
        terminal.set(TerminalFeature.DATA.get(), data);
        terminal.set(DataComponents.CUSTOM_NAME, Component.literal("Беспроводной контроллер: максимум"));
        barrel(
                level,
                new BlockPos(51, DECK, 30),
                terminal,
                new ItemStack(ModItems.NETWORK_LINKER.get()),
                new ItemStack(ModItems.BLANK_PATTERN.get(), 16),
                new ItemStack(Items.IRON_INGOT, 5),
                new ItemStack(Items.COBBLESTONE, 64),
                new ItemStack(Items.DIRT, 16),
                guideBook());
        billboard(level, 50.5, -52.0, 21.0, 0, 1.65, "02  ЛОГИСТИКА\nФильтр + рычаг + буфер");
        billboard(level, 45.5, -53.1, 27.4, 0, 0.95, "Импорт: железо\nЗемля остаётся");
        billboard(level, 51.5, -53.1, 27.4, 0, 0.95, "Экспорт: доски\nВключи рычаг");
        billboard(level, 51.5, -53.0, 32.4, 0, 1.2, "Набор и книга в бочке\nВ предмете включается квант");

        // Network Gateway showcase: Extract mode (top -> hopper -> barrel) & Insert mode (barrel -> hopper -> gateway)
        BlockPos extractGw = new BlockPos(55, DECK + 1, 25);
        put(
                level,
                extractGw,
                GatewayFeature.BLOCK.get().defaultBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.EXTRACT));
        connect(level, extractGw);
        BlockPos extractHopperPos = new BlockPos(55, DECK, 25);
        put(level, extractHopperPos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        Container extractHopper = entity(level, extractHopperPos, HopperBlockEntity.class);
        for (int slot = 0; slot < 5; slot++) {
            extractHopper.setItem(slot, new ItemStack(Items.COBBLESTONE, 1));
        }
        ItemStack[] extractBarrelContents = new ItemStack[27];
        extractBarrelContents[0] = new ItemStack(Items.COBBLESTONE, 1);
        for (int slot = 1; slot < 27; slot++) {
            extractBarrelContents[slot] = new ItemStack(Items.PAPER, 1);
        }
        barrel(level, new BlockPos(56, DECK, 25), extractBarrelContents);

        BlockPos insertGw = new BlockPos(55, DECK, 28);
        put(
                level,
                insertGw,
                GatewayFeature.BLOCK.get().defaultBlockState().setValue(NetworkGatewayBlock.MODE, GatewayMode.INSERT));
        connect(level, insertGw);
        put(
                level,
                new BlockPos(56, DECK, 28),
                Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        barrel(level, new BlockPos(56, DECK + 1, 28), new ItemStack(Items.COBBLESTONE, 32));
        billboard(level, 55.5, -52.0, 26.8, 90, 1.0, "Сетевой шлюз (ПКМ: режим)\nВыдача (вниз) | Приём (сбоку)");
    }

    private static void craftingGallery(ServerLevel level) {
        BlockPos vault = ORANGE_HUB.west();
        put(
                level,
                vault,
                ModBlocks.PATTERN_STORAGE
                        .get()
                        .defaultBlockState()
                        .setValue(PatternStorageBlock.FACING, Direction.EAST));
        connect(level, vault);
        PatternStorageBlockEntity patterns = entity(level, vault, PatternStorageBlockEntity.class);
        patterns.getInventory().setStackInSlot(0, encoded(planks()));
        patterns.getInventory().setStackInSlot(1, encoded(sticks()));
        patterns.getInventory().setStackInSlot(2, encoded(crafting(Items.IRON_INGOT, 9, Items.IRON_BLOCK, 1)));
        patterns.getInventory().setStackInSlot(27, encoded(smelting(Items.RAW_IRON, Items.IRON_INGOT, -1)));
        patterns.getInventory().setStackInSlot(54, encoded(smelting(Items.SAND, Items.GLASS, -1)));
        patterns.getInventory().setStackInSlot(81, encoded(crafting(Items.OAK_PLANKS, 8, Items.CHEST, 1)));
        relay(level, ORANGE_HUB, false);
        for (int i = 0; i < 2; i++) {
            BlockPos receiver = new BlockPos(26 + 5 * i, -54, 44);
            relay(level, receiver, false);
            link(level, ORANGE_HUB, level, receiver);
            line(level, receiver.south(), receiver.south(2), ModBlocks.CRAFTING_CABLE.get());
            line(level, receiver.south(2), receiver.south(2).above(), ModBlocks.CRAFTING_CABLE.get());
            BlockPos crafter = receiver.south(3).above();
            put(
                    level,
                    crafter,
                    ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.SOUTH));
            connect(level, crafter);
            BlockPos furnace = crafter.south();
            put(
                    level,
                    furnace,
                    Blocks.FURNACE
                            .defaultBlockState()
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            ((Container) level.getBlockEntity(furnace)).setItem(1, new ItemStack(Items.COAL, 64));
            ImportBusBlockEntity backup = importBus(level, furnace.below(), Direction.UP);
            backup.getFilterInventory().setStackInSlot(0, new ItemStack(i == 0 ? Items.IRON_INGOT : Items.GLASS));
            // The provider collects its own output to credit its job. Backup imports remain gated
            // off.
            backup.setRedstoneMode(1);
        }
        BlockPos standalone = new BlockPos(22, DECK, 51);
        put(
                level,
                standalone,
                ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.SOUTH));
        entity(level, standalone, CrafterBlockEntity.class).getPatternInventory().setStackInSlot(0, encoded(planks()));
        connect(level, standalone);
        put(
                level,
                standalone.south(),
                Blocks.CRAFTER.defaultBlockState().setValue(BlockStateProperties.ORIENTATION, FrontAndTop.SOUTH_UP));
        barrel(level, standalone.south(2));
        put(level, 26, DECK, 52, ModBlocks.PATTERN_TERMINAL.get());
        put(level, 29, DECK, 52, ModBlocks.AUTOCRAFT_TERMINAL.get());
        connect(level, new BlockPos(26, DECK, 52));
        connect(level, new BlockPos(29, DECK, 52));
        monitorPanel(level, 21, -54, 55, 4, 2, 3, Direction.NORTH);
        billboard(level, 26.5, -52.0, 42.1, 180, 1.65, "03  АВТОКРАФТ\nОранжевая сеть шаблонов");
        billboard(level, 29.0, -52.0, 50.7, 0, 1.2, "Печи: железо и стекло\nРезервный импорт выключен");
    }

    private static void greenWorkshop(ServerLevel level) {
        BlockPos storage = GREEN_HUB.west();
        put(
                level,
                storage,
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST));
        connect(level, storage);
        relay(level, GREEN_HUB, false);
        EntangledPatternStorageBlockEntity entangled = entity(level, storage, EntangledPatternStorageBlockEntity.class);
        Item[] inputs = {Items.RAW_GOLD, Items.SAND, Items.COBBLESTONE};
        Item[] outputs = {Items.GOLD_INGOT, Items.GLASS, Items.STONE};
        // Distinct provider rows and explicit targets demonstrate ordered distributed machine
        // operations.
        for (int i = 0; i < 3; i++) {
            BlockPos receiver = new BlockPos(46 + 5 * (i % 2), -54, 47 + 5 * (i / 2));
            relay(level, receiver, false);
            link(level, GREEN_HUB, level, receiver);
            line(level, receiver.above(), receiver.above(2), EntangledFeature.CABLE_BLOCK.get());
            BlockPos provider = receiver.south().above(2);
            put(
                    level,
                    provider,
                    ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.DOWN));
            BlockPos furnace = provider.below();
            put(
                    level,
                    furnace,
                    Blocks.FURNACE
                            .defaultBlockState()
                            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            ((Container) level.getBlockEntity(furnace)).setItem(1, new ItemStack(Items.COAL, 64));
            put(
                    level,
                    furnace.below(),
                    ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.UP));
            entangled.getPatternInventory().setStackInSlot(i, encoded(smelting(inputs[i], outputs[i], i)));
        }
        // The library is resource-connected on its back, while its front carries only the green
        // channel.
        entangled.refreshProviders();
        barrel(level, new BlockPos(54, DECK, 52), new ItemStack(Items.RAW_GOLD, 64));
        storageBus(level, new BlockPos(54, DECK, 53), Direction.NORTH, 50);
        billboard(level, 50.5, -52.0, 42.1, 180, 1.65, "04  ЗАПУТАННЫЕ ШАБЛОНЫ\nВвод сверху · вывод снизу");
        billboard(level, 53.0, -52.0, 55.3, 0, 1.05, "Золото  |  Стекло  |  Камень\nРеальные ванильные машины");
    }

    private static void matterLaboratory(ServerLevel level) {
        BlockPos synthesizer = new BlockPos(35, DECK, 48);
        put(level, synthesizer, GeneratorFeature.BLOCK.get().defaultBlockState());
        MatterSynthesizerBlockEntity machine = entity(level, synthesizer, MatterSynthesizerBlockEntity.class);
        long required = GeneratorConfig.threshold(new ItemStack(Items.DIAMOND));
        machine.restoreData(
                new MatterSynthesizerData(
                        new ItemStack(Items.DIAMOND),
                        required,
                        required,
                        true,
                        false,
                        0,
                        0,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY));
        connect(level, synthesizer);
        put(level, 35, DECK, 47, CreativeEnergyFeature.BLOCK.get());
        BlockPos condenser = new BlockPos(40, DECK, 48);
        put(level, condenser, AntimatterFeature.BLOCK.get().defaultBlockState());
        connect(level, condenser);
        AntimatterCondenserBlockEntity antimatter = entity(level, condenser, AntimatterCondenserBlockEntity.class);
        long threshold = antimatter.getRequired();
        antimatter.restoreData(
                new AntimatterCondenserData(
                        List.of(new ItemStack(Items.NETHERRACK, 64), ItemStack.EMPTY, ItemStack.EMPTY),
                        ItemStack.EMPTY,
                        threshold - 32,
                        threshold,
                        false));
        ExportBusBlockEntity feed = exportBus(level, condenser.east(), Direction.WEST);
        feed.getFilterInventory().setStackInSlot(0, new ItemStack(Items.NETHERRACK));
        ImportBusBlockEntity collector = importBus(level, condenser.south(), Direction.NORTH);
        collector.getFilterInventory().setStackInSlot(0, new ItemStack(AntimatterFeature.ANTIMATTER.get()));
        put(level, PASSTHROUGH_CONDENSER, AntimatterFeature.BLOCK.get().defaultBlockState());
        connect(level, PASSTHROUGH_CONDENSER);
        AntimatterCondenserBlockEntity passthrough =
                entity(level, PASSTHROUGH_CONDENSER, AntimatterCondenserBlockEntity.class);
        passthrough.restoreData(
                new AntimatterCondenserData(
                        List.of(new ItemStack(AntimatterFeature.ANTIMATTER.get(), 7), ItemStack.EMPTY, ItemStack.EMPTY),
                        ItemStack.EMPTY,
                        19,
                        passthrough.getRequired(),
                        false));
        ImportBusBlockEntity passOutput = importBus(level, PASSTHROUGH_CONDENSER.below(), Direction.UP);
        passOutput.getFilterInventory().setStackInSlot(0, new ItemStack(AntimatterFeature.ANTIMATTER.get()));
        monitorPanel(level, 35, -54, 54, 3, 2, 1, Direction.NORTH);
        billboard(level, 40.5, -52.0, 54.5, 0, 1.2, "Готовая антиматерия\nПроходит без нового вклада");
        billboard(level, 38.5, -52.0, 45.0, 180, 1.35, "05  МАТЕРИЯ\nАлмазы за FE  |  Мусор → антиматерия");
        billboard(level, 38.5, -53.1, 51.0, 0, 0.9, "Синтезатор исследован\nКонденсатор почти завершён");
    }

    private static void remoteStations(ServerLevel level, ServerLevel nether) {
        relay(level, RESOURCE_HUB, true);
        connect(level, RESOURCE_HUB);
        for (int i = 0; i < 2; i++) {
            BlockPos remote = new BlockPos(45 + 8 * i, -54, 18);
            relay(level, remote, false);
            link(level, RESOURCE_HUB, level, remote);
            barrel(level, remote.south(2), new ItemStack(i == 0 ? Items.QUARTZ : Items.GLOWSTONE_DUST, 64));
            // Isolated receiver island: only the wireless link reaches these barrels.
            put(
                    level,
                    remote.south(),
                    ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.SOUTH));
            entity(level, remote.south(), StorageBusBlockEntity.class).setPriority(30);
        }
        for (int x = 16; x <= 24; x++) {
            for (int z = 16; z <= 24; z++) {
                put(
                        nether,
                        x,
                        200,
                        z,
                        x == 16 || x == 24 || z == 16 || z == 24 ? Blocks.POLISHED_BLACKSTONE : Blocks.SMOOTH_QUARTZ);
            }
        }
        relay(nether, NETHER_RELAY, true);
        BlockPos remoteBarrel = NETHER_RELAY.east(3);
        barrel(nether, remoteBarrel, new ItemStack(Items.ANCIENT_DEBRIS, 64), new ItemStack(Items.BLAZE_ROD, 64));
        line(nether, NETHER_RELAY.east(), NETHER_RELAY.east(), ModBlocks.CABLE.get());
        storageBus(nether, NETHER_RELAY.east(2), Direction.EAST, 60);
        link(level, RESOURCE_HUB, nether, NETHER_RELAY);
        billboard(nether, 20.5, 202.0, 23.3, 0, 1.0, "УДАЛЁННЫЙ СКЛАД\nИзмерительная связь с базой");
        billboard(level, 53.2, -52.0, 34.0, 0, 1.3, "06  СВЯЗЬ\nСиний: ресурсы и Нижний мир");
    }

    private static void recoveryBank(ServerLevel level, List<ItemStack> recovered) {
        for (int i = 0; i < 18; i++) {
            BlockPos pos = new BlockPos(20 + 2 * i, DECK, 59);
            barrel(level, pos);
            RECOVERY_CHESTS.add(pos);
        }
        for (int i = 0; i < recovered.size(); i++) {
            Container barrel = (Container) level.getBlockEntity(RECOVERY_CHESTS.get(i / 27));
            barrel.setItem(i % 27, recovered.get(i));
        }
        billboard(level, 38.5, -52.0, 58.0, 180, 1.35, "АРХИВ ПРЕЖНЕЙ БАЗЫ\nБочки: блоки с содержимым и прогрессом");
    }

    private static void wayfinding(ServerLevel level) {
        billboard(level, 38.5, -52.0, 37.4, 0, 1.8, "SRN  •  ENDGAME BASE\nСклад ←   Управление ↑   Логистика →");
        billboard(level, 38.5, -52.0, 38.6, 180, 1.55, "Автокрафт ←   Материя ↓   Зелёная сеть →");
        billboard(level, 26.5, -52.0, 17.2, 0, 1.2, "СИНИЙ: РЕСУРСЫ\nКабель идёт открыто над базой");
        // Existing player cell (47,-55,21) remains a clear two-block-high entrance.
    }

    private static void put(ServerLevel level, int x, int y, int z, Block block) {
        put(level, new BlockPos(x, y, z), block.defaultBlockState());
    }

    private static Block vanilla(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
    }

    private static void put(ServerLevel level, BlockPos position, BlockState state) {
        boolean overworld = level.dimension().equals(Level.OVERWORLD);
        boolean inside =
                overworld
                        ? position.getX() >= 16
                                && position.getX() <= 60
                                && position.getZ() >= 16
                                && position.getZ() <= 60
                                && position.getY() >= -57
                                && position.getY() <= -51
                        : position.getX() >= 16
                                && position.getX() <= 24
                                && position.getZ() >= 16
                                && position.getZ() <= 24
                                && position.getY() >= 200
                                && position.getY() <= 203;
        if (!inside) {
            throw new IllegalArgumentException("Placement outside authorized exhibit: " + position);
        }
        level.setBlock(position, state, QUIET);
        if (level.getBlockEntity(position) != null
                || state.is(Blocks.LEVER)
                || state.is(ModBlocks.CRAFTING_CABLE.get())
                || state.is(EntangledFeature.CABLE_BLOCK.get())) {
            ATTACHMENTS.add(new Attachment(level, position.immutable()));
        }
    }

    private static void line(ServerLevel level, BlockPos start, BlockPos end, Block block) {
        int axes =
                (start.getX() == end.getX() ? 0 : 1)
                        + (start.getY() == end.getY() ? 0 : 1)
                        + (start.getZ() == end.getZ() ? 0 : 1);
        if (axes > 1) {
            throw new IllegalArgumentException("A cable segment must be straight");
        }
        for (BlockPos pos : BlockPos.betweenClosed(start, end)) {
            BlockState current = level.getBlockState(pos);
            if (!current.isAir() && !current.is(block)) {
                throw new IllegalStateException("Cable route would overwrite " + current + " at " + pos);
            }
            put(level, pos, block.defaultBlockState());
        }
    }

    private static void connect(ServerLevel level, BlockPos device) {
        // A bus has exactly one cable port, opposite its inventory-facing side.
        BlockState state = level.getBlockState(device);
        BlockPos first = device.above();
        boolean below = false;
        if (state.is(ModBlocks.STORAGE_BUS.get())) {
            Direction back = state.getValue(StorageBusBlock.FACING).getOpposite();
            first = device.relative(back);
            below = back == Direction.DOWN;
        } else if (state.is(ModBlocks.IMPORT_BUS.get())) {
            Direction back = state.getValue(ImportBusBlock.FACING).getOpposite();
            first = device.relative(back);
            below = back == Direction.DOWN;
        } else if (state.is(ModBlocks.EXPORT_BUS.get())) {
            Direction back = state.getValue(ExportBusBlock.FACING).getOpposite();
            first = device.relative(back);
            below = back == Direction.DOWN;
        }
        if (first.getY() <= FLOOR) {
            throw new IllegalStateException("A bus cable port would be under the floor: " + device);
        }
        BlockPos column = below ? first.west() : first;
        line(level, first, column, ModBlocks.CABLE.get());
        BlockPos top = new BlockPos(column.getX(), GANTRY, column.getZ());
        line(level, column, top, ModBlocks.CABLE.get());
        int spine = column.getX() < 34 ? 18 : column.getX() > 42 ? 58 : 38;
        line(level, top, new BlockPos(spine, GANTRY, column.getZ()), ModBlocks.CABLE.get());
    }

    private static void barrel(ServerLevel level, BlockPos pos, ItemStack... contents) {
        put(level, pos, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        Container container = (Container) level.getBlockEntity(pos);
        for (int i = 0; i < contents.length; i++) {
            container.setItem(i, contents[i]);
        }
    }

    private static StorageBusBlockEntity storageBus(ServerLevel level, BlockPos pos, Direction facing, int priority) {
        put(level, pos, ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, facing));
        StorageBusBlockEntity bus = entity(level, pos, StorageBusBlockEntity.class);
        bus.setPriority(priority);
        if (level.dimension().equals(Level.OVERWORLD)) {
            connect(level, pos);
        }
        return bus;
    }

    private static ImportBusBlockEntity importBus(ServerLevel level, BlockPos pos, Direction facing) {
        put(level, pos, ModBlocks.IMPORT_BUS.get().defaultBlockState().setValue(ImportBusBlock.FACING, facing));
        connect(level, pos);
        return entity(level, pos, ImportBusBlockEntity.class);
    }

    private static ExportBusBlockEntity exportBus(ServerLevel level, BlockPos pos, Direction facing) {
        put(level, pos, ModBlocks.EXPORT_BUS.get().defaultBlockState().setValue(ExportBusBlock.FACING, facing));
        connect(level, pos);
        return entity(level, pos, ExportBusBlockEntity.class);
    }

    private static void lever(ServerLevel level, BlockPos pos, boolean powered) {
        put(
                level,
                pos,
                Blocks.LEVER
                        .defaultBlockState()
                        .setValue(LeverBlock.FACE, AttachFace.FLOOR)
                        .setValue(LeverBlock.POWERED, powered));
    }

    private static void relay(ServerLevel level, BlockPos pos, boolean dimensional) {
        put(
                level,
                pos,
                (dimensional ? ModBlocks.DIMENSIONAL_TRANSCEIVER : ModBlocks.WIRELESS_TRANSCEIVER)
                        .get()
                        .defaultBlockState());
    }

    private static void link(ServerLevel first, BlockPos a, ServerLevel second, BlockPos b) {
        ServerLevel main = first.getServer().overworld();
        ControllerBlockEntity controller = entity(main, CONTROLLER, ControllerBlockEntity.class);
        // Source libraries must own a live physical network before controller-owned capacity is
        // consulted.
        NetworkGraph.rebuildNetwork(main, CONTROLLER, controller.getNetwork());
        if (!WirelessTransceiverBlockEntity.linkBidirectional(
                entity(first, a, WirelessTransceiverBlockEntity.class),
                entity(second, b, WirelessTransceiverBlockEntity.class))) {
            throw new IllegalStateException("Cannot link " + a + " to " + b);
        }
    }

    private static void monitorPanel(ServerLevel level, int x, int y, int z, int width, int height, int preset) {
        monitorPanel(level, x, y, z, width, height, preset, Direction.SOUTH);
    }

    private static void monitorPanel(
            ServerLevel level, int x, int y, int z, int width, int height, int preset, Direction facing) {
        for (int col = 0; col < width; col++) {
            for (int row = 0; row < height; row++) {
                BlockPos pos = new BlockPos(x + col, y + row, z);
                put(level, pos, MonitorFeature.BLOCK.get().defaultBlockState().setValue(MonitorBlock.FACING, facing));
            }
        }
        MonitorBlockEntity member = entity(level, new BlockPos(x, y, z), MonitorBlockEntity.class);
        member.serverTick();
        MonitorBlockEntity anchor = member.resolveAnchor();
        if (!anchor.updateSettings(MonitorSettings.preset(preset), anchor.getSettingsRevision())) {
            throw new IllegalStateException("Could not configure merged monitor panel at " + member.getBlockPos());
        }
        connect(level, new BlockPos(x, y + height - 1, z));
    }

    private static void billboard(ServerLevel level, double x, double y, double z, int yaw, double scale, String text) {
        scale = Math.max(1.2, scale);
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        String command =
                "execute in "
                        + level.dimension().identifier()
                        + " run summon minecraft:text_display "
                        + x
                        + " "
                        + y
                        + " "
                        + z
                        + " {Tags:[\""
                        + ENTITY_TAG
                        + "\",\"srn_scale_"
                        + Math.round(scale * 100)
                        + "\"],Rotation:["
                        + yaw
                        + "f,0f],"
                        + "billboard:\"fixed\",background:-871360480,brightness:{block:15,sky:15},text_opacity:-1b,shadow:1b,see_through:0b,line_width:250,"
                        + "view_range:1.5f,transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],scale:["
                        + scale
                        + "f,"
                        + scale
                        + "f,"
                        + scale
                        + "f],right_rotation:[0f,0f,0f,1f]},"
                        + "text:{text:\""
                        + escaped
                        + "\",color:\"white\",bold:true}}";
        level.getServer()
                .getCommands()
                .performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static <T extends BlockEntity> T entity(ServerLevel level, BlockPos pos, Class<T> type) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (!type.isInstance(entity)) {
            throw new IllegalStateException("Expected " + type.getSimpleName() + " at " + pos + ", got " + entity);
        }
        return type.cast(entity);
    }

    private static ItemStack encoded(PatternData pattern) {
        ItemStack stack = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(stack, pattern);
        return stack;
    }

    private static ItemStack guideBook() {
        List<String> text =
                List.of(
                        "SRN: база\n\n"
                                + "Север: управление.\n"
                                + "Слева: склад и крафт.\n"
                                + "Справа: логистика и зелёная сеть.\n"
                                + "Юг: материя и архив.\n\n"
                                + "Все кабели открыты.",
                        "Хранение\n\n"
                                + "Синий кабель даёт ящикам и хранилищам ёмкость.\n\n"
                                + "Для доступа к предметам нужна шина хранения.\n\n"
                                + "777 изумрудов и 333 лазурита намеренно без шин.",
                        "Логистика\n\n"
                                + "Импорт берёт железо; земля остаётся.\n\n"
                                + "Рычаг у экспорта включает подачу досок.\n\n"
                                + "Интерфейс поддерживает свои буферы.",
                        "Автокрафт\n\n"
                                + "Поставщик слева работает с ванильным сборщиком и бочкой.\n\n"
                                + "Две печи получают оранжевые шаблоны.\n\n"
                                + "Резервный импорт выключен: результат учитывает сам поставщик.",
                        "Зелёная сеть\n\n"
                                + "Три печи: золото, стекло, камень.\n\n"
                                + "Обычный поставщик сверху вставляет сырьё.\n"
                                + "Обычный поставщик снизу забирает результат.\n\n"
                                + "Порядок целей виден в библиотеке.",
                        "Материя\n\n"
                                + "Синтезатор исследован и создаёт алмазы за FE.\n\n"
                                + "Конденсатор перерабатывает незерак.\n"
                                + "Антиматерия проходит в выход без нового прогресса.\n\n"
                                + "Улучшения машин — в контроллере.",
                        "Беспроводной контроллер\n\n"
                                + "Предмет в этой бочке уже привязан к базе.\n\n"
                                + "Вкладки: склад, крафт, шаблоны, задания, контроллер.\n\n"
                                + "Улучшения связей покупаются в контроллере сети.",
                        "Квантовая связь\n\n"
                                + "Включи её в предмете.\n"
                                + "Правила для панели:\n"
                                + "1: поддерживать 32 железа;\n"
                                + "2: оставлять 64 булыжника;\n"
                                + "3: сдавать землю.\n\n"
                                + "Строитель не менял твой инвентарь.",
                        "Архив и Нижний мир\n\n"
                                + "Бочки вдоль южного края хранят старые блоки вместе с содержимым и"
                                + " прогрессом.\n\n"
                                + "Для удалённого склада загружен только один чанк Нижнего мира:"
                                + " (1,1).");
        List<Filterable<Component>> pages =
                text.stream().map(page -> Filterable.<Component>passThrough(Component.literal(page))).toList();
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(
                DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough("SRN: база"), "SRN", 0, pages, true));
        return book;
    }

    private static PatternData planks() {
        List<ItemStack> inputs = new ArrayList<>();
        inputs.add(new ItemStack(Items.OAK_LOG));
        for (int i = 1; i < 9; i++) {
            inputs.add(ItemStack.EMPTY);
        }
        return new PatternData(inputs, new ItemStack(Items.OAK_PLANKS, 4));
    }

    private static List<TerminalFilter> sharedFilters() {
        return List.of(
                new TerminalFilter(
                        "e203b681-1b17-4057-9549-877897476301",
                        "Материалы",
                        "minecraft:iron_ingot",
                        0,
                        List.of(
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:iron_ingot", false),
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:gold_ingot", false),
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:diamond", false),
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:raw_iron", false))),
                TerminalFilter.withExpression(
                        "e203b681-1b17-4057-9549-877897476304",
                        "Драгоценности без мечей",
                        "minecraft:diamond",
                        1,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "c:gems", false)),
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ATTRIBUTE, "sword", true))))),
                new TerminalFilter(
                        "e203b681-1b17-4057-9549-877897476302",
                        "Стройка",
                        "minecraft:oak_log",
                        2,
                        List.of(
                                new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "minecraft:logs", false),
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:oak_planks", false),
                                new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:glass", false))),
                TerminalFilter.withExpression(
                        "e203b681-1b17-4057-9549-877897476305",
                        "Без угля и алмазов",
                        "minecraft:chest",
                        3,
                        new TerminalFilter.FilterGroup(
                                true,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Group(
                                                new TerminalFilter.FilterGroup(
                                                        false,
                                                        true,
                                                        List.of(
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        new TerminalFilter.Rule(
                                                                                TerminalFilter.RuleType.ITEM,
                                                                                "minecraft:diamond",
                                                                                false)),
                                                                new TerminalFilter.FilterNode.Condition(
                                                                        new TerminalFilter.Rule(
                                                                                TerminalFilter.RuleType.ITEM,
                                                                                "minecraft:coal",
                                                                                false)))))))),
                TerminalFilter.withExpression(
                        "e203b681-1b17-4057-9549-877897476306",
                        "Топливо",
                        "minecraft:coal",
                        4,
                        new TerminalFilter.FilterGroup(
                                false,
                                false,
                                List.of(
                                        new TerminalFilter.FilterNode.Condition(
                                                new TerminalFilter.Rule(
                                                        TerminalFilter.RuleType.ATTRIBUTE, "fuel", false))))),
                new TerminalFilter(
                        "e203b681-1b17-4057-9549-877897476303",
                        "SRN",
                        "simple_resource_network:cable",
                        5,
                        List.of(
                                new TerminalFilter.Rule(
                                        TerminalFilter.RuleType.MOD, "simple_resource_network", false))));
    }

    private static PatternData sticks() {
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            inputs.add(i == 0 || i == 3 ? new ItemStack(Items.OAK_PLANKS) : ItemStack.EMPTY);
        }
        return new PatternData(inputs, new ItemStack(Items.STICK, 4));
    }

    private static PatternData crafting(Item input, int count, Item output, int amount) {
        List<ItemStack> inputs = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            inputs.add(count == 8 && i == 4 ? ItemStack.EMPTY : new ItemStack(input));
        }
        return new PatternData(inputs, new ItemStack(output, amount));
    }

    private static PatternData smelting(Item input, Item output, int target) {
        return new PatternData(
                List.of(new ItemStack(input)),
                List.of(new ItemStack(output)),
                true,
                List.of(new PatternStep(PatternStep.Mode.INSERT, false, false, target)));
    }

    /** Run after ordinary world ticks have resolved physical and remote topology. No player is needed. */
    public static String startDemonstrations(MinecraftServer server) throws IOException {
        requireServerThread(server);
        ServerLevel level = server.overworld();
        ControllerBlockEntity controller = entity(level, CONTROLLER, ControllerBlockEntity.class);
        ResourceNetwork network = controller.getNetwork();
        if (network == null || !network.isActive()) {
            throw new IllegalStateException("Wait for a live, powered exhibition network before starting jobs");
        }
        StringBuilder result = new StringBuilder("# Jobs requested once; no automatic replenishment\n");
        result.append("planks64=").append(network.requestCraft(planks(), 64)).append('\n');
        result.append("iron1=")
                .append(
                        entity(level, new BlockPos(26, -53, 47), CrafterBlockEntity.class)
                                .startCraft(smelting(Items.RAW_IRON, Items.IRON_INGOT, -1), 1))
                .append('\n');
        result.append("glass1=")
                .append(
                        entity(level, new BlockPos(31, -53, 47), CrafterBlockEntity.class)
                                .startCraft(smelting(Items.SAND, Items.GLASS, -1), 1))
                .append('\n');
        EntangledPatternStorageBlockEntity green =
                entity(level, GREEN_HUB.west(), EntangledPatternStorageBlockEntity.class);
        green.refreshProviders();
        result.append("greenProviders=").append(green.providerRows()).append('\n');
        // Find each machine by the actual persisted provider order rather than assuming traversal
        // order.
        Item[] in = {Items.RAW_GOLD, Items.SAND, Items.COBBLESTONE};
        Item[] out = {Items.GOLD_INGOT, Items.GLASS, Items.STONE};
        for (int i = 0; i < 3; i++) {
            BlockPos provider = new BlockPos(46 + 5 * (i % 2), -52, 48 + 5 * (i / 2));
            int target = -1;
            for (int row = 0; row < green.providerRows().size(); row++) {
                if (green.providerRows().get(row).pos().equals(provider)) {
                    target = green.providerTargetNumber(green.providerRows().get(row)) - 1;
                }
            }
            if (target < 0) {
                throw new IllegalStateException("Green provider not discovered: " + provider);
            }
            PatternData recipe = smelting(in[i], out[i], target);
            green.getPatternInventory().setStackInSlot(i, encoded(recipe));
            result.append("greenJob").append(i).append('=').append(green.startCraft(recipe, 1)).append('\n');
        }
        Files.writeString(reportPath(server, "srn-endgame-jobs.txt"), result, StandardCharsets.UTF_8);
        if (result.toString().contains("=false")) {
            throw new IllegalStateException("A real demonstration job was rejected; see srn-endgame-jobs.txt");
        }
        return result.toString();
    }

    /** Persisted, read-only gameplay-state audit. Call again after restart to verify actual saved topology. */
    public static String verify(MinecraftServer server) throws IOException {
        requireServerThread(server);
        ServerLevel level = server.overworld();
        ServerLevel nether = server.getLevel(Level.NETHER);
        loadBounds(level, 16, 60, 16, 60);
        if (nether != null) {
            loadBounds(nether, 16, 24, 16, 24);
        }
        StringBuilder report = new StringBuilder("# SRN endgame exhibition verification\n");
        List<String> failures = new ArrayList<>();
        ControllerBlockEntity controller = entity(level, CONTROLLER, ControllerBlockEntity.class);
        ResourceNetwork network = controller.getNetwork();
        check(report, failures, "network active", network != null && network.isActive());
        check(report, failures, "controller without conflict", !controller.hasConflict());
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            check(
                    report,
                    failures,
                    "max development " + attribute.key(),
                    controller.getDevelopmentLevel(attribute) == DevelopmentConfig.maxLevel(attribute));
        }
        int hidden = 0;
        int blue = 0;
        int displays = 0;
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(16, -57, 16), new BlockPos(60, -51, 60))) {
            if (level.getBlockState(pos).is(ModBlocks.CABLE.get())) {
                blue++;
                if (pos.getY() <= FLOOR) {
                    hidden++;
                }
            }
        }
        for (Entity entity : level.getAllEntities()) {
            if (entity.entityTags().contains(ENTITY_TAG)) {
                displays++;
                verifyDisplayScale(level, entity, report, failures);
            }
        }
        report.append("resource_cables=").append(blue).append(" text_displays=").append(displays).append('\n');
        check(report, failures, "no cables under floor", hidden == 0);
        check(report, failures, "large text billboards exist", displays >= 18);
        verifyMonitor(level, new BlockPos(36, -54, 20), 5, 2, 0, report, failures);
        verifyMonitor(level, new BlockPos(25, -54, 32), 4, 2, 2, report, failures);
        verifyMonitor(level, new BlockPos(21, -54, 55), 4, 2, 3, report, failures);
        verifyMonitor(level, new BlockPos(35, -54, 54), 3, 2, 1, report, failures);
        check(
                report,
                failures,
                "existing player entrance stays clear",
                level.getBlockState(new BlockPos(47, DECK, 21)).isAir()
                        && level.getBlockState(new BlockPos(47, DECK + 1, 21)).isAir());
        StorageDrawerBlockEntity passive = entity(level, new BlockPos(21, DECK, 29), StorageDrawerBlockEntity.class);
        BulkStorageBlockEntity passiveBulk = entity(level, new BlockPos(31, DECK, 29), BulkStorageBlockEntity.class);
        check(report, failures, "unexposed native drawer preserved", passive.getStoredCount() == 777);
        check(report, failures, "unexposed native bulk preserved", passiveBulk.getTotalStored() == 333);
        if (network != null) {
            check(
                    report,
                    failures,
                    "native upgrade-only contents remain hidden",
                    network.getStoredCount(new ItemStack(Items.EMERALD)) == 0
                            && network.getStoredCount(new ItemStack(Items.LAPIS_LAZULI)) == 0);
            report.append("stored_diamonds=")
                    .append(network.getStoredCount(new ItemStack(Items.DIAMOND)))
                    .append(" glass=")
                    .append(network.getStoredCount(new ItemStack(Items.GLASS)))
                    .append(" stone=")
                    .append(network.getStoredCount(new ItemStack(Items.STONE)))
                    .append('\n');
            check(
                    report,
                    failures,
                    "real vanilla crafting output",
                    network.getStoredCount(new ItemStack(Items.OAK_PLANKS)) >= 1_088);
            check(
                    report,
                    failures,
                    "real iron processing output",
                    network.getStoredCount(new ItemStack(Items.IRON_INGOT)) >= 12_033);
            check(
                    report,
                    failures,
                    "both glass processing outputs",
                    network.getStoredCount(new ItemStack(Items.GLASS)) >= 2);
            check(
                    report,
                    failures,
                    "real green gold output",
                    network.getStoredCount(new ItemStack(Items.GOLD_INGOT)) >= 2_049);
            check(report, failures, "real green stone output", network.getStoredCount(new ItemStack(Items.STONE)) >= 1);
            check(
                    report,
                    failures,
                    "real antimatter conversion output",
                    network.getStoredCount(new ItemStack(AntimatterFeature.ANTIMATTER.get())) >= 8);
        }
        InterfaceBlockEntity maintained = entity(level, new BlockPos(45, DECK, 30), InterfaceBlockEntity.class);
        check(
                report,
                failures,
                "interface maintains 32 iron",
                maintained.getBufferInventory().getItem(0).getCount() == 32);
        Container source = (Container) level.getBlockEntity(new BlockPos(45, DECK, 25));
        check(
                report,
                failures,
                "import filter leaves dirt",
                source.getItem(1).is(Items.DIRT) && source.getItem(1).getCount() == 12);
        check(report, failures, "import moved only allowed iron", source.getItem(0).isEmpty());
        NetworkGatewayBlockEntity extractGateway =
                entity(level, new BlockPos(55, DECK + 1, 25), NetworkGatewayBlockEntity.class);
        NetworkGatewayBlockEntity insertGateway =
                entity(level, new BlockPos(55, DECK, 28), NetworkGatewayBlockEntity.class);
        Container extractBarrel = (Container) level.getBlockEntity(new BlockPos(56, DECK, 25));
        Container insertBarrel = (Container) level.getBlockEntity(new BlockPos(56, DECK + 1, 28));
        check(
                report,
                failures,
                "gateway extract pulled cobblestone into barrel",
                extractGateway.getMode() == GatewayMode.EXTRACT && extractBarrel.getItem(0).getCount() > 1);
        check(
                report,
                failures,
                "gateway insert drained cobblestone barrel into network",
                insertGateway.getMode() == GatewayMode.INSERT && insertBarrel.getItem(0).isEmpty());
        check(
                report,
                failures,
                "controller persisted updated semantic and negated-group filters",
                controller.getTerminalFilters().stream()
                        .anyMatch(f -> f.expression().isPresent() && f.name().equals("Без угля и алмазов")));
        verifyRelay(level, RESOURCE_HUB, RelayChannel.NETWORK, 3, report, failures);
        verifyRelay(level, ORANGE_HUB, RelayChannel.CRAFTING, 2, report, failures);
        verifyRelay(level, GREEN_HUB, RelayChannel.ENTANGLED, 3, report, failures);
        EntangledPatternStorageBlockEntity green =
                entity(level, GREEN_HUB.west(), EntangledPatternStorageBlockEntity.class);
        check(report, failures, "three sided green machines with paired providers", green.providerRows().size() == 6);
        for (var address : green.providerRows()) {
            check(
                    report,
                    failures,
                    "ordinary connected green provider at " + address.pos().toShortString(),
                    level.getBlockState(address.pos()).is(ModBlocks.CRAFTER.get())
                            && green.isProviderConnected(address)
                            && green.providerTargetNumber(address) > 0);
        }
        MatterSynthesizerBlockEntity synthesizer =
                entity(level, new BlockPos(35, DECK, 48), MatterSynthesizerBlockEntity.class);
        check(
                report,
                failures,
                "synthesizer researched and powered",
                synthesizer.isUnlocked() && synthesizer.hasActiveNetwork() && synthesizer.getEnergy() > 0);
        AntimatterCondenserBlockEntity condenser =
                entity(level, new BlockPos(40, DECK, 48), AntimatterCondenserBlockEntity.class);
        report.append("condenser_progress=")
                .append(condenser.getProgress())
                .append('/')
                .append(condenser.getRequired())
                .append('\n');
        AntimatterCondenserBlockEntity passthrough =
                entity(level, PASSTHROUGH_CONDENSER, AntimatterCondenserBlockEntity.class);
        check(
                report,
                failures,
                "finished antimatter passes without new credit",
                passthrough.getProgress() == 19 && passthrough.getInventory().isEmpty());
        check(
                report,
                failures,
                "condenser uses controller development",
                condenser.getNetwork() != null
                        && condenser.getNetwork().getController() != null
                        && condenser.getNetwork().getController().getBlockPos().equals(CONTROLLER)
                        && condenser.getCreditPerItem() > 1);
        if (nether != null) {
            verifyRelay(nether, NETHER_RELAY, RelayChannel.NETWORK, 1, report, failures);
            int netherDisplays = 0;
            for (Entity entity : nether.getAllEntities()) {
                if (entity.entityTags().contains(ENTITY_TAG)) {
                    netherDisplays++;
                    verifyDisplayScale(nether, entity, report, failures);
                }
            }
            check(report, failures, "Nether stock billboard exists", netherDisplays == 1);
        }
        report.append("failure_count=").append(failures.size()).append('\n');
        Path path = reportPath(server, "srn-endgame-verification.txt");
        Files.writeString(path, report, StandardCharsets.UTF_8);
        if (!failures.isEmpty()) {
            throw new IllegalStateException("Exhibition verification failed: " + failures + "; report: " + path);
        }
        return report.toString();
    }

    private static void verifyRelay(
            ServerLevel level,
            BlockPos pos,
            RelayChannel channel,
            int links,
            StringBuilder report,
            List<String> failures) {
        WirelessTransceiverBlockEntity relay = entity(level, pos, WirelessTransceiverBlockEntity.class);
        check(
                report,
                failures,
                "relay channel " + channel + " at " + pos.toShortString(),
                relay.getRelayChannel() == channel);
        check(
                report,
                failures,
                "relay controller-owned eight-link development at " + pos.toShortString(),
                relay.getDevelopmentNetwork() != null
                        && relay.getDevelopmentNetwork().getController() != null
                        && relay.getDevelopmentNetwork().getController().getBlockPos().equals(CONTROLLER)
                        && relay.getLinkCapacity() == 8);
        check(report, failures, "relay persisted links at " + pos.toShortString(), relay.getConnectionCount() == links);
        check(
                report,
                failures,
                "relay resolves all targets at " + pos.toShortString(),
                relay.resolveTargets(level.getServer()).size() == links);
    }

    private static void verifyDisplayScale(
            ServerLevel level, Entity entity, StringBuilder report, List<String> failures) {
        String expected =
                entity.entityTags().stream().filter(tag -> tag.startsWith("srn_scale_")).findFirst().orElse("");
        if (expected.isEmpty()) {
            check(report, failures, "billboard scale metadata at " + entity.blockPosition(), false);
            return;
        }
        float scale = Integer.parseInt(expected.substring("srn_scale_".length())) / 100.0f;
        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        entity.saveWithoutId(saved);
        var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult());
        Transformation transformation = input.read("transformation", Transformation.EXTENDED_CODEC).orElse(null);
        check(
                report,
                failures,
                "actual billboard scale " + scale + " at " + entity.blockPosition(),
                transformation != null
                        && Math.abs(transformation.scale().x() - scale) < .01f
                        && Math.abs(transformation.scale().y() - scale) < .01f
                        && Math.abs(transformation.scale().z() - scale) < .01f);
    }

    private static void verifyMonitor(
            ServerLevel level,
            BlockPos position,
            int width,
            int height,
            int preset,
            StringBuilder report,
            List<String> failures) {
        MonitorBlockEntity monitor = entity(level, position, MonitorBlockEntity.class).resolveAnchor();
        check(
                report,
                failures,
                "merged monitor " + width + "x" + height + " preset " + preset,
                monitor.isRectangular()
                        && monitor.getPanelWidth() == width
                        && monitor.getPanelHeight() == height
                        && monitor.getSettings().equals(MonitorSettings.preset(preset)));
    }

    private static void check(StringBuilder report, List<String> failures, String name, boolean condition) {
        report.append(condition ? "PASS " : "FAIL ").append(name).append('\n');
        if (!condition) {
            failures.add(name);
        }
    }
}
