package io.github.c_like_900.simpleresourcenetwork.pipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable per-(face, channel) configuration persisted in LogisticPipeBlockEntity and synced to PipeEndpointScreen.
 */
public record PipeChannelConfig(
        PipeFaceMode mode,
        PipeRoutingMode routing,
        PipeRedstoneMode redstone,
        int priority,
        boolean blacklist,
        boolean matchComponents,
        List<ItemStack> itemFilter,
        List<String> resourceFilter,
        String networkFilterId) {
    public static final int FILTER_SLOTS = 9;
    public static final int MIN_PRIORITY = -10;
    public static final int MAX_PRIORITY = 10;

    public static final PipeChannelConfig DEFAULT =
            new PipeChannelConfig(
                    PipeFaceMode.PASSIVE,
                    PipeRoutingMode.NEAREST,
                    PipeRedstoneMode.ALWAYS,
                    0,
                    false,
                    false,
                    List.of(),
                    List.of(),
                    "");

    public static final Codec<PipeChannelConfig> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            PipeFaceMode.CODEC
                                                    .optionalFieldOf("mode", PipeFaceMode.PASSIVE)
                                                    .forGetter(PipeChannelConfig::mode),
                                            PipeRoutingMode.CODEC
                                                    .optionalFieldOf("routing", PipeRoutingMode.NEAREST)
                                                    .forGetter(PipeChannelConfig::routing),
                                            PipeRedstoneMode.CODEC
                                                    .optionalFieldOf("redstone", PipeRedstoneMode.ALWAYS)
                                                    .forGetter(PipeChannelConfig::redstone),
                                            Codec.intRange(MIN_PRIORITY, MAX_PRIORITY)
                                                    .optionalFieldOf("priority", 0)
                                                    .forGetter(PipeChannelConfig::priority),
                                            Codec.BOOL
                                                    .optionalFieldOf("blacklist", false)
                                                    .forGetter(PipeChannelConfig::blacklist),
                                            Codec.BOOL
                                                    .optionalFieldOf("matchComponents", false)
                                                    .forGetter(PipeChannelConfig::matchComponents),
                                            ItemStack.OPTIONAL_CODEC
                                                    .listOf()
                                                    .optionalFieldOf("itemFilter", List.of())
                                                    .forGetter(PipeChannelConfig::itemFilter),
                                            Codec.STRING
                                                    .listOf()
                                                    .optionalFieldOf("resourceFilter", List.of())
                                                    .forGetter(PipeChannelConfig::resourceFilter),
                                            Codec.STRING
                                                    .optionalFieldOf("networkFilterId", "")
                                                    .forGetter(PipeChannelConfig::networkFilterId))
                                    .apply(instance, PipeChannelConfig::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PipeChannelConfig> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public PipeChannelConfig {
        mode = mode == null ? PipeFaceMode.PASSIVE : mode;
        routing = routing == null ? PipeRoutingMode.NEAREST : routing;
        redstone = redstone == null ? PipeRedstoneMode.ALWAYS : redstone;
        priority = Math.clamp(priority, MIN_PRIORITY, MAX_PRIORITY);
        itemFilter = sanitizeItemFilter(itemFilter);
        resourceFilter = sanitizeResourceFilter(resourceFilter);
        networkFilterId = networkFilterId == null ? "" : networkFilterId.trim();
    }

    private static List<ItemStack> sanitizeItemFilter(List<ItemStack> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        int limit = Math.min(FILTER_SLOTS, raw.size());
        List<ItemStack> copy = new ArrayList<>(limit);
        boolean anyNonEmpty = false;
        for (int i = 0; i < limit; i++) {
            ItemStack s = raw.get(i);
            if (s == null || s.isEmpty()) {
                copy.add(ItemStack.EMPTY);
            } else {
                copy.add(s.copyWithCount(1));
                anyNonEmpty = true;
            }
        }
        return anyNonEmpty ? List.copyOf(copy) : List.of();
    }

    private static List<String> sanitizeResourceFilter(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        int limit = Math.min(FILTER_SLOTS, raw.size());
        List<String> copy = new ArrayList<>(limit);
        boolean anyNonBlank = false;
        for (int i = 0; i < limit; i++) {
            String s = raw.get(i);
            if (s == null || s.isBlank()) {
                copy.add("");
            } else {
                copy.add(s.trim());
                anyNonBlank = true;
            }
        }
        return anyNonBlank ? List.copyOf(copy) : List.of();
    }

    public boolean isDefault() {
        return mode == PipeFaceMode.PASSIVE
                && routing == PipeRoutingMode.NEAREST
                && redstone == PipeRedstoneMode.ALWAYS
                && priority == 0
                && !blacklist
                && !matchComponents
                && itemFilter.isEmpty()
                && resourceFilter.isEmpty()
                && networkFilterId.isEmpty();
    }

    public ItemStack itemFilterSlot(int index) {
        if (index < 0 || index >= itemFilter.size()) {
            return ItemStack.EMPTY;
        }
        return itemFilter.get(index);
    }

    public String resourceFilterSlot(int index) {
        if (index < 0 || index >= resourceFilter.size()) {
            return "";
        }
        return resourceFilter.get(index);
    }

    public boolean hasItemFilterEntries() {
        for (ItemStack stack : itemFilter) {
            if (!stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasResourceFilterEntries() {
        for (String id : resourceFilter) {
            if (!id.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public PipeChannelConfig withMode(PipeFaceMode next) {
        return new PipeChannelConfig(
                next,
                routing,
                redstone,
                priority,
                blacklist,
                matchComponents,
                itemFilter,
                resourceFilter,
                networkFilterId);
    }

    public PipeChannelConfig withRouting(PipeRoutingMode next) {
        return new PipeChannelConfig(
                mode,
                next,
                redstone,
                priority,
                blacklist,
                matchComponents,
                itemFilter,
                resourceFilter,
                networkFilterId);
    }

    public PipeChannelConfig withRedstone(PipeRedstoneMode next) {
        return new PipeChannelConfig(
                mode, routing, next, priority, blacklist, matchComponents, itemFilter, resourceFilter, networkFilterId);
    }

    public PipeChannelConfig withPriority(int next) {
        return new PipeChannelConfig(
                mode, routing, redstone, next, blacklist, matchComponents, itemFilter, resourceFilter, networkFilterId);
    }

    public PipeChannelConfig withBlacklist(boolean next) {
        return new PipeChannelConfig(
                mode, routing, redstone, priority, next, matchComponents, itemFilter, resourceFilter, networkFilterId);
    }

    public PipeChannelConfig withMatchComponents(boolean next) {
        return new PipeChannelConfig(
                mode, routing, redstone, priority, blacklist, next, itemFilter, resourceFilter, networkFilterId);
    }

    public PipeChannelConfig withNetworkFilterId(String next) {
        return new PipeChannelConfig(
                mode, routing, redstone, priority, blacklist, matchComponents, itemFilter, resourceFilter, next);
    }

    public PipeChannelConfig withItemFilterSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot >= FILTER_SLOTS) {
            return this;
        }
        List<ItemStack> updated = new ArrayList<>(FILTER_SLOTS);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            updated.add(i == slot ? (stack == null ? ItemStack.EMPTY : stack.copyWithCount(1)) : itemFilterSlot(i));
        }
        return new PipeChannelConfig(
                mode,
                routing,
                redstone,
                priority,
                blacklist,
                matchComponents,
                updated,
                resourceFilter,
                networkFilterId);
    }

    public PipeChannelConfig withResourceFilterSlot(int slot, String resourceId) {
        if (slot < 0 || slot >= FILTER_SLOTS) {
            return this;
        }
        List<String> updated = new ArrayList<>(FILTER_SLOTS);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            updated.add(i == slot ? (resourceId == null ? "" : resourceId.trim()) : resourceFilterSlot(i));
        }
        return new PipeChannelConfig(
                mode, routing, redstone, priority, blacklist, matchComponents, itemFilter, updated, networkFilterId);
    }
}
