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
    private static final Map<ResourceNetwork, Sample> CACHE = new WeakHashMap<>();
    private MonitorSamples() {}

    static MonitorSnapshot collect(ResourceNetwork network, MonitorSettings settings) {
        ControllerBlockEntity controller = network.getController();
        if (controller == null || controller.isRemoved()) return MonitorSnapshot.offline("Контроллер недоступен");
        String status = controller.hasConflict() ? "Конфликт контроллеров"
                : network.isActive() ? "Сеть активна" : "Нет энергии";
        if (!network.isActive() || controller.hasConflict()) return MonitorSnapshot.offline(status);
        long now = network.getLevel().getGameTime();
        Sample sample = CACHE.get(network);
        if (sample == null || now - sample.time() >= 20 || now < sample.time()) {
            sample = new Sample(now, new HashMap<>(), List.copyOf(network.getActiveCraftJobs()));
            CACHE.put(network, sample);
        }
        List<ActiveCraftRecord> jobs = sample.jobs();
        Map<Integer, ActiveCraftRecord> roots = new LinkedHashMap<>();
        for (ActiveCraftRecord job : jobs) roots.putIfAbsent(job.jobId(), job);
        long total = roots.values().stream().mapToLong(r -> Math.max(0, r.rootTotal())).sum();
        long remaining = roots.values().stream().mapToLong(r -> Math.max(0, r.rootRemaining())).sum();
        long queued = jobs.stream().filter(j -> j.status() == ActiveCraftRecord.STATUS_QUEUED).count();
        float progress = total == 0 ? 0 : Math.clamp(1f - (float) remaining / total, 0, 1);
        List<MonitorSnapshot.Row> rows = new ArrayList<>();
        for (MonitorSettings.Widget w : settings.widgets()) {
            String label = w.label();
            String value;
            String detail = "";
            float ratio = 0;
            String icon = w.item();
            switch (w.source()) {
                case MonitorSettings.ENERGY -> {
                    if (label.isEmpty()) label = "Энергия";
                    int stored = controller.getEnergyStorage().getEnergyStored();
                    int capacity = controller.getEnergyStorage().getMaxEnergyStored();
                    value = compact(stored) + " / " + compact(capacity) + " FE";
                    detail = String.format(Locale.ROOT, "%,d / %,d FE", stored, capacity);
                    ratio = capacity > 0 ? Math.clamp((float) stored / capacity, 0, 1) : 0;
                }
                case MonitorSettings.ITEM -> {
                    // An empty item label is localized by the receiving client from the icon ID.
                    long count = sample.items().computeIfAbsent(w.item(), id -> {
                        Identifier parsed = Identifier.tryParse(id);
                        return parsed == null ? 0L : network.getMonitorItemCount(parsed);
                    });
                    value = String.format(Locale.ROOT, "%,d", count);
                    ratio = Math.clamp((float) count / w.target(), 0, 1);
                }
                case MonitorSettings.DEVICES -> {
                    if (label.isEmpty()) label = "Устройства";
                    value = Integer.toString(network.getFunctionalNodeCount());
                    ratio = Math.clamp((float) network.getFunctionalNodeCount() / w.target(), 0, 1);
                }
                case MonitorSettings.CRAFTS -> {
                    if (label.isEmpty()) label = "Заказы";
                    value = Integer.toString(roots.size());
                    if (w.style() == MonitorSettings.LIST && !roots.isEmpty()) {
                        int shown = 0;
                        for (ActiveCraftRecord r : roots.values()) {
                            if (shown++ >= 3 || rows.size() >= 15) break;
                            rows.add(new MonitorSnapshot.Row("",
                                    (r.rootTotal() - r.rootRemaining()) + "/" + r.rootTotal(),
                                    BuiltInRegistries.ITEM.getKey(r.rootOutput().getItem()).toString(),
                                    r.rootTotal() > 0 ? Math.clamp(1f - (float) r.rootRemaining() / r.rootTotal(), 0, 1) : 0,
                                    MonitorSettings.LIST));
                        }
                        continue;
                    }
                    value += " / очередь: " + queued;
                    ratio = progress;
                }
                case MonitorSettings.QUEUE -> {
                    if (label.isEmpty()) label = "Очередь";
                    value = Long.toString(queued);
                    ratio = Math.clamp((float) queued / w.target(), 0, 1);
                }
                case MonitorSettings.PROGRESS -> {
                    if (label.isEmpty()) label = "Автокрафт";
                    ratio = progress;
                    value = total == 0 ? "Нет заданий" : Math.round(progress * 100) + "%";
                }
                case MonitorSettings.CAPACITY -> {
                    if (label.isEmpty()) label = "Ёмкость";
                    int capacity = controller.getEnergyStorage().getMaxEnergyStored();
                    value = compact(capacity) + " FE";
                    detail = String.format(Locale.ROOT, "%,d FE", capacity);
                    ratio = Math.clamp((float) capacity / w.target(), 0, 1);
                }
                case MonitorSettings.DRAIN -> {
                    if (label.isEmpty()) label = "Расход";
                    value = compact(controller.getLastDrain()) + " FE/t";
                    detail = controller.getLastDrain() + " FE/t";
                    ratio = Math.clamp((float) controller.getLastDrain() / w.target(), 0, 1);
                }
                default -> {
                    if (label.isEmpty()) label = "Состояние";
                    value = status;
                    ratio = 1;
                }
            }
            if (rows.size() < 16) rows.add(new MonitorSnapshot.Row(label, value, icon, ratio, w.style(), detail.isEmpty() ? value : detail));
        }
        return new MonitorSnapshot(status, true, rows);
    }

    static String itemName(String value) {
        Identifier id = Identifier.tryParse(value);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id) ? "Неизвестный предмет"
                : new ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName().getString();
    }

    private static String compact(long value) {
        if (value >= 1_000_000_000) return String.format(Locale.ROOT, "%.2fG", value / 1_000_000_000d);
        if (value >= 1_000_000) return String.format(Locale.ROOT, "%.2fM", value / 1_000_000d);
        if (value >= 10_000) return String.format(Locale.ROOT, "%.1fk", value / 1_000d);
        return Long.toString(value);
    }
}
