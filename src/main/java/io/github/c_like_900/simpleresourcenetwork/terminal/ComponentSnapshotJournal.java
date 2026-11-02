package io.github.c_like_900.simpleresourcenetwork.terminal;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;

/** Component credit participates in the same transaction as the resource debit, including missing legacy data. */
final class ComponentSnapshotJournal extends SnapshotJournal<ComponentSnapshotJournal.Snapshot> {
    record Snapshot(TerminalData value) {}

    private final ItemStack terminal;

    ComponentSnapshotJournal(ItemStack terminal) {
        this.terminal = terminal;
    }

    @Override
    protected Snapshot createSnapshot() {
        return new Snapshot(terminal.get(TerminalFeature.DATA.get()));
    }

    @Override
    protected void revertToSnapshot(Snapshot previous) {
        if (previous.value() == null) {
            terminal.remove(TerminalFeature.DATA.get());
        } else {
            terminal.set(TerminalFeature.DATA.get(), previous.value());
        }
    }
}
