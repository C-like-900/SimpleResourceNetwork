package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;

/** Network node that directly exposes chemical/gas storage (Mekanism gases) to its connected ResourceNetwork. */
public interface IChemicalStorageNode extends INetworkNode {
    IChemicalStorageHandler getChemicalHandler();

    default int getChemicalPriority() {
        return 0;
    }
}
