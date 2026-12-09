package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpMath;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFeature;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/** One inventory/job scan per network per second, shared by all of its monitor panels. */
public final class MonitorSamples {
    public static final String FLUID_ICON_PREFIX = "fluid:";
    public static final String CHEMICAL_ICON_PREFIX = "chemical:";

    private record Sample(
            long time,
            Map<String, Long> items,
            Map<String, Long> fluids,
            Map<String, Long> chemicals,
            List<ActiveCraftRecord> jobs) {}

    private static final int CACHE_LIFETIME_TICKS = 20;
    private static final int MAX_LISTED_JOBS = 3;
    private static final int PERCENT_FACTOR = 100;
    private static final double MILLIBUCKETS_PER_BUCKET = 1_000.0;
    private static final double SOURCE_PER_JAR = 10_000.0;
    private static final Map<ResourceNetwork, Sample> CACHE = new WeakHashMap<>();

    private MonitorSamples() {}

    public static MonitorSnapshot collect(ResourceNetwork network, MonitorSettings settings) {
        ControllerBlockEntity controller = network.getController();
        if (controller == null || controller.isRemoved()) {
            return MonitorSnapshot.offline("Контроллер недоступен");
        }
        String status =
                controller.hasConflict()
                        ? "Конфликт контроллеров"
                        : network.isActive() ? "Сеть активна" : "Нет энергии";
        if (!network.isActive() || controller.hasConflict()) {
            return MonitorSnapshot.offline(status);
        }
        long currentGameTime = network.getLevel().getGameTime();
        Sample sample = CACHE.get(network);
        if (sample == null
                || currentGameTime - sample.time() >= CACHE_LIFETIME_TICKS
                || currentGameTime < sample.time()) {
            sample =
                    new Sample(
                            currentGameTime,
                            new HashMap<>(),
                            new HashMap<>(),
                            new HashMap<>(),
                            List.copyOf(network.getActiveCraftJobs()));
            CACHE.put(network, sample);
        }
        List<ActiveCraftRecord> jobs = sample.jobs();
        Map<Integer, ActiveCraftRecord> rootJobs = new LinkedHashMap<>();
        for (ActiveCraftRecord job : jobs) {
            rootJobs.putIfAbsent(job.jobId(), job);
        }
        long totalCraftCount = rootJobs.values().stream().mapToLong(rootJob -> Math.max(0, rootJob.rootTotal())).sum();
        long remainingCraftCount =
                rootJobs.values().stream().mapToLong(rootJob -> Math.max(0, rootJob.rootRemaining())).sum();
        long queued = jobs.stream().filter(job -> job.status() == ActiveCraftRecord.STATUS_QUEUED).count();
        float progress =
                totalCraftCount == 0 ? 0 : Math.clamp(1f - (float) remainingCraftCount / totalCraftCount, 0, 1);
        List<MonitorSnapshot.Row> rows = new ArrayList<>();
        for (MonitorSettings.Widget widget : settings.widgets()) {
            String label = widget.label();
            String value;
            String detail = "";
            float ratio = 0;
            String icon = widget.item();
            switch (widget.source()) {
                case MonitorSettings.ENERGY -> {
                    if (label.isEmpty()) {
                        label = "Энергия";
                    }
                    int stored = controller.getEnergyStorage().getEnergyStored();
                    int capacity = controller.getEnergyStorage().getMaxEnergyStored();
                    value = compact(stored) + " / " + compact(capacity) + " FE";
                    detail = String.format(Locale.ROOT, "%,d / %,d FE", stored, capacity);
                    ratio = capacity > 0 ? Math.clamp((float) stored / capacity, 0, 1) : 0;
                }
                case MonitorSettings.ITEM -> {
                    // An empty item label is localized by the receiving client from the icon ID.
                    long count =
                            sample.items()
                                    .computeIfAbsent(
                                            widget.item(),
                                            id -> {
                                                Identifier parsed = Identifier.tryParse(id);
                                                return parsed == null ? 0L : network.getMonitorItemCount(parsed);
                                            });
                    value = String.format(Locale.ROOT, "%,d", count);
                    ratio = Math.clamp((float) count / widget.target(), 0, 1);
                }
                case MonitorSettings.DEVICES -> {
                    if (label.isEmpty()) {
                        label = "Устройства";
                    }
                    value = Integer.toString(network.getFunctionalNodeCount());
                    ratio = Math.clamp((float) network.getFunctionalNodeCount() / widget.target(), 0, 1);
                }
                case MonitorSettings.CRAFTS -> {
                    if (label.isEmpty()) {
                        label = "Заказы";
                    }
                    value = Integer.toString(rootJobs.size());
                    if (widget.style() == MonitorSettings.LIST && !rootJobs.isEmpty()) {
                        int shown = 0;
                        for (ActiveCraftRecord rootJob : rootJobs.values()) {
                            if (shown++ >= MAX_LISTED_JOBS || rows.size() >= MonitorSnapshot.MAX_ROWS - 1) {
                                break;
                            }
                            rows.add(
                                    new MonitorSnapshot.Row(
                                            "",
                                            (rootJob.rootTotal() - rootJob.rootRemaining()) + "/" + rootJob.rootTotal(),
                                            BuiltInRegistries.ITEM.getKey(rootJob.rootOutput().getItem()).toString(),
                                            rootJob.rootTotal() > 0
                                                    ? Math.clamp(
                                                            1f - (float) rootJob.rootRemaining() / rootJob.rootTotal(),
                                                            0,
                                                            1)
                                                    : 0,
                                            MonitorSettings.LIST));
                        }
                        continue;
                    }
                    value += " / очередь: " + queued;
                    ratio = progress;
                }
                case MonitorSettings.QUEUE -> {
                    if (label.isEmpty()) {
                        label = "Очередь";
                    }
                    value = Long.toString(queued);
                    ratio = Math.clamp((float) queued / widget.target(), 0, 1);
                }
                case MonitorSettings.PROGRESS -> {
                    if (label.isEmpty()) {
                        label = "Автокрафт";
                    }
                    ratio = progress;
                    value = totalCraftCount == 0 ? "Нет заданий" : Math.round(progress * PERCENT_FACTOR) + "%";
                }
                case MonitorSettings.CAPACITY -> {
                    if (label.isEmpty()) {
                        label = "Ёмкость";
                    }
                    int capacity = controller.getEnergyStorage().getMaxEnergyStored();
                    value = compact(capacity) + " FE";
                    detail = String.format(Locale.ROOT, "%,d FE", capacity);
                    ratio = Math.clamp((float) capacity / widget.target(), 0, 1);
                }
                case MonitorSettings.DRAIN -> {
                    if (label.isEmpty()) {
                        label = "Расход";
                    }
                    value = compact(controller.getLastDrain()) + " FE/t";
                    detail = controller.getLastDrain() + " FE/t";
                    ratio = Math.clamp((float) controller.getLastDrain() / widget.target(), 0, 1);
                }
                case MonitorSettings.FLUID -> {
                    // An empty fluid label is localized on the client from the prefixed fluid icon ID.
                    long amount =
                            sample.fluids()
                                    .computeIfAbsent(
                                            widget.item(),
                                            id -> {
                                                Identifier parsed = Identifier.tryParse(id);
                                                return parsed == null ? 0L : network.getMonitorFluidAmount(parsed);
                                            });
                    value = FluidFormat.formatAmount(amount);
                    detail = String.format(Locale.ROOT, "%,d mB (%s)", amount, value);
                    ratio = Math.clamp((float) ((double) amount / (widget.target() * MILLIBUCKETS_PER_BUCKET)), 0f, 1f);
                    icon = FLUID_ICON_PREFIX + widget.item();
                }
                case MonitorSettings.TOTAL_ENERGY -> {
                    if (label.isEmpty()) {
                        label = "Вся энергия";
                    }
                    ResourceNetwork.PoolSummary energyPool = network.getPoolSummary(NetworkPoolType.ENERGY);
                    long stored = addSaturated(controller.getEnergyStorage().getEnergyStored(), energyPool.stored());
                    long capacity =
                            addSaturated(controller.getEnergyStorage().getMaxEnergyStored(), energyPool.capacity());
                    value = compact(stored) + " / " + compact(capacity) + " FE";
                    detail =
                            String.format(
                                    Locale.ROOT, "%,d / %,d FE (ячеек: %d)", stored, capacity, energyPool.nodeCount());
                    ratio = capacity > 0 ? Math.clamp((float) ((double) stored / (double) capacity), 0f, 1f) : 0f;
                }
                case MonitorSettings.EXPERIENCE -> {
                    if (label.isEmpty()) {
                        label = "Опыт";
                    }
                    ResourceNetwork.PoolSummary xpPool = network.getPoolSummary(NetworkPoolType.EXPERIENCE);
                    int levels = XpMath.levelForXp(xpPool.stored());
                    value = levels + " ур. (" + compact(xpPool.stored()) + " XP)";
                    detail =
                            String.format(
                                    Locale.ROOT, "%d ур. · %,d / %,d XP", levels, xpPool.stored(), xpPool.capacity());
                    ratio =
                            xpPool.capacity() > 0
                                    ? Math.clamp(
                                            (float) ((double) xpPool.stored() / (double) xpPool.capacity()), 0f, 1f)
                                    : 0f;
                }
                case MonitorSettings.SOURCE -> {
                    if (label.isEmpty()) {
                        label = "Исток";
                    }
                    ResourceNetwork.PoolSummary sourcePool = network.getPoolSummary(NetworkPoolType.SOURCE);
                    value = compact(sourcePool.stored()) + " / " + compact(sourcePool.capacity());
                    detail =
                            String.format(
                                    Locale.ROOT,
                                    "%,d / %,d Source (%.1f кувш.)",
                                    sourcePool.stored(),
                                    sourcePool.capacity(),
                                    sourcePool.stored() / SOURCE_PER_JAR);
                    ratio =
                            sourcePool.capacity() > 0
                                    ? Math.clamp(
                                            (float) ((double) sourcePool.stored() / (double) sourcePool.capacity()),
                                            0f,
                                            1f)
                                    : 0f;
                }
                case MonitorSettings.SOULS -> {
                    if (label.isEmpty()) {
                        label = "Души";
                    }
                    ResourceNetwork.PoolSummary soulPool = network.getPoolSummary(NetworkPoolType.SOULS);
                    value = compact(soulPool.stored()) + " / " + compact(soulPool.capacity());
                    detail = String.format(Locale.ROOT, "%,d / %,d душ", soulPool.stored(), soulPool.capacity());
                    ratio =
                            soulPool.capacity() > 0
                                    ? Math.clamp(
                                            (float) ((double) soulPool.stored() / (double) soulPool.capacity()), 0f, 1f)
                                    : 0f;
                }
                case MonitorSettings.GAS -> {
                    // An empty gas label is localized on the client from the prefixed chemical icon ID.
                    long amount =
                            sample.chemicals()
                                    .computeIfAbsent(
                                            widget.item(),
                                            id -> {
                                                Identifier parsed = Identifier.tryParse(id);
                                                return parsed == null ? 0L : network.getMonitorChemicalAmount(parsed);
                                            });
                    value = GasFormat.formatAmount(amount);
                    detail = String.format(Locale.ROOT, "%,d mB (%s)", amount, value);
                    ratio = Math.clamp((float) ((double) amount / (widget.target() * MILLIBUCKETS_PER_BUCKET)), 0f, 1f);
                    icon = CHEMICAL_ICON_PREFIX + widget.item();
                }
                default -> {
                    if (label.isEmpty()) {
                        label = "Состояние";
                    }
                    value = status;
                    ratio = 1;
                }
            }
            if (rows.size() < MonitorSnapshot.MAX_ROWS) {
                rows.add(
                        new MonitorSnapshot.Row(
                                label, value, icon, ratio, widget.style(), detail.isEmpty() ? value : detail));
            }
        }
        return new MonitorSnapshot(status, true, rows);
    }

