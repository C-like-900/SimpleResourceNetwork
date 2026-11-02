package io.github.c_like_900.simpleresourcenetwork.terminal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.github.c_like_900.simpleresourcenetwork.item.WirelessTerminalItem;

import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.Optional;

/** Exact immutable sample; an absent sample explicitly means any item for deposit modes only. */
public record QuantumRule(int slot, ItemResource filter, int mode, int amount, boolean enabled) {
    public static final int SUPPLY = 0;
    public static final int DEPOSIT_ALL = 1;
    public static final int KEEP = 2;
    public static final int DEPOSIT_BATCH = 3;
    public static final int MAX_AMOUNT = 99;

    private record Saved(int slot, Optional<ItemResource> filter, int mode, int amount, boolean enabled) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.intRange(0, 40).fieldOf("slot").forGetter(Saved::slot),
                                            ItemResource.CODEC.optionalFieldOf("filter").forGetter(Saved::filter),
                                            Codec.intRange(SUPPLY, DEPOSIT_BATCH)
                                                    .fieldOf("mode")
                                                    .forGetter(Saved::mode),
                                            Codec.intRange(0, MAX_AMOUNT).fieldOf("amount").forGetter(Saved::amount),
                                            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Saved::enabled))
                                    .apply(instance, Saved::new));
    public static final Codec<QuantumRule> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            // A present but malformed item must not turn silently into an unrestricted deposit rule.
                            if (saved.filter().isPresent() && saved.filter().get().isEmpty()) {
                                return DataResult.error(() -> "Invalid quantum item filter");
                            }
                            return DataResult.success(
                                    new QuantumRule(
                                            saved.slot(),
                                            saved.filter().orElse(ItemResource.EMPTY),
                                            saved.mode(),
                                            saved.amount(),
                                            saved.enabled()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    rule ->
                            DataResult.success(
                                    new Saved(
                                            rule.slot(),
                                            rule.filter().isEmpty() ? Optional.empty() : Optional.of(rule.filter()),
                                            rule.mode(),
                                            rule.amount(),
                                            rule.enabled())));

    public QuantumRule {
        if (!TerminalItemOwnership.validSlot(slot)
                || filter == null
                || mode < SUPPLY
                || mode > DEPOSIT_BATCH
                || amount < 0
                || amount > MAX_AMOUNT
                || (mode == SUPPLY && filter.isEmpty())
                || ((mode == SUPPLY || mode == DEPOSIT_BATCH) && amount == 0)
                || (!filter.isEmpty()
                        && (filter.getItem() instanceof WirelessTerminalItem || amount > filter.getMaxStackSize()))) {
            throw new IllegalArgumentException("Invalid quantum rule");
        }
    }

    public boolean matches(ItemResource resource) {
        return !resource.isEmpty() && (filter.isEmpty() || filter.equals(resource));
    }
}
