package io.github.c_like_900.simpleresourcenetwork.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

/**
 * Snapshot stored in any single slot of an Import Bus, Export Bus, or Storage Bus filter. Holds any of the 7 SRN
 * resource types: Item, Fluid, Gas/Chemical, Energy (FE), Experience (XP), Source (Ars Nouveau), or Souls (IF).
 */
public record BusFilterEntry(Kind kind, ItemStack item, String resourceId) {
    public enum Kind {
        EMPTY("empty", "", 0xFF555555),
        ITEM("item", "", 0xFFE6EDF5),
        FLUID("fluid", "Жд", 0xFF42A8F5),
        GAS("gas", "Газ", 0xFF4CE0B3),
        ENERGY("energy", "FE", 0xFFF2C84B),
        EXPERIENCE("xp", "XP", 0xFF7BE85A),
        SOURCE("source", "Ист", 0xFFC86BFF),
        SOUL("soul", "Душ", 0xFF56D8F5);

        private final String serialized;
        private final String badge;
        private final int color;

        Kind(String serialized, String badge, int color) {
            this.serialized = serialized;
            this.badge = badge;
            this.color = color;
        }

        public String serialized() {
            return serialized;
        }

        public String badge() {
            return badge;
        }

        public int color() {
            return color;
        }

        public static Kind byName(String name) {
            if (name != null) {
                for (Kind k : values()) {
                    if (k.serialized.equals(name)) {
                        return k;
                    }
                }
            }
            return EMPTY;
        }

        public static Kind byOrdinal(int ordinal) {
            Kind[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : EMPTY;
        }

        public @Nullable NetworkPoolType toPoolType() {
            return switch (this) {
                case ENERGY -> NetworkPoolType.ENERGY;
                case EXPERIENCE -> NetworkPoolType.EXPERIENCE;
                case SOURCE -> NetworkPoolType.SOURCE;
                case SOUL -> NetworkPoolType.SOULS;
                default -> null;
            };
        }

        public static Kind fromPoolType(NetworkPoolType type) {
            if (type == null) {
                return EMPTY;
            }
            return switch (type) {
                case ENERGY -> ENERGY;
                case EXPERIENCE -> EXPERIENCE;
                case SOURCE -> SOURCE;
                case SOULS -> SOUL;
            };
        }
    }

    public static final BusFilterEntry EMPTY = new BusFilterEntry(Kind.EMPTY, ItemStack.EMPTY, "");

