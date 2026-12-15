package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.fluid.FluidFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.GasFormat;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;

/**
 * Immutable fluid or gas/chemical entry (in millibuckets) inside a processing {@link PatternData}. Supports up to 1,000
 * Buckets (1,000,000 mB) per entry while remaining completely independent of external mods at compile time.
 */
public record PatternResourceEntry(Kind kind, Identifier resourceId, long amount) {
    public static final long MIN_AMOUNT = 1L;
    public static final long DEFAULT_BUCKET_AMOUNT = 1_000L;
    public static final long MAX_AMOUNT = 1_000_000L;

    public enum Kind {
        FLUID("fluid", "Жидкость"),
        GAS("gas", "Газ");

        private final String key;
        private final String label;

        Kind(String key, String label) {
            this.key = key;
            this.label = label;
        }

        public String key() {
            return key;
        }

        public String label() {
            return label;
        }

        public static @Nullable Kind byKey(String key) {
            if (key == null) {
                return null;
            }
            for (Kind k : values()) {
                if (k.key.equalsIgnoreCase(key.trim())) {
                    return k;
                }
            }
            return null;
        }
    }

    private static final Codec<Kind> KIND_CODEC =
            Codec.STRING.flatXmap(
                    name -> {
                        Kind parsed = Kind.byKey(name);
                        return parsed != null
                                ? DataResult.success(parsed)
                                : DataResult.error(() -> "Unknown pattern resource kind: " + name);
                    },
                    kind -> DataResult.success(kind.key()));

    public static final Codec<PatternResourceEntry> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            KIND_CODEC.fieldOf("kind").forGetter(PatternResourceEntry::kind),
                                            Identifier.CODEC.fieldOf("id").forGetter(PatternResourceEntry::resourceId),
                                            Codec.LONG
                                                    .validate(
                                                            v ->
                                                                    v >= MIN_AMOUNT && v <= MAX_AMOUNT
                                                                            ? DataResult.success(v)
                                                                            : DataResult.error(
                                                                                    () ->
                                                                                            "Pattern resource amount"
                                                                                                    + " outside"
                                                                                                    + " 1..1000000: "
                                                                                                    + v))
                                                    .fieldOf("amount")
                                                    .forGetter(PatternResourceEntry::amount))
                                    .apply(inst, PatternResourceEntry::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternResourceEntry> STREAM_CODEC =
            StreamCodec.of(
                    (buf, entry) -> {
                        buf.writeVarInt(entry.kind().ordinal());
                        Identifier.STREAM_CODEC.encode(buf, entry.resourceId());
                        buf.writeVarLong(entry.amount());
                    },
                    buf -> {
                        int ord = buf.readVarInt();
                        if (ord < 0 || ord >= Kind.values().length) {
                            throw new IllegalArgumentException("Invalid PatternResourceEntry kind: " + ord);
                        }
                        Identifier id = Identifier.STREAM_CODEC.decode(buf);
                        long amount = buf.readVarLong();
                        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
                            throw new IllegalArgumentException("PatternResourceEntry amount outside 1..1000000");
                        }
                        return new PatternResourceEntry(Kind.values()[ord], id, amount);
                    });

    public PatternResourceEntry {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(resourceId, "resourceId");
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("PatternResourceEntry amount outside 1..1000000: " + amount);
        }
    }

    public static @Nullable PatternResourceEntry ofFluid(FluidResource fluid, long amount) {
        if (fluid == null || fluid.isEmpty()) {
            return null;
        }
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
        if (id == null) {
            return null;
        }
        return new PatternResourceEntry(Kind.FLUID, id, Math.clamp(amount, MIN_AMOUNT, MAX_AMOUNT));
    }

    public static @Nullable PatternResourceEntry ofFluid(Fluid fluid, long amount) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            return null;
        }
        return ofFluid(FluidResource.of(fluid), amount);
    }

    public static @Nullable PatternResourceEntry ofGas(ChemicalResource chemical, long amount) {
        if (chemical == null || chemical.isEmpty()) {
            return null;
        }
        return new PatternResourceEntry(Kind.GAS, chemical.id(), Math.clamp(amount, MIN_AMOUNT, MAX_AMOUNT));
    }

    /** Extracts a fluid or gas snapshot from a held bucket, fluid tank, or Mekanism chemical container item. */
    public static @Nullable PatternResourceEntry fromContainerItem(ItemStack stack, @Nullable ItemAccess access) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        // 1. Check NeoForge fluid item capability (buckets, portable tanks, modded cells)
        ItemAccess resolved = access != null ? access : ItemAccess.forStack(stack.copyWithCount(1));
        ResourceHandler<FluidResource> fluidCap = resolved.getCapability(Capabilities.Fluid.ITEM);
        if (fluidCap != null) {
            for (int i = 0; i < fluidCap.size(); i++) {
                FluidResource res = fluidCap.getResource(i);
                long stored = fluidCap.getAmountAsLong(i);
                if (res != null && !res.isEmpty() && stored > 0L) {
                    return ofFluid(res, Math.clamp(stored, MIN_AMOUNT, MAX_AMOUNT));
                }
            }
        }
        if (stack.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY) {
            return ofFluid(bucket.content, DEFAULT_BUCKET_AMOUNT);
        }
        // 2. Check Mekanism chemical item capability (chemical tanks, gauge droppers, etc.)
        IChemicalStorageHandler chemCap = MekanismChemicalBridge.getItemHandler(stack);
        if (chemCap != null) {
            for (int i = 0; i < chemCap.size(); i++) {
                ChemicalResource res = chemCap.getResource(i);
                long stored = chemCap.getAmount(i);
                if (res != null && !res.isEmpty() && stored > 0L) {
                    return ofGas(res, Math.clamp(stored, MIN_AMOUNT, MAX_AMOUNT));
                }
            }
        }
        return null;
    }

    public PatternResourceEntry withAmount(long newAmount) {
        return new PatternResourceEntry(kind, resourceId, Math.clamp(newAmount, MIN_AMOUNT, MAX_AMOUNT));
    }

    public boolean sameType(@Nullable PatternResourceEntry other) {
        return other != null && kind == other.kind && resourceId.equals(other.resourceId);
    }

    public @Nullable FluidResource toFluidResource() {
        if (kind != Kind.FLUID || !BuiltInRegistries.FLUID.containsKey(resourceId)) {
            return null;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getValue(resourceId);
        return fluid == null || fluid == Fluids.EMPTY ? null : FluidResource.of(fluid);
    }

    public @Nullable ChemicalResource toChemicalResource() {
        if (kind != Kind.GAS) {
            return null;
        }
        ChemicalResource res = ChemicalResource.of(resourceId);
        return res.isEmpty() ? null : res;
    }

    public String displayName() {
        if (kind == Kind.FLUID) {
            FluidResource res = toFluidResource();
            return res != null ? res.getHoverName().getString() : resourceId.toString();
        }
        ChemicalResource res = toChemicalResource();
        return res != null ? res.getHoverName().getString() : resourceId.toString();
    }

    public String formatAmount() {
        return kind == Kind.FLUID ? FluidFormat.formatAmount(amount) : GasFormat.formatAmount(amount);
    }

    public String compactAmount() {
        return kind == Kind.FLUID ? FluidFormat.compactCellAmount(amount) : GasFormat.compactCellAmount(amount);
    }

    public String exactMillibuckets() {
        return String.format(Locale.ROOT, "%,d mB", amount);
    }
}
