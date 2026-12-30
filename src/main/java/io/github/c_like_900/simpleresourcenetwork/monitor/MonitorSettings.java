package io.github.c_like_900.simpleresourcenetwork.monitor;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

/** Immutable panel configuration. Codec field names and numeric source/style IDs are save/network contracts. */
public record MonitorSettings(List<Widget> widgets, int scalePercent) {
    public static final int MIN_SCALE_PERCENT = 50;
    public static final int MAX_SCALE_PERCENT = 300;
    public static final int DEFAULT_SCALE_PERCENT = 100;
    public static final int ITEM_ID_MAX_LENGTH = 128;
    public static final int LABEL_MAX_LENGTH = 48;
    public static final int DEFAULT_PROGRESS_TARGET = 64;
    public static final int MAX_WIDGETS = 8;
    public static final int SOURCE_COUNT = 21;
    public static final int STYLE_COUNT = 5;
    public static final int STATUS = 0,
            ENERGY = 1,
            ITEM = 2,
            DEVICES = 3,
            CRAFTS = 4,
            QUEUE = 5,
            PROGRESS = 6,
            CAPACITY = 7,
            DRAIN = 8,
            FLUID = 9,
            TOTAL_ENERGY = 10,
            EXPERIENCE = 11,
            SOURCE = 12,
            SOULS = 13,
            GAS = 14,
            ACTION_REDSTONE = 15,
            ACTION_CRAFT = 16,
            ACTION_SYNTHESIZER = 17,
            ACTION_CONDENSER = 18,
            ACTION_PROJECTOR = 19,
            ACTION_GATEWAY = 20;
    public static final int LABEL = 0, ICON = 1, LIST = 2, BAR = 3, GRAPH = 4;

    public static boolean isActionSource(int source) {
        return source >= ACTION_REDSTONE && source < SOURCE_COUNT;
    }

    public record Widget(int source, int style, String item, String label, int target) {
        public static final Codec<Widget> CODEC =
                RecordCodecBuilder.create(
                        i ->
                                i.group(
                                                Codec.intRange(0, SOURCE_COUNT - 1)
                                                        .fieldOf("source")
                                                        .forGetter(Widget::source),
                                                Codec.intRange(0, STYLE_COUNT - 1)
                                                        .fieldOf("style")
                                                        .forGetter(Widget::style),
                                                Codec.STRING.fieldOf("item").forGetter(Widget::item),
                                                Codec.STRING.fieldOf("label").forGetter(Widget::label),
                                                Codec.intRange(1, Integer.MAX_VALUE)
                                                        .optionalFieldOf("target", DEFAULT_PROGRESS_TARGET)
                                                        .forGetter(Widget::target))
                                        .apply(i, Widget::new));

        public Widget {
            if (source < 0
                    || source >= SOURCE_COUNT
                    || style < 0
                    || style >= STYLE_COUNT
                    || item.length() > ITEM_ID_MAX_LENGTH
                    || label.length() > LABEL_MAX_LENGTH
                    || label.indexOf('\n') >= 0
                    || label.indexOf('\r') >= 0
                    || target < 1) {
                throw new IllegalArgumentException("Invalid monitor widget");
            }
        }

        public Widget(int source, int style, String item, String label) {
            this(source, style, item, label, DEFAULT_PROGRESS_TARGET);
        }

        public Widget withSource(int value) {
            return new Widget(value, style, item, label, target);
        }

        public Widget withStyle(int value) {
            return new Widget(source, value, item, label, target);
        }

        public Widget withItem(String value) {
            return new Widget(source, style, value, label, target);
        }

        public Widget withLabel(String value) {
            return new Widget(source, style, item, value, target);
        }

        public Widget withTarget(int value) {
            return new Widget(source, style, item, label, value);
        }
    }

    private static final Codec<MonitorSettings> LEGACY_CODEC =
            Widget.CODEC
                    .listOf()
                    .validate(
                            list ->
                                    !list.isEmpty() && list.size() <= MAX_WIDGETS
                                            ? DataResult.success(list)
                                            : DataResult.error(() -> "Monitor needs 1 to 8 widgets"))
                    .xmap(MonitorSettings::new, MonitorSettings::widgets);
    private static final Codec<MonitorSettings> SCALED_CODEC =
            RecordCodecBuilder.create(
                    i ->
                            i.group(
                                            Widget.CODEC
                                                    .listOf(1, MAX_WIDGETS)
                                                    .fieldOf("widgets")
                                                    .forGetter(MonitorSettings::widgets),
                                            Codec.intRange(MIN_SCALE_PERCENT, MAX_SCALE_PERCENT)
                                                    .optionalFieldOf("scale", DEFAULT_SCALE_PERCENT)
                                                    .forGetter(MonitorSettings::scalePercent))
                                    .apply(i, MonitorSettings::new));
    public static final Codec<MonitorSettings> CODEC =
            Codec.either(SCALED_CODEC, LEGACY_CODEC).xmap(e -> e.map(a -> a, b -> b), Either::left);

