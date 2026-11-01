package io.github.c_like_900.simpleresourcenetwork.monitor;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.network.payload.ActiveCraftRecord;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** One inventory/job scan per network per second, shared by all of its monitor panels. */
final class MonitorSamples {
    private record Sample(long time, Map<String, Long> items, List<ActiveCraftRecord> jobs) {}

    private static final int CACHE_LIFETIME_TICKS = 20;
    private static final int MAX_LISTED_JOBS = 3;
    private static final int PERCENT_FACTOR = 100;
    private static final Map<ResourceNetwork, Sample> CACHE = new WeakHashMap<>();

    private MonitorSamples() {}

    static MonitorSnapshot collect(ResourceNetwork network, MonitorSettings settings) {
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
            sample = new Sample(currentGameTime, new HashMap<>(), List.copyOf(network.getActiveCraftJobs()));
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

    static String itemName(String value) {
        Identifier id = Identifier.tryParse(value);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id)
                ? "Неизвестный предмет"
                : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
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