    public static String itemName(String value) {
        Identifier id = Identifier.tryParse(value);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id)
                ? "Неизвестный предмет"
                : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
    }

    public static String fluidName(String value) {
        Identifier id = Identifier.tryParse(value);
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) {
            return "Неизвестная жидкость";
        }
        Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
        if (fluid == Fluids.EMPTY) {
            return "Неизвестная жидкость";
        }
        return FluidResource.of(fluid).getHoverName().getString();
    }

    public static String chemicalName(String value) {
        ChemicalResource resource = ChemicalResource.of(value);
        return resource.isEmpty() ? "Неизвестный газ" : resource.getHoverName().getString();
    }

    public static String displayName(String iconId) {
        if (iconId != null && iconId.startsWith(FLUID_ICON_PREFIX)) {
            return fluidName(iconId.substring(FLUID_ICON_PREFIX.length()));
        }
        if (iconId != null && iconId.startsWith(CHEMICAL_ICON_PREFIX)) {
            return chemicalName(iconId.substring(CHEMICAL_ICON_PREFIX.length()));
        }
        return itemName(iconId == null ? "" : iconId);
    }

    public static ItemStack iconStack(String iconId) {
        if (iconId == null || iconId.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (iconId.startsWith(FLUID_ICON_PREFIX)) {
            return fluidIconStack(iconId.substring(FLUID_ICON_PREFIX.length()));
        }
        if (iconId.startsWith(CHEMICAL_ICON_PREFIX)) {
            return chemicalIconStack(iconId.substring(CHEMICAL_ICON_PREFIX.length()));
        }
        Identifier id = Identifier.tryParse(iconId);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id)
                ? ItemStack.EMPTY
                : new ItemStack(BuiltInRegistries.ITEM.getValue(id));
    }

    public static ItemStack chemicalIconStack(String chemicalId) {
        ChemicalResource resource = ChemicalResource.of(chemicalId);
        return resource.isEmpty() ? ItemStack.EMPTY : new ItemStack(GasFeature.DRAWER_ITEM.get());
    }

    public static ItemStack fluidIconStack(String fluidId) {
        Identifier id = Identifier.tryParse(fluidId);
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) {
            return ItemStack.EMPTY;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
        if (fluid == Fluids.EMPTY) {
            return ItemStack.EMPTY;
        }
        Item bucket = fluid.getBucket();
        if (bucket != Items.AIR) {
            return new ItemStack(bucket);
        }
        return new ItemStack(FluidFeature.DRAWER_ITEM.get());
    }

    private static long addSaturated(long a, long b) {
        if (b <= 0L) {
            return a;
        }
        return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b;
    }

    private static String compact(long value) {
        if (value >= 1_000_000_000) {
            return String.format(Locale.ROOT, "%.2fG", value / 1_000_000_000d);
        }
        if (value >= 1_000_000) {
            return String.format(Locale.ROOT, "%.2fM", value / 1_000_000d);
        }
        if (value >= 10_000) {
            return String.format(Locale.ROOT, "%.1fk", value / 1_000d);
        }
        return Long.toString(value);
    }
}
