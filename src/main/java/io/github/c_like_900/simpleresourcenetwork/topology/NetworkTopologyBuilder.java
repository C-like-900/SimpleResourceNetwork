package io.github.c_like_900.simpleresourcenetwork.topology;

import io.github.c_like_900.simpleresourcenetwork.anchor.AnchorStatus;
import io.github.c_like_900.simpleresourcenetwork.anchor.NetworkAnchorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockBreakerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.BlockPlacerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.automation.TickAcceleratorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.block.CraftingCableBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.AutocraftTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CableBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ExportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorStatus;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.GasVaultBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gateway.GatewayMode;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorStatus;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.monitor.MonitorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.IChemicalStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.IFluidStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkNode;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkPoolNode;
import io.github.c_like_900.simpleresourcenetwork.network.INetworkStorageEndpoint;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.quarry.SpatialQuarryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.redstone.RedstoneBeaconBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.MatterProjectorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.schematic.SchematicLimits;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnControlMath;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnSuppressorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.spawncontrol.SpawnerModulatorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.teleport.QuantumPadBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Builds an on-demand {@link NetworkTopologySnapshot} directly from a {@link ControllerBlockEntity}'s live {@link
 * ResourceNetwork}. Zero per-tick server overhead; collapses cable runs into CAD conduit segments and calculates
 * accurate per-device FE/t consumption and live status telemetry.
 */
public final class NetworkTopologyBuilder {
    private static final int MAX_CRAFTING_CABLE_SCAN = 256;

    private NetworkTopologyBuilder() {}

