package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;

import java.util.List;

public record MonitorSettings(List<Widget> widgets, int scalePercent) {
    public static final int MAX_WIDGETS = 8;
    public static final int SOURCE_COUNT = 9;
    public static final int STYLE_COUNT = 4;
    public static final int STATUS = 0, ENERGY = 1, ITEM = 2, DEVICES = 3, CRAFTS = 4,
            QUEUE = 5, PROGRESS = 6, CAPACITY = 7, DRAIN = 8;
    public static final int LABEL = 0, ICON = 1, LIST = 2, BAR = 3;

    public record Widget(int source, int style, String item, String label, int target) {
        public static final Codec<Widget> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, SOURCE_COUNT - 1).fieldOf("source").forGetter(Widget::source),
                Codec.intRange(0, STYLE_COUNT - 1).fieldOf("style").forGetter(Widget::style),
                Codec.STRING.fieldOf("item").forGetter(Widget::item),
                Codec.STRING.fieldOf("label").forGetter(Widget::label),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("target", 64).forGetter(Widget::target)
        ).apply(i, Widget::new));
        public Widget {
            if (source < 0 || source >= SOURCE_COUNT || style < 0 || style >= STYLE_COUNT
                    || item.length() > 128 || label.length() > 48 || label.indexOf('\n') >= 0 || label.indexOf('\r') >= 0 || target < 1) {
                throw new IllegalArgumentException("Invalid monitor widget");
            }
        }
        public Widget(int source, int style, String item, String label) { this(source, style, item, label, 64); }
        public Widget withSource(int value) { return new Widget(value, style, item, label, target); }
        public Widget withStyle(int value) { return new Widget(source, value, item, label, target); }
        public Widget withItem(String value) { return new Widget(source, style, value, label, target); }
        public Widget withLabel(String value) { return new Widget(source, style, item, value, target); }
        public Widget withTarget(int value) { return new Widget(source, style, item, label, value); }
    }

    private static final Codec<MonitorSettings> LEGACY_CODEC = Widget.CODEC.listOf().validate(list ->
            !list.isEmpty() && list.size() <= MAX_WIDGETS ? DataResult.success(list)
                    : DataResult.error(() -> "Monitor needs 1 to 8 widgets"))
            .xmap(MonitorSettings::new, MonitorSettings::widgets);
    private static final Codec<MonitorSettings> SCALED_CODEC = RecordCodecBuilder.create(i -> i.group(
            Widget.CODEC.listOf(1,MAX_WIDGETS).fieldOf("widgets").forGetter(MonitorSettings::widgets),
            Codec.intRange(50,300).optionalFieldOf("scale",100).forGetter(MonitorSettings::scalePercent)
    ).apply(i,MonitorSettings::new));
    public static final Codec<MonitorSettings> CODEC = Codec.either(SCALED_CODEC,LEGACY_CODEC)
            .xmap(e->e.map(a->a,b->b),Either::left);

    public MonitorSettings(List<Widget> widgets) { this(widgets,100); }

    public MonitorSettings {
        widgets = List.copyOf(widgets);
        if (widgets.isEmpty() || widgets.size() > MAX_WIDGETS) throw new IllegalArgumentException("Invalid widget count");
        if (scalePercent<50 || scalePercent>300) throw new IllegalArgumentException("Scale must be 50..300 percent");
    }

    public boolean registryValid() {
        return widgets.stream().allMatch(w -> {
            Identifier id = Identifier.tryParse(w.item());
            return id != null && BuiltInRegistries.ITEM.containsKey(id);
        });
    }

    public static MonitorSettings preset(int preset) {
        return switch (preset) {
            case 1 -> new MonitorSettings(List.of(widget(ENERGY, BAR), widget(CAPACITY, LABEL), widget(DRAIN, LABEL)));
            case 2 -> new MonitorSettings(List.of(new Widget(ITEM, ICON, "minecraft:iron_ingot", ""),
                    new Widget(ITEM, ICON, "minecraft:diamond", ""), new Widget(ITEM, ICON, "minecraft:oak_log", "")));
            case 3 -> new MonitorSettings(List.of(widget(CRAFTS, LIST), widget(QUEUE, LABEL), widget(PROGRESS, BAR)));
            default -> new MonitorSettings(List.of(widget(STATUS, LABEL), widget(ENERGY, BAR),
                    widget(DEVICES, LABEL), widget(CRAFTS, LABEL)));
        };
    }

    public static Widget widget(int source, int style) {
        return new Widget(source, style, source == ITEM ? "minecraft:iron_ingot" : "minecraft:redstone", "");
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(scalePercent);
        buf.writeVarInt(widgets.size());
        for (Widget w : widgets) {
            buf.writeVarInt(w.source()); buf.writeVarInt(w.style());
            buf.writeUtf(w.item(), 128); buf.writeUtf(w.label(), 48); buf.writeVarInt(w.target());
        }
    }

    public static MonitorSettings read(RegistryFriendlyByteBuf buf) {
        int scale=buf.readVarInt();
        if(scale<50 || scale>300) throw new IllegalArgumentException("Invalid monitor scale");
        int count = buf.readVarInt();
        if (count < 1 || count > MAX_WIDGETS) throw new IllegalArgumentException("Invalid monitor widget count");
        var list = new java.util.ArrayList<Widget>(count);
        for (int i = 0; i < count; i++) list.add(new Widget(buf.readVarInt(), buf.readVarInt(), buf.readUtf(128), buf.readUtf(48), buf.readVarInt()));
        return new MonitorSettings(list,scale);
    }
}
