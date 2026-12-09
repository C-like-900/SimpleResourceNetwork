package io.github.c_like_900.simpleresourcenetwork.gas;

/**
 * Multi-tank chemical/gas storage handler using 64-bit millibucket amounts, mapping cleanly onto Mekanism's {@code
 * IChemicalHandler} while remaining completely independent of Mekanism at compile time.
 */
public interface IChemicalStorageHandler {
    int size();

    ChemicalResource getResource(int slot);

    long getAmount(int slot);

    long getCapacity(int slot, ChemicalResource resource);

    boolean isValid(int slot, ChemicalResource resource);

    /** Inserts up to {@code amount} mB into {@code slot} and returns the amount accepted. */
    long insert(int slot, ChemicalResource resource, long amount, boolean simulate);

    /**
     * Extracts up to {@code amount} mB of {@code resource} (or any stored chemical when {@code resource.isEmpty()})
     * from {@code slot} and returns the amount extracted.
     */
    long extract(int slot, ChemicalResource resource, long amount, boolean simulate);
}