    public static NetworkTopologySnapshot build(ControllerBlockEntity controller, int containerId) {
        if (controller == null || controller.getLevel() == null) {
            return new NetworkTopologySnapshot(
                    containerId,
                    Level.OVERWORLD.identifier().toString(),
                    BlockPos.ZERO,
                    false,
                    false,
                    0,
                    0,
                    0,
                    0,
                    List.of(Level.OVERWORLD.identifier().toString()),
                    List.of(),
                    List.of());
        }

        Level ctrlLevel = controller.getLevel();
        String ctrlDim = ctrlLevel.dimension().identifier().toString();
        BlockPos ctrlPos = controller.getBlockPos();
        ResourceNetwork network = controller.getNetwork();
        boolean netActive = network != null && network.isActive() && !controller.hasConflict();
        boolean hasConflict = controller.hasConflict();
        double drawerDiscount = controller.getDrawerEnergyDiscount();
        int totalDrain = controller.getLastDrain();
        int activeCrafts = network != null ? network.getActiveJobsMap().size() : 0;

        Set<String> dimensionOrder = new LinkedHashSet<>();
        dimensionOrder.add(ctrlDim);

        Map<String, Set<BlockPos>> devicesByDim = new LinkedHashMap<>();
        Map<String, Set<BlockPos>> cablesByDim = new LinkedHashMap<>();
        Map<String, Set<BlockPos>> craftingCablesByDim = new LinkedHashMap<>();
        Map<String, Level> levelsByDim = new HashMap<>();
        levelsByDim.put(ctrlDim, ctrlLevel);

        List<NetworkTopologySnapshot.TopologyNode> nodes = new ArrayList<>();
        Set<String> seenNodeKeys = new HashSet<>();
        List<WirelessTransceiverBlockEntity> transceivers = new ArrayList<>();
        List<BlockEntity> craftingCableSeeds = new ArrayList<>();

        int totalFunctional = 0;
        int totalCables = 0;

        // 1. Always add the Controller Core as node 0
        int nextId = 0;
        BlockState ctrlState = controller.getBlockState();
        String ctrlBlockId = BuiltInRegistries.BLOCK.getKey(ctrlState.getBlock()).toString();
        byte ctrlStatus =
                hasConflict
                        ? NetworkTopologySnapshot.STATUS_ERROR
                        : netActive ? NetworkTopologySnapshot.STATUS_ACTIVE : NetworkTopologySnapshot.STATUS_WARNING;
        String ctrlSummary =
                hasConflict
                        ? "Конфликт: в сети >1 контроллера!"
                        : String.format(
                                Locale.ROOT,
                                "%s · %,d / %,d FE",
                                netActive ? "Сеть активна" : "Нет энергии",
                                controller.getEnergyStorage().getEnergyStored(),
                                controller.getEnergyStorage().getMaxEnergyStored());
        nodes.add(
                new NetworkTopologySnapshot.TopologyNode(
                        nextId++,
                        ctrlDim,
                        ctrlPos,
                        ctrlBlockId,
                        ctrlState.getBlock().getName().getString(),
                        NetworkTopologySnapshot.CAT_CORE,
                        2,
                        ctrlStatus,
                        ctrlSummary,
                        encodeVisualFlags(ctrlState)));
        seenNodeKeys.add(ctrlDim + "|" + ctrlPos.asLong());
        devicesByDim.computeIfAbsent(ctrlDim, ignored -> new LinkedHashSet<>()).add(ctrlPos);
        totalFunctional++;

        // 2. Walk live connected network nodes
        if (network != null) {
            for (INetworkNode node : network.getAllNodesSnapshot()) {
                if (!(node instanceof BlockEntity be) || be.isRemoved() || be.getLevel() == null) {
                    continue;
                }
                Level nodeLevel = be.getLevel();
                String dim = nodeLevel.dimension().identifier().toString();
                BlockPos pos = be.getBlockPos();
                dimensionOrder.add(dim);
                levelsByDim.putIfAbsent(dim, nodeLevel);

                if (be instanceof CableBlockEntity) {
                    cablesByDim.computeIfAbsent(dim, ignored -> new LinkedHashSet<>()).add(pos);
                    totalCables++;
                    continue;
                }
                if (be instanceof ControllerBlockEntity) {
                    continue;
                }

                String key = dim + "|" + pos.asLong();
                if (!seenNodeKeys.add(key)) {
                    continue;
                }
                totalFunctional++;
                devicesByDim.computeIfAbsent(dim, ignored -> new LinkedHashSet<>()).add(pos);

                if (be instanceof WirelessTransceiverBlockEntity relay) {
                    transceivers.add(relay);
                }
                if (be instanceof CrafterBlockEntity || be instanceof PatternStorageBlockEntity) {
                    craftingCableSeeds.add(be);
                }

                if (nodes.size() < NetworkTopologySnapshot.MAX_NODES) {
                    nodes.add(describeDevice(nextId++, dim, be, netActive, drawerDiscount, network));
                }
            }
        }

        // 3. Discover Crafting Cables connected to Crafters & Pattern Storages
        for (BlockEntity seed : craftingCableSeeds) {
            Level seedLevel = seed.getLevel();
            if (seedLevel == null) {
                continue;
            }
            String dim = seedLevel.dimension().identifier().toString();
            Set<BlockPos> ccSet = craftingCablesByDim.computeIfAbsent(dim, ignored -> new LinkedHashSet<>());
            Queue<BlockPos> q = new ArrayDeque<>();
            for (Direction d : Direction.values()) {
                BlockPos nb = seed.getBlockPos().relative(d);
                if (seedLevel.isLoaded(nb)
                        && seedLevel.getBlockState(nb).getBlock() instanceof CraftingCableBlock
                        && ccSet.add(nb)) {
                    q.add(nb);
                }
            }
            while (!q.isEmpty() && ccSet.size() < MAX_CRAFTING_CABLE_SCAN) {
                BlockPos cur = q.poll();
                for (Direction d : Direction.values()) {
                    BlockPos nb = cur.relative(d);
                    if (seedLevel.isLoaded(nb)
                            && seedLevel.getBlockState(nb).getBlock() instanceof CraftingCableBlock
                            && ccSet.add(nb)) {
                        q.add(nb);
                    }
                }
            }
        }

        // 4. Build compressed physical conduit segments per dimension
        List<NetworkTopologySnapshot.TopologySegment> segments = new ArrayList<>();
        int remainingSegBudget = NetworkTopologySnapshot.MAX_SEGMENTS;
        for (String dim : dimensionOrder) {
            if (remainingSegBudget <= 0) {
                break;
            }
            Set<BlockPos> devPos = devicesByDim.getOrDefault(dim, Set.of());
            Set<BlockPos> cabPos = cablesByDim.getOrDefault(dim, Set.of());
            Set<BlockPos> craftCabPos = craftingCablesByDim.getOrDefault(dim, Set.of());
            List<NetworkTopologyCompression.Segment> compressed =
                    NetworkTopologyCompression.compress(devPos, cabPos, craftCabPos, remainingSegBudget);
            for (NetworkTopologyCompression.Segment seg : compressed) {
                segments.add(new NetworkTopologySnapshot.TopologySegment(dim, seg.from(), seg.to(), seg.kind()));
                remainingSegBudget--;
            }
        }

        // 5. Append wireless & cross-dimensional relay links
        Set<String> seenWireless = new HashSet<>();
        MinecraftServer server = ctrlLevel.getServer();
        for (WirelessTransceiverBlockEntity relay : transceivers) {
            if (segments.size() >= NetworkTopologySnapshot.MAX_SEGMENTS || relay.getLevel() == null) {
                break;
            }
            String fromDim = relay.getLevel().dimension().identifier().toString();
            BlockPos fromPos = relay.getBlockPos();
            for (var resolved : relay.resolveTargets(server)) {
                if (segments.size() >= NetworkTopologySnapshot.MAX_SEGMENTS) {
                    break;
                }
                String toDim = resolved.level().dimension().identifier().toString();
                BlockPos toPos = resolved.pos();
                if (fromDim.equals(toDim)) {
                    BlockPos lo = comparePos(fromPos, toPos) <= 0 ? fromPos : toPos;
                    BlockPos hi = lo == fromPos ? toPos : fromPos;
                    String key = fromDim + "|" + lo.asLong() + "|" + hi.asLong();
                    if (seenWireless.add(key)) {
                        segments.add(
                                new NetworkTopologySnapshot.TopologySegment(
                                        fromDim,
                                        lo,
                                        hi,
                                        relay.isDimensional()
                                                ? NetworkTopologySnapshot.EDGE_DIMENSIONAL
                                                : NetworkTopologySnapshot.EDGE_WIRELESS));
                    }
                } else {
                    // Mark cross-dimensional link endpoint as a short vertical portal antenna segment
                    String key = "DIM|" + fromDim + "|" + fromPos.asLong() + "|" + toDim;
                    if (seenWireless.add(key)) {
                        segments.add(
                                new NetworkTopologySnapshot.TopologySegment(
                                        fromDim, fromPos, fromPos.above(2), NetworkTopologySnapshot.EDGE_DIMENSIONAL));
                    }
                }
            }
        }

        return new NetworkTopologySnapshot(
                containerId,
                ctrlDim,
                ctrlPos,
                netActive,
                hasConflict,
                totalFunctional,
                totalCables,
                totalDrain,
                activeCrafts,
                new ArrayList<>(dimensionOrder),
                nodes,
                segments);
    }