    public static final Codec<BusFilterEntry> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Codec.STRING
                                                    .optionalFieldOf("kind", "empty")
                                                    .forGetter(e -> e.kind().serialized()),
                                            ItemStack.OPTIONAL_CODEC
                                                    .optionalFieldOf("item", ItemStack.EMPTY)
                                                    .forGetter(BusFilterEntry::item),
                                            Codec.STRING
                                                    .optionalFieldOf("resourceId", "")
                                                    .forGetter(BusFilterEntry::resourceId))
                                    .apply(inst, (k, stack, id) -> new BusFilterEntry(Kind.byName(k), stack, id)));

    public static final StreamCodec<RegistryFriendlyByteBuf, BusFilterEntry> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public BusFilterEntry decode(RegistryFriendlyByteBuf buf) {
                    Kind kind = Kind.byOrdinal(buf.readByte());
                    ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                    String id = buf.readUtf(128);
                    return new BusFilterEntry(kind, stack, id);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, BusFilterEntry value) {
                    BusFilterEntry safe = value == null ? EMPTY : value;
                    buf.writeByte(safe.kind().ordinal());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, safe.item());
                    buf.writeUtf(safe.resourceId(), 128);
                }
            };

    public BusFilterEntry {
        kind = kind == null ? Kind.EMPTY : kind;
        item = item == null || item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1);
        resourceId = resourceId == null ? "" : resourceId;
        if (kind == Kind.ITEM && item.isEmpty()) {
            kind = Kind.EMPTY;
            resourceId = "";
        } else if ((kind == Kind.FLUID || kind == Kind.GAS) && resourceId.isEmpty()) {
            kind = Kind.EMPTY;
            item = ItemStack.EMPTY;
        } else if (kind != Kind.ITEM) {
            item = ItemStack.EMPTY;
            if (kind != Kind.FLUID && kind != Kind.GAS) {
                resourceId = "";
            }
        } else {
            resourceId = "";
        }
    }

    public static BusFilterEntry ofItem(ItemStack stack) {
        return stack == null || stack.isEmpty() ? EMPTY : new BusFilterEntry(Kind.ITEM, stack.copyWithCount(1), "");
    }

    public static BusFilterEntry ofFluid(Identifier fluidId) {
        return fluidId == null ? EMPTY : new BusFilterEntry(Kind.FLUID, ItemStack.EMPTY, fluidId.toString());
    }

    public static BusFilterEntry ofFluid(FluidResource resource) {
        if (resource == null || resource.isEmpty()) {
            return EMPTY;
        }
        Identifier id = BuiltInRegistries.FLUID.getKey(resource.getFluid());
        return id == null ? EMPTY : ofFluid(id);
    }

    public static BusFilterEntry ofGas(Identifier chemicalId) {
        return chemicalId == null ? EMPTY : new BusFilterEntry(Kind.GAS, ItemStack.EMPTY, chemicalId.toString());
    }

    public static BusFilterEntry ofGas(ChemicalResource resource) {
        return resource == null || resource.isEmpty() ? EMPTY : ofGas(resource.id());
    }

    public static BusFilterEntry ofPool(NetworkPoolType pool) {
        Kind kind = Kind.fromPoolType(pool);
        return kind == Kind.EMPTY ? EMPTY : new BusFilterEntry(kind, ItemStack.EMPTY, "");
    }

    /**
     * Resolves a contained fluid, gas, or essence snapshot from an item carried in the player's cursor (triggered by
     * right-clicking a filter slot). Falls back to storing the item itself if it is not a recognized container.
     */
    public static BusFilterEntry fromContainerItem(ItemStack stack, @Nullable ItemAccess cursorAccess) {
        if (stack == null || stack.isEmpty()) {
            return EMPTY;
        }
        // 1. Fluid container (bucket, tank, etc.)
        if (cursorAccess != null) {
            ResourceHandler<FluidResource> fluidHandler = cursorAccess.getCapability(Capabilities.Fluid.ITEM);
            if (fluidHandler != null) {
                for (int i = 0, size = fluidHandler.size(); i < size; i++) {
                    FluidResource res = fluidHandler.getResource(i);
                    if (res != null && !res.isEmpty() && fluidHandler.getAmountAsLong(i) > 0L) {
                        return ofFluid(res);
                    }
                }
            }
        }
        // 2. Mekanism / chemical container
        ChemicalResource chem = MekanismChemicalBridge.getFirstContainedChemical(stack);
        if (chem != null && !chem.isEmpty()) {
            return ofGas(chem);
        }
        // 3. Essences: Experience, Energy (FE), Source, Souls
        if (stack.is(Items.EXPERIENCE_BOTTLE) || stack.is(XpObeliskFeature.ITEM.get())) {
            return ofPool(NetworkPoolType.EXPERIENCE);
        }
        if (stack.is(EssenceFeature.SOURCE_ITEM.get())) {
            return ofPool(NetworkPoolType.SOURCE);
        }
        if (stack.is(EssenceFeature.SOUL_ITEM.get())) {
            return ofPool(NetworkPoolType.SOULS);
        }
        if (stack.is(EnergyCellFeature.ITEM.get())
                || (cursorAccess != null && cursorAccess.getCapability(Capabilities.Energy.ITEM) != null)) {
            return ofPool(NetworkPoolType.ENERGY);
        }
        // 4. Fallback: plain item snapshot
        return ofItem(stack);
    }

    public boolean isEmpty() {
        return kind == Kind.EMPTY;
    }

    public @Nullable FluidResource toFluidResource() {
        if (kind != Kind.FLUID || resourceId.isEmpty()) {
            return null;
        }
        Identifier id = Identifier.tryParse(resourceId);
        if (id == null) {
            return null;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
        return fluid == null || fluid == Fluids.EMPTY ? null : FluidResource.of(fluid);
    }

    public @Nullable ChemicalResource toChemicalResource() {
        if (kind != Kind.GAS || resourceId.isEmpty()) {
            return null;
        }
        Identifier id = Identifier.tryParse(resourceId);
        return id == null ? null : new ChemicalResource(id);
    }

    public @Nullable NetworkPoolType toPoolType() {
        return kind.toPoolType();
    }

    public boolean sameTarget(BusFilterEntry other) {
        if (other == null || kind != other.kind) {
            return false;
        }
        return switch (kind) {
            case EMPTY, ENERGY, EXPERIENCE, SOURCE, SOUL -> true;
            case FLUID, GAS -> resourceId.equals(other.resourceId);
            case ITEM -> ItemStack.isSameItemSameComponents(item, other.item);
        };
    }

    public String displayTitle() {
        return switch (kind) {
            case EMPTY -> "";
            case ITEM -> item.getHoverName().getString();
            case FLUID -> {
                FluidResource res = toFluidResource();
                yield res != null ? res.getHoverName().getString() : resourceId;
            }
            case GAS -> {
                ChemicalResource res = toChemicalResource();
                yield res != null ? res.getHoverName().getString() : resourceId;
            }
            case ENERGY -> "Энергия (FE)";
            case EXPERIENCE -> "Опыт (XP)";
            case SOURCE -> "Исток";
            case SOUL -> "Души";
        };
    }

    public String typeLabel() {
        return switch (kind) {
            case EMPTY -> "";
            case ITEM -> "Предмет";
            case FLUID -> "Жидкость";
            case GAS -> "Газ / химикат";
            case ENERGY -> "Энергия FE";
            case EXPERIENCE -> "Опыт XP";
            case SOURCE -> "Исток (Ars Nouveau)";
            case SOUL -> "Души (Industrial Foregoing)";
        };
    }
}
