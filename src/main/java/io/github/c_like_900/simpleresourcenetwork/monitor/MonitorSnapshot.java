package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Small presentation-only sample; no ResourceNetwork references reach the render thread. */
public record MonitorSnapshot(String status, boolean active, List<Row> rows) {
    public static final int MAX_ROWS = 16;

    public record Row(String label, String value, String item, float progress, int style, String detail) {
        public static final Codec<Row> CODEC =
                RecordCodecBuilder.create(
                        i ->
                                i.group(
                                                Codec.STRING.fieldOf("label").forGetter(Row::label),
                                                Codec.STRING.fieldOf("value").forGetter(Row::value),
                                                Codec.STRING.fieldOf("item").forGetter(Row::item),
                                                Codec.FLOAT.fieldOf("progress").forGetter(Row::progress),
                                                Codec.INT.fieldOf("style").forGetter(Row::style),
                                                Codec.STRING.optionalFieldOf("detail", "").forGetter(Row::detail))
                                        .apply(i, Row::new));

        public Row(String label, String value, String item, float progress, int style) {
            this(label, value, item, progress, style, value);
        }
    }

    public static final Codec<MonitorSnapshot> CODEC =
            RecordCodecBuilder.create(
                    i ->
                            i.group(
                                            Codec.STRING.fieldOf("status").forGetter(MonitorSnapshot::status),
                                            Codec.BOOL.fieldOf("active").forGetter(MonitorSnapshot::active),
                                            Row.CODEC
                                                    .listOf()
                                                    .validate(
                                                            rows ->
                                                                    rows.size() <= MAX_ROWS
                                                                            ? DataResult.success(rows)
                                                                            : DataResult.error(
                                                                                    () -> "Too many monitor rows"))
                                                    .fieldOf("rows")
                                                    .forGetter(MonitorSnapshot::rows))
                                    .apply(i, MonitorSnapshot::new));

    public MonitorSnapshot {
        rows = List.copyOf(rows);
    }

    public static MonitorSnapshot offline(String status) {
        return new MonitorSnapshot(
                status, false, List.of(new Row("Сеть", status, "minecraft:redstone", 0, MonitorSettings.LABEL)));
    }
}