    private static NetworkTopologySnapshot.TopologyNode describeDevice(
            int id, String dim, BlockEntity be, boolean netActive, double drawerDiscount, ResourceNetwork network) {
        BlockState state = be.getBlockState();
        String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        String label = state.getBlock().getName().getString();
        byte category = classifyCategory(be);
        int baseDrain =
                isStorageUpkeepNode(be)
                        ? Math.max(0, (int) Math.round(2.0 * (1.0 - Math.clamp(drawerDiscount, 0.0, 0.75))))
                        : 2;
        int extraDrain = 0;
        byte status = netActive ? NetworkTopologySnapshot.STATUS_OK : NetworkTopologySnapshot.STATUS_ERROR;
        String summary = netActive ? "Подключено к сети" : "Сеть неактивна";

        if (be instanceof BulkStorageBlockEntity bulk) {
            int used = 0;
            int activeSlots = bulk.getActiveSlots();
            for (int i = 0; i < activeSlots; i++) {
                if (bulk.getCellCount(i) > 0) {
                    used++;
                }
            }
            summary = String.format(Locale.ROOT, "Ячеек: %d/%d · %,d шт.", used, activeSlots, bulk.getTotalStored());
        } else if (be instanceof StorageDrawerBlockEntity drawer) {
            if (drawer.getStoredCount() > 0 && !drawer.getStoredResource().isEmpty()) {
                summary =
                        drawer.getStoredResource().toStack().getHoverName().getString()
                                + " · "
                                + drawer.getFormattedCount();
            } else {
                summary = "Пустой ящик";
            }
        } else if (be instanceof FluidDrawerBlockEntity fluid) {
            summary =
                    fluid.getStoredAmount() > 0
                            ? String.format(Locale.ROOT, "%,d / %,d мБ", fluid.getStoredAmount(), fluid.getCapacityMb())
                            : "Пустой резервуар";
        } else if (be instanceof FluidVaultBlockEntity vault) {
            summary = String.format(Locale.ROOT, "%,d мБ · %d ячеек", vault.getTotalStoredMb(), vault.getActiveSlots());
        } else if (be instanceof GasDrawerBlockEntity gas) {
            summary =
                    gas.getStoredAmount() > 0
                            ? String.format(Locale.ROOT, "%,d / %,d мБ", gas.getStoredAmount(), gas.getCapacityMb())
                            : "Пустой газобаллон";
        } else if (be instanceof GasVaultBlockEntity gVault) {
            summary =
                    String.format(Locale.ROOT, "%,d мБ · %d ячеек", gVault.getTotalStoredMb(), gVault.getActiveSlots());
        } else if (be instanceof EnergyCellBlockEntity cell) {
            int pct = cell.getCapacity() > 0 ? (int) ((cell.getStoredEnergy() * 100L) / cell.getCapacity()) : 0;
            summary = String.format(Locale.ROOT, "Заряд: %d%% (%,d FE)", pct, cell.getStoredEnergy());
        } else if (be instanceof XpObeliskBlockEntity xp) {
            summary = String.format(Locale.ROOT, "Опыт: %,d / %,d XP", xp.getStoredXp(), xp.getCapacity());
        } else if (be instanceof SourceVesselBlockEntity src) {
            summary = String.format(Locale.ROOT, "Исток: %,d / %,d", src.getStoredSource(), src.getCapacity());
        } else if (be instanceof SoulPhylacteryBlockEntity soul) {
            summary = String.format(Locale.ROOT, "Души: %,d / %,d", soul.getStoredSouls(), soul.getCapacity());
        } else if (be instanceof MatterSynthesizerBlockEntity synth) {
            GeneratorStatus gs = synth.getStatus();
            if (synth.isPaused() || gs == GeneratorStatus.PAUSED) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = "На паузе";
            } else if (gs == GeneratorStatus.READY) {
                status = NetworkTopologySnapshot.STATUS_ACTIVE;
                extraDrain = Math.max(0, synth.getEnergyPerItem() / 20);
                summary = "Синтезирует ресурс";
            } else if (gs == GeneratorStatus.NO_ENERGY) {
                status = NetworkTopologySnapshot.STATUS_ERROR;
                summary = "Недостаточно энергии FE";
            } else if (gs == GeneratorStatus.OUTPUT_FULL) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = "Выходной слот заполнен";
            } else if (gs == GeneratorStatus.COLLECTING) {
                summary = "Изучение образца";
            } else {
                summary = "Ожидание образца";
            }
        } else if (be instanceof AntimatterCondenserBlockEntity cond) {
            if (cond.isPaused()) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = "На паузе";
            } else {
                status = netActive ? NetworkTopologySnapshot.STATUS_ACTIVE : NetworkTopologySnapshot.STATUS_ERROR;
                summary = "Конденсация антиматерии";
            }
        } else if (be instanceof QuantumDeconstructorBlockEntity dec) {
            DeconstructorStatus ds = dec.getStatus();
            if (ds == DeconstructorStatus.WORKING) {
                status = NetworkTopologySnapshot.STATUS_ACTIVE;
                extraDrain = Math.max(1, dec.getEnergyPerOperation() / Math.max(1, dec.getCycleTicks()));
                summary = "Разбирает · КПД " + dec.getEfficiencyPercent() + "%";
            } else if (ds == DeconstructorStatus.NO_ENERGY || ds == DeconstructorStatus.NO_NETWORK) {
                status = NetworkTopologySnapshot.STATUS_ERROR;
                summary = ds.label();
            } else if (ds == DeconstructorStatus.PAUSED
                    || ds == DeconstructorStatus.OUTPUT_FULL
                    || ds == DeconstructorStatus.UNSUPPORTED
                    || ds == DeconstructorStatus.NEED_XP_UPGRADE) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = ds.label();
            } else {
                summary = "Ожидание · КПД " + dec.getEfficiencyPercent() + "%";
            }
        } else if (be instanceof MatterProjectorBlockEntity proj) {
            int pStatus = proj.getStatus();
            if (pStatus == MatterProjectorBlockEntity.STATUS_BUILDING) {
                status = NetworkTopologySnapshot.STATUS_ACTIVE;
                extraDrain = SchematicLimits.energyPerBlock(proj.getSpeedLevel());
                summary = String.format(Locale.ROOT, "Строит: %d / %d", proj.getPlacedCount(), proj.getTotalCount());
            } else if (pStatus == MatterProjectorBlockEntity.STATUS_OUT_OF_RANGE
                    || pStatus == MatterProjectorBlockEntity.STATUS_TILING_LOCKED) {
                status = NetworkTopologySnapshot.STATUS_ERROR;
                summary = proj.getStatusDetail().isEmpty() ? "Ошибка проекции" : proj.getStatusDetail();
            } else if (pStatus == MatterProjectorBlockEntity.STATUS_PAUSED
                    || pStatus == MatterProjectorBlockEntity.STATUS_WAITING_RESOURCES
                    || pStatus == MatterProjectorBlockEntity.STATUS_WAITING_ENERGY) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = proj.getStatusDetail().isEmpty() ? "На паузе" : proj.getStatusDetail();
            } else if (pStatus == MatterProjectorBlockEntity.STATUS_COMPLETED) {
                summary = "Постройка завершена (" + proj.getTotalCount() + " бл.)";
            } else {
                summary =
                        proj.getBlueprintData().hasSchematic()
                                ? "Чертёж: " + proj.getBlueprintData().schematicName()
                                : "Без чертежа";
            }
        } else if (be instanceof NetworkAnchorBlockEntity anchor) {
            AnchorStatus as = anchor.computeStatus();
            extraDrain = network.getAnchorDrain();
            if (as == AnchorStatus.ACTIVE) {
                status = NetworkTopologySnapshot.STATUS_ACTIVE;
                summary = "Удерживает чанки сети";
            } else if (as == AnchorStatus.CONFLICT || as == AnchorStatus.NO_POWER || as == AnchorStatus.NO_NETWORK) {
                status = NetworkTopologySnapshot.STATUS_ERROR;
                summary = as.label();
            } else {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = as.label();
            }
        } else if (be instanceof NetworkGatewayBlockEntity gw) {
            extraDrain = 16;
            GatewayMode mode =
                    gw.getBlockState()
                                    .hasProperty(
                                            io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlock.MODE)
                            ? gw.getBlockState()
                                    .getValue(
                                            io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlock.MODE)
                            : GatewayMode.EXTRACT;
            summary = mode == GatewayMode.EXTRACT ? "Режим: Выдача из сети" : "Режим: Приём в сеть";
        } else if (be instanceof WirelessTransceiverBlockEntity relay) {
            int links = relay.getTargets().size();
            if (relay.getLevel() != null) {
                for (var resolved : relay.resolveTargets(relay.getLevel().getServer())) {
                    var target =
                            new WirelessTransceiverBlockEntity.TargetLink(resolved.level().dimension(), resolved.pos());
                    extraDrain += Math.max(1, relay.getDrainForLink(target) / 2);
                }
            }
            if (links == 0) {
                status = NetworkTopologySnapshot.STATUS_WARNING;
                summary = "Не связан ни с одним ретранслятором";
            } else {
                status = netActive ? NetworkTopologySnapshot.STATUS_ACTIVE : NetworkTopologySnapshot.STATUS_ERROR;
                summary = (relay.isDimensional() ? "Межпростр. · " : "Беспроводной · ") + "связей: " + links;
            }
        } else if (be instanceof CrafterBlockEntity crafter) {
            int patterns = 0;
            for (int i = 0; i < crafter.getPatternInventory().getSlots(); i++) {
                if (!crafter.getPatternInventory().getStackInSlot(i).isEmpty()) {
                    patterns++;
                }
            }
            summary = "Шаблонов: " + patterns;
        } else if (be instanceof PatternStorageBlockEntity ps) {
            int patterns = 0;
            for (int i = 0; i < ps.getInventory().getSlots(); i++) {
                if (!ps.getInventory().getStackInSlot(i).isEmpty()) {
                    patterns++;
                }
            }
            summary = "Хранит шаблонов: " + patterns;
        } else if (be instanceof MonitorBlockEntity mon) {
            summary = "Экран " + mon.getPanelWidth() + "×" + mon.getPanelHeight();
        } else if (be instanceof RedstoneBeaconBlockEntity beacon) {
            boolean powered = beacon.isEffectivelyPowered();
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : powered ? NetworkTopologySnapshot.STATUS_ACTIVE : NetworkTopologySnapshot.STATUS_OK;
            summary = beacon.describeForTopology();
        } else if (be instanceof QuantumPadBlockEntity pad) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : pad.isLinked()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = pad.describeForTopology();
        } else if (be instanceof PotionDiffuserBlockEntity diffuser) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : diffuser.isActive()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = diffuser.describeForTopology();
        } else if (be instanceof SpawnSuppressorBlockEntity sup) {
            extraDrain = sup.getEnergyDrainPerTick();
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : sup.isSuppressionActive()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary =
                    "Радиус "
                            + sup.getConfig().radius()
                            + " бл. · "
                            + SpawnControlMath.filterLabel(sup.getConfig().filterMode());
        } else if (be instanceof SpawnerModulatorBlockEntity mod) {
            boolean hasWarn = !mod.getWarningText().isEmpty();
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : hasWarn
                                    ? NetworkTopologySnapshot.STATUS_WARNING
                                    : mod.isActive()
                                            ? NetworkTopologySnapshot.STATUS_ACTIVE
                                            : NetworkTopologySnapshot.STATUS_OK;
            summary =
                    hasWarn
                            ? mod.getWarningText()
                            : ("Спавнер: " + (mod.getLastMobName().isEmpty() ? "—" : mod.getLastMobName()));
        } else if (be instanceof TickAcceleratorBlockEntity accel) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : accel.isActive()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = accel.describeForTopology();
        } else if (be instanceof BlockPlacerBlockEntity placer) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : placer.isActive()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = placer.describeForTopology();
        } else if (be instanceof BlockBreakerBlockEntity breaker) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : breaker.isActive()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = breaker.describeForTopology();
        } else if (be instanceof SpatialQuarryBlockEntity quarry) {
            status =
                    !netActive
                            ? NetworkTopologySnapshot.STATUS_ERROR
                            : quarry.isRunning()
                                    ? NetworkTopologySnapshot.STATUS_ACTIVE
                                    : NetworkTopologySnapshot.STATUS_OK;
            summary = quarry.describeForTopology();
        }

        return new NetworkTopologySnapshot.TopologyNode(
                id,
                dim,
                be.getBlockPos(),
                blockId,
                label,
                category,
                baseDrain + extraDrain,
                status,
                summary,
                encodeVisualFlags(state));
    }

    private static byte encodeVisualFlags(BlockState state) {
        int facing = NetworkTopologySnapshot.TopologyNode.FACING_NONE;
        if (state.hasProperty(BlockStateProperties.FACING)) {
            facing = state.getValue(BlockStateProperties.FACING).get3DDataValue() & 0x07;
        } else if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING).get3DDataValue() & 0x07;
        }
        boolean lit =
                (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT))
                        || (state.hasProperty(BlockStateProperties.POWERED)
                                && state.getValue(BlockStateProperties.POWERED));
        return (byte) (facing | (lit ? NetworkTopologySnapshot.TopologyNode.FLAG_LIT : 0));
    }

    private static byte classifyCategory(BlockEntity be) {
        if (be instanceof ControllerBlockEntity) {
            return NetworkTopologySnapshot.CAT_CORE;
        }
        if (isStorageUpkeepNode(be)) {
            return NetworkTopologySnapshot.CAT_STORAGE;
        }
        if (be instanceof CrafterBlockEntity
                || be instanceof PatternStorageBlockEntity
                || be instanceof PatternTerminalBlockEntity
                || be instanceof AutocraftTerminalBlockEntity) {
            return NetworkTopologySnapshot.CAT_CRAFTING;
        }
        if (be instanceof StorageBusBlockEntity
                || be instanceof ImportBusBlockEntity
                || be instanceof ExportBusBlockEntity
                || be instanceof InterfaceBlockEntity) {
            return NetworkTopologySnapshot.CAT_BUS;
        }
        if (be instanceof MatterSynthesizerBlockEntity
                || be instanceof AntimatterCondenserBlockEntity
                || be instanceof MatterProjectorBlockEntity
                || be instanceof QuantumDeconstructorBlockEntity
                || be instanceof TickAcceleratorBlockEntity
                || be instanceof BlockPlacerBlockEntity
                || be instanceof BlockBreakerBlockEntity
                || be instanceof SpatialQuarryBlockEntity) {
            return NetworkTopologySnapshot.CAT_MACHINE;
        }
        if (be instanceof WirelessTransceiverBlockEntity || be instanceof NetworkGatewayBlockEntity) {
            return NetworkTopologySnapshot.CAT_RELAY;
        }
        return NetworkTopologySnapshot.CAT_INFRA;
    }

    private static boolean isStorageUpkeepNode(BlockEntity be) {
        return be instanceof INetworkStorageEndpoint
                || be instanceof IFluidStorageNode
                || be instanceof IChemicalStorageNode
                || be instanceof INetworkPoolNode;
    }

    private static int comparePos(BlockPos a, BlockPos b) {
        int c = Integer.compare(a.getX(), b.getX());
        if (c != 0) {
            return c;
        }
        c = Integer.compare(a.getY(), b.getY());
        if (c != 0) {
            return c;
        }
        return Integer.compare(a.getZ(), b.getZ());
    }
}
