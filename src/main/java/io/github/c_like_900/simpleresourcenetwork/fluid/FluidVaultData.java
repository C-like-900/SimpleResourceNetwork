package io.github.c_like_900.simpleresourcenetwork.fluid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Immutable portable fluid cells for the Fluid Vault (Гидрохранилище). */
public record FluidVaultData(List<Cell> cells) {
    public static final int MAX_CELLS = 54;
    public static final int MAX_CELL_CAPACITY_MB = 1_000_000_000;
    public static final FluidVaultData EMPTY = new FluidVaultData(List.of());

    public record Cell(int slot, FluidResource fluid, int amount) {
        private record SavedCell(int slot, FluidResource fluid, int amount) {}

        private static final Codec<SavedCell> SAVED_CODEC =
                RecordCodecBuilder.create(
                        instance ->
                                instance.group(
                                                Codec.intRange(0, MAX_CELLS - 1)
                                                        .fieldOf("slot")
                                                        .forGetter(SavedCell::slot),
                                                FluidResource.CODEC.fieldOf("fluid").forGetter(SavedCell::fluid),
                                                Codec.intRange(1, MAX_CELL_CAPACITY_MB)
                                                        .fieldOf("amount")
                                                        .forGetter(SavedCell::amount))
                                        .apply(instance, SavedCell::new));

        public static final Codec<Cell> CODEC =
                SAVED_CODEC.flatXmap(
                        saved -> {
                            try {
                                return DataResult.success(new Cell(saved.slot(), saved.fluid(), saved.amount()));
                            } catch (IllegalArgumentException invalid) {
                                return DataResult.error(invalid::getMessage);
                            }
                        },
                        cell -> DataResult.success(new SavedCell(cell.slot(), cell.fluid(), cell.amount())));

        public Cell {
            if (slot < 0
                    || slot >= MAX_CELLS
                    || fluid == null
                    || fluid.isEmpty()
                    || amount <= 0
                    || amount > MAX_CELL_CAPACITY_MB) {
                throw new IllegalArgumentException("Invalid fluid vault cell");
            }
        }
    }

    public static final Codec<FluidVaultData> CODEC =
            Cell.CODEC
                    .listOf(0, MAX_CELLS)
                    .flatXmap(
                            cells -> {
                                try {
                                    return DataResult.success(new FluidVaultData(cells));
                                } catch (IllegalArgumentException invalid) {
                                    return DataResult.error(invalid::getMessage);
                                }
                            },
                            data -> DataResult.success(data.cells()));

    public static final StreamCodec<RegistryFriendlyByteBuf, FluidVaultData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public FluidVaultData {
        if (cells == null || cells.size() > MAX_CELLS) {
            throw new IllegalArgumentException("Invalid fluid vault cell list");
        }
        Set<Integer> occupied = new HashSet<>();
        for (Cell cell : cells) {
            if (cell == null || !occupied.add(cell.slot())) {
                throw new IllegalArgumentException("Duplicate or missing fluid vault cell");
            }
        }
        cells = List.copyOf(cells);
    }

    public long getTotalStoredMb() {
        long total = 0L;
        for (Cell cell : cells) {
            total += cell.amount();
        }
        return total;
    }
}
