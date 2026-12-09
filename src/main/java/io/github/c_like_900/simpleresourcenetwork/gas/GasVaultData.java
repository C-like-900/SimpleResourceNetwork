package io.github.c_like_900.simpleresourcenetwork.gas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Immutable portable gas cells for the Gas Vault (Газохранилище). */
public record GasVaultData(List<Cell> cells) {
    public static final int MAX_CELLS = 54;
    public static final long MAX_CELL_CAPACITY_MB = 1_000_000_000_000L;
    public static final GasVaultData EMPTY = new GasVaultData(List.of());

    public record Cell(int slot, ChemicalResource chemical, long amount) {
        private record SavedCell(int slot, ChemicalResource chemical, long amount) {}

        private static final Codec<SavedCell> SAVED_CODEC =
                RecordCodecBuilder.create(
                        instance ->
                                instance.group(
                                                Codec.intRange(0, MAX_CELLS - 1)
                                                        .fieldOf("slot")
                                                        .forGetter(SavedCell::slot),
                                                ChemicalResource.CODEC
                                                        .fieldOf("chemical")
                                                        .forGetter(SavedCell::chemical),
                                                Codec.LONG
                                                        .validate(
                                                                val ->
                                                                        val >= 1L && val <= MAX_CELL_CAPACITY_MB
                                                                                ? DataResult.success(val)
                                                                                : DataResult.error(
                                                                                        () ->
                                                                                                "Cell amount out of"
                                                                                                        + " range"))
                                                        .fieldOf("amount")
                                                        .forGetter(SavedCell::amount))
                                        .apply(instance, SavedCell::new));

        public static final Codec<Cell> CODEC =
                SAVED_CODEC.flatXmap(
                        saved -> {
                            try {
                                return DataResult.success(new Cell(saved.slot(), saved.chemical(), saved.amount()));
                            } catch (IllegalArgumentException invalid) {
                                return DataResult.error(invalid::getMessage);
                            }
                        },
                        cell -> DataResult.success(new SavedCell(cell.slot(), cell.chemical(), cell.amount())));

        public Cell {
            if (slot < 0
                    || slot >= MAX_CELLS
                    || chemical == null
                    || chemical.isEmpty()
                    || amount <= 0L
                    || amount > MAX_CELL_CAPACITY_MB) {
                throw new IllegalArgumentException("Invalid gas vault cell");
            }
        }
    }

    public static final Codec<GasVaultData> CODEC =
            Cell.CODEC
                    .listOf(0, MAX_CELLS)
                    .flatXmap(
                            cells -> {
                                try {
                                    return DataResult.success(new GasVaultData(cells));
                                } catch (IllegalArgumentException invalid) {
                                    return DataResult.error(invalid::getMessage);
                                }
                            },
                            data -> DataResult.success(data.cells()));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasVaultData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public GasVaultData {
        if (cells == null || cells.size() > MAX_CELLS) {
            throw new IllegalArgumentException("Invalid gas vault cell list");
        }
        Set<Integer> occupied = new HashSet<>();
        for (Cell cell : cells) {
            if (cell == null || !occupied.add(cell.slot())) {
                throw new IllegalArgumentException("Duplicate or missing gas vault cell");
            }
        }
        cells = List.copyOf(cells);
    }

    public long getTotalStoredMb() {
        long total = 0L;
        for (Cell cell : cells) {
            total = Long.MAX_VALUE - total < cell.amount() ? Long.MAX_VALUE : total + cell.amount();
        }
        return total;
    }
}