    public MonitorSettings(List<Widget> widgets) {
        this(widgets, DEFAULT_SCALE_PERCENT);
    }

    public MonitorSettings {
        widgets = List.copyOf(widgets);
        if (widgets.isEmpty() || widgets.size() > MAX_WIDGETS) {
            throw new IllegalArgumentException("Invalid widget count");
        }
        if (scalePercent < MIN_SCALE_PERCENT || scalePercent > MAX_SCALE_PERCENT) {
            throw new IllegalArgumentException("Scale must be 50..300 percent");
        }
    }

    public boolean registryValid() {
        return widgets.stream()
                .allMatch(
                        widget -> {
                            Identifier id = Identifier.tryParse(widget.item());
                            if (id == null) {
                                return false;
                            }
                            if (widget.source() == FLUID) {
                                return BuiltInRegistries.FLUID.containsKey(id)
                                        && BuiltInRegistries.FLUID.getValue(id) != Fluids.EMPTY;
                            }
                            if (widget.source() == GAS) {
                                return !ChemicalResource.EMPTY_ID.equals(id);
                            }
                            return BuiltInRegistries.ITEM.containsKey(id);
                        });
    }

    public static MonitorSettings preset(int preset) {
        return switch (preset) {
            case 1 -> new MonitorSettings(List.of(widget(ENERGY, BAR), widget(CAPACITY, LABEL), widget(DRAIN, LABEL)));
            case 2 ->
                    new MonitorSettings(
                            List.of(
                                    new Widget(ITEM, ICON, "minecraft:iron_ingot", ""),
                                    new Widget(ITEM, ICON, "minecraft:diamond", ""),
                                    new Widget(ITEM, ICON, "minecraft:oak_log", "")));
            case 3 -> new MonitorSettings(List.of(widget(CRAFTS, LIST), widget(QUEUE, LABEL), widget(PROGRESS, BAR)));
            case 4 ->
                    new MonitorSettings(
                            List.of(
                                    new Widget(ACTION_REDSTONE, ICON, defaultItemForSource(ACTION_REDSTONE), "Канал 1"),
                                    widget(ACTION_SYNTHESIZER, ICON),
                                    widget(ACTION_CONDENSER, ICON),
                                    widget(ACTION_PROJECTOR, ICON)));
            default ->
                    new MonitorSettings(
                            List.of(
                                    widget(STATUS, LABEL),
                                    widget(ENERGY, BAR),
                                    widget(DEVICES, LABEL),
                                    widget(CRAFTS, LABEL)));
        };
    }

    public static Widget widget(int source, int style) {
        return new Widget(source, style, defaultItemForSource(source), "");
    }

    public static String defaultItemForSource(int source) {
        return switch (source) {
            case ITEM -> "minecraft:iron_ingot";
            case FLUID -> "minecraft:water";
            case TOTAL_ENERGY -> "simple_resource_network:energy_cell";
            case EXPERIENCE -> "simple_resource_network:xp_obelisk";
            case SOURCE -> "simple_resource_network:source_vessel";
            case SOULS -> "simple_resource_network:soul_phylactery";
            case GAS -> "mekanism:hydrogen";
            case ACTION_REDSTONE -> "simple_resource_network:redstone_beacon";
            case ACTION_CRAFT -> "minecraft:iron_ingot";
            case ACTION_SYNTHESIZER -> "simple_resource_network:matter_synthesizer";
            case ACTION_CONDENSER -> "simple_resource_network:antimatter_condenser";
            case ACTION_PROJECTOR -> "simple_resource_network:matter_projector";
            case ACTION_GATEWAY -> "simple_resource_network:network_gateway";
            default -> "minecraft:redstone";
        };
    }

    public void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(scalePercent);
        buffer.writeVarInt(widgets.size());
        for (Widget widget : widgets) {
            buffer.writeVarInt(widget.source());
            buffer.writeVarInt(widget.style());
            buffer.writeUtf(widget.item(), ITEM_ID_MAX_LENGTH);
            buffer.writeUtf(widget.label(), LABEL_MAX_LENGTH);
            buffer.writeVarInt(widget.target());
        }
    }

    public static MonitorSettings read(RegistryFriendlyByteBuf buffer) {
        int scale = buffer.readVarInt();
        if (scale < MIN_SCALE_PERCENT || scale > MAX_SCALE_PERCENT) {
            throw new IllegalArgumentException("Invalid monitor scale");
        }
        int count = buffer.readVarInt();
        if (count < 1 || count > MAX_WIDGETS) {
            throw new IllegalArgumentException("Invalid monitor widget count");
        }
        var list = new java.util.ArrayList<Widget>(count);
        for (int i = 0; i < count; i++) {
            list.add(
                    new Widget(
                            buffer.readVarInt(),
                            buffer.readVarInt(),
                            buffer.readUtf(ITEM_ID_MAX_LENGTH),
                            buffer.readUtf(LABEL_MAX_LENGTH),
                            buffer.readVarInt()));
        }
        return new MonitorSettings(list, scale);
    }
}
