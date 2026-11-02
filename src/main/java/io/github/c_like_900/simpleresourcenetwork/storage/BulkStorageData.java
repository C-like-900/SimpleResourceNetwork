package io.github.c_like_900.simpleresourcenetwork.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Counts are separate from immutable item identities, so no oversized ItemStack is ever serialized. */
public record BulkStorageData(List<Cell> cells) {
    public static final int MAX_CELLS = 54;
    public static final int MAX_CELL_CAPACITY = 4_096;
    public static final BulkStorageData EMPTY = new BulkStorageData(List.of());

    public record Cell(int slot, ItemResource resource, int count) {
        private record SavedCell(int slot, ItemResource resource, int count) {}

        private static final Codec<SavedCell> SAVED_CODEC =
                RecordCodecBuilder.create(
                        instance ->
                                instance.group(
                                                Codec.intRange(0, MAX_CELLS - 1)
                                                        .fieldOf("slot")
                                                        .forGetter(SavedCell::slot),
                                                ItemResource.CODEC.fieldOf("resource").forGetter(SavedCell::resource),
                                                Codec.intRange(1, MAX_CELL_CAPACITY)
                                                        .fieldOf("count")
                                                        .forGetter(SavedCell::count))
                                        .apply(instance, SavedCell::new));
        // Invalid component combinations can decode to an empty ItemResource. Report a codec
        // error instead of allowing the invariant-checking constructor to escape the decoder.
        public static final Codec<Cell> CODEC =
                SAVED_CODEC.flatXmap(
                        saved -> {
                            try {
                                return DataResult.success(new Cell(saved.slot(), saved.resource(), saved.count()));
                            } catch (IllegalArgumentException invalidCell) {
                                return DataResult.error(invalidCell::getMessage);
                            }
                        },
                        cell -> DataResult.success(new SavedCell(cell.slot(), cell.resource(), cell.count())));

        public Cell {
            if (slot < 0
                    || slot >= MAX_CELLS
                    || resource == null
                    || resource.isEmpty()
                    || count <= 0
                    || count > MAX_CELL_CAPACITY) {
                throw new IllegalArgumentException("Invalid bulk storage cell");
            }
        }
    }

    public static final Codec<BulkStorageData> CODEC =
            Cell.CODEC
                    .listOf(0, MAX_CELLS)
                    .flatXmap(
                            cells -> {
                                try {
                                    return DataResult.success(new BulkStorageData(cells));
                                } catch (IllegalArgumentException invalidState) {
                                    return DataResult.error(invalidState::getMessage);
                                }
                            },
                            data -> DataResult.success(data.cells()));
    public static final StreamCodec<RegistryFriendlyByteBuf, BulkStorageData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public BulkStorageData {
        if (cells == null || cells.size() > MAX_CELLS) {
            throw new IllegalArgumentException("Invalid bulk storage cell list");
        }
        Set<Integer> occupied = new HashSet<>();
        for (Cell cell : cells) {
            if (cell == null || !occupied.add(cell.slot())) {
                throw new IllegalArgumentException("Duplicate or missing bulk storage cell");
            }
        }
        cells = List.copyOf(cells);
    }

    public int getTotalStored() {
        int total = 0;
        for (Cell cell : cells) {
            total += cell.count();
        }
        return total;
    }
}
