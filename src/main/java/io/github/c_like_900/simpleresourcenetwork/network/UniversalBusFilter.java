package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared 9-slot universal resource filter for Import Bus, Export Bus, and Storage Bus. Any slot can hold an Item,
 * Fluid, Gas/Chemical, Energy (FE), Experience (XP), Source, or Soul snapshot, while staying 100% backward-compatible
 * with legacy {@link ItemStackHandler} item-only filters and saves.
 */
public final class UniversalBusFilter {
    public static final int SLOTS = 9;

    private final BusFilterEntry[] entries = new BusFilterEntry[SLOTS];
    private final Runnable onChanged;
    private boolean syncingLegacy;
    private int revision;

    private final ItemStackHandler legacyItemView =
            new ItemStackHandler(SLOTS) {
                @Override
                protected void onContentsChanged(int slot) {
                    if (syncingLegacy || slot < 0 || slot >= SLOTS) {
                        return;
                    }
                    ItemStack stack = getStackInSlot(slot);
                    entries[slot] = stack.isEmpty() ? BusFilterEntry.EMPTY : BusFilterEntry.ofItem(stack);
                    revision++;
                    onChanged.run();
                }
            };

    public UniversalBusFilter(Runnable onChanged) {
        this.onChanged = onChanged;
        Arrays.fill(entries, BusFilterEntry.EMPTY);
    }

    public ItemStackHandler getLegacyItemHandler() {
        return legacyItemView;
    }

    public int getRevision() {
        return revision;
    }

    public BusFilterEntry get(int slot) {
        return slot >= 0 && slot < SLOTS ? entries[slot] : BusFilterEntry.EMPTY;
    }

    public List<BusFilterEntry> snapshot() {
        List<BusFilterEntry> copy = new ArrayList<>(SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            copy.add(entries[i]);
        }
        return List.copyOf(copy);
    }

    public boolean set(int slot, BusFilterEntry entry) {
        if (slot < 0 || slot >= SLOTS) {
            return false;
        }
        BusFilterEntry normalized = entry == null ? BusFilterEntry.EMPTY : entry;
        if (!normalized.isEmpty()) {
            for (int i = 0; i < SLOTS; i++) {
                if (i != slot && entries[i].sameTarget(normalized)) {
                    return false;
                }
            }
        }
        if (entries[slot].sameTarget(normalized)) {
            return false;
        }
        entries[slot] = normalized;
        syncLegacySlot(slot);
        revision++;
        onChanged.run();
        return true;
    }

    /** Adds an essence snapshot into the first free slot, or clears it if already present in any slot. */
    public boolean toggleEssence(NetworkPoolType pool) {
        if (pool == null) {
            return false;
        }
        BusFilterEntry target = BusFilterEntry.ofPool(pool);
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].sameTarget(target)) {
                return set(i, BusFilterEntry.EMPTY);
            }
        }
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].isEmpty()) {
                return set(i, target);
            }
        }
        return false;
    }

    public boolean containsEssence(NetworkPoolType pool) {
        if (pool == null) {
            return false;
        }
        BusFilterEntry target = BusFilterEntry.ofPool(pool);
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].sameTarget(target)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyFilter() {
        for (int i = 0; i < SLOTS; i++) {
            if (!entries[i].isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean containsItem(ItemStack stack, int filterMode) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        FilterMatching.FilterMode mode = FilterMatching.FilterMode.byId(filterMode);
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].kind() == BusFilterEntry.Kind.ITEM
                    && FilterMatching.matches(entries[i].item(), stack, mode)) {
                return true;
            }
        }
        return false;
    }

    public boolean matchesItem(ItemStack stack, boolean blacklist, int filterMode) {
        if (!hasAnyFilter()) {
            return true;
        }
        boolean matched = containsItem(stack, filterMode);
        return blacklist ? !matched : matched;
    }

    public boolean containsFluid(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return false;
        }
        Identifier id = BuiltInRegistries.FLUID.getKey(resource.getFluid());
        if (id == null) {
            return false;
        }
        String key = id.toString();
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].kind() == BusFilterEntry.Kind.FLUID && key.equals(entries[i].resourceId())) {
                return true;
            }
        }
        return false;
    }

    public boolean matchesFluid(FluidResource resource, boolean blacklist) {
        if (!hasAnyFilter()) {
            return true;
        }
        boolean matched = containsFluid(resource);
        return blacklist ? !matched : matched;
    }

    public boolean containsChemical(ChemicalResource resource) {
        if (resource == null || resource.isEmpty()) {
            return false;
        }
        String key = resource.id().toString();
        for (int i = 0; i < SLOTS; i++) {
            if (entries[i].kind() == BusFilterEntry.Kind.GAS && key.equals(entries[i].resourceId())) {
                return true;
            }
        }
        return false;
    }

    public boolean matchesChemical(ChemicalResource resource, boolean blacklist) {
        if (!hasAnyFilter()) {
            return true;
        }
        boolean matched = containsChemical(resource);
        return blacklist ? !matched : matched;
    }

    public boolean matchesPool(NetworkPoolType pool, boolean blacklist) {
        if (!hasAnyFilter()) {
            return true;
        }
        boolean matched = containsEssence(pool);
        return blacklist ? !matched : matched;
    }

    public void save(ValueOutput output) {
        for (int i = 0; i < SLOTS; i++) {
            BusFilterEntry entry = entries[i];
            if (!entry.isEmpty()) {
                output.store("UniversalFilter_" + i, BusFilterEntry.CODEC, entry);
                if (entry.kind() == BusFilterEntry.Kind.ITEM) {
                    output.store("Filter_" + i, ItemStack.CODEC, entry.item());
                }
            }
        }
    }

    public void load(ValueInput input) {
        for (int i = 0; i < SLOTS; i++) {
            BusFilterEntry entry = input.read("UniversalFilter_" + i, BusFilterEntry.CODEC).orElse(null);
            if (entry == null) {
                ItemStack legacy = input.read("Filter_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
                entry = legacy.isEmpty() ? BusFilterEntry.EMPTY : BusFilterEntry.ofItem(legacy);
            }
            entries[i] = entry;
            syncLegacySlot(i);
        }
        revision++;
    }

    private void syncLegacySlot(int slot) {
        syncingLegacy = true;
        try {
            ItemStack legacyStack =
                    entries[slot].kind() == BusFilterEntry.Kind.ITEM ? entries[slot].item() : ItemStack.EMPTY;
            legacyItemView.setStackInSlot(slot, legacyStack);
        } finally {
            syncingLegacy = false;
        }
    }
}
