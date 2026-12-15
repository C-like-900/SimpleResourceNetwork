package io.github.c_like_900.simpleresourcenetwork.network;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

/**
 * Shared 7-resource transfer engine for universal Import Bus and Export Bus ticks: Items, Fluids, FE Energy, Gases
 * (Mekanism + SRN), Experience, Source (Ars Nouveau), and Souls (Industrial Foregoing), with loop protection against
 * nodes belonging to the same network.
 */
public final class UniversalBusTransfer {
    private static final int FLUID_MB_PER_ITEM_UNIT = 250;
    private static final int GAS_MB_PER_ITEM_UNIT = 250;
    private static final int ENERGY_FE_PER_ITEM_UNIT = 1_024;
    private static final int XP_PER_ITEM_UNIT = 25;
    private static final int SOURCE_PER_ITEM_UNIT = 25;

    private UniversalBusTransfer() {}

    public static long fluidBatch(int itemBatch) {
        return Math.max(250L, (long) itemBatch * FLUID_MB_PER_ITEM_UNIT);
    }

    public static long gasBatch(int itemBatch) {
        return Math.max(250L, (long) itemBatch * GAS_MB_PER_ITEM_UNIT);
    }

    public static long energyBatch(int itemBatch) {
        return Math.max(512L, (long) itemBatch * ENERGY_FE_PER_ITEM_UNIT);
    }

    public static long xpBatch(int itemBatch) {
        return Math.max(25L, (long) itemBatch * XP_PER_ITEM_UNIT);
    }

    public static long sourceBatch(int itemBatch) {
        return Math.max(25L, (long) itemBatch * SOURCE_PER_ITEM_UNIT);
    }

    public static long soulBatch(int itemBatch) {
        return Math.max(1L, itemBatch / 2L);
    }

    public static void executeImport(
            Level level,
            BlockPos busPos,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            int filterMode,
            int itemBatch) {
        importItems(level, busPos, targetPos, accessSide, network, filter, blacklist, filterMode, itemBatch);
        importFluids(level, targetPos, accessSide, network, filter, blacklist, fluidBatch(itemBatch));
        importGases(level, targetPos, accessSide, network, filter, blacklist, gasBatch(itemBatch));
        importPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.ENERGY,
                energyBatch(itemBatch));
        importPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.EXPERIENCE,
                xpBatch(itemBatch));
        importPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.SOURCE,
                sourceBatch(itemBatch));
        importPool(
                level, targetPos, accessSide, network, filter, blacklist, NetworkPoolType.SOULS, soulBatch(itemBatch));
    }

    public static void executeExport(
            Level level,
            BlockPos busPos,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            int filterMode,
            int itemBatch) {
        exportItems(level, busPos, targetPos, accessSide, network, filter, blacklist, filterMode, itemBatch);
        exportFluids(level, targetPos, accessSide, network, filter, blacklist, fluidBatch(itemBatch));
        exportGases(level, targetPos, accessSide, network, filter, blacklist, gasBatch(itemBatch));
        exportPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.ENERGY,
                energyBatch(itemBatch));
        exportPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.EXPERIENCE,
                xpBatch(itemBatch));
        exportPool(
                level,
                targetPos,
                accessSide,
                network,
                filter,
                blacklist,
                NetworkPoolType.SOURCE,
                sourceBatch(itemBatch));
        exportPool(
                level, targetPos, accessSide, network, filter, blacklist, NetworkPoolType.SOULS, soulBatch(itemBatch));
    }

    // --- Items ---

    private static void importItems(
            Level level,
            BlockPos busPos,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            int filterMode,
            int stackLimit) {
        ResourceHandler<ItemResource> handler = resolveItemHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        int remainingLimit = stackLimit;
        for (int slot = 0; slot < handler.size() && remainingLimit > 0; slot++) {
            ItemResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty()) {
                continue;
            }
            ItemStack preview = ItemUtil.getStack(handler, slot);
            if (!filter.matchesItem(preview, blacklist, filterMode)) {
                continue;
            }
            int toExtract = Math.min(remainingLimit, preview.getCount());
            ItemStack candidate = resource.toStack(toExtract);
            ItemStack remainder = network.insertItem(candidate, true);
            int accepted = candidate.getCount() - remainder.getCount();
            if (accepted > 0) {
                int extracted = 0;
                try (Transaction transaction = Transaction.openRoot()) {
                    extracted = handler.extract(slot, resource, accepted, transaction);
                    if (extracted > 0) {
                        transaction.commit();
                    }
                }
                if (extracted > 0) {
                    ItemStack dropped = network.insertItem(resource.toStack(extracted), false);
                    if (!dropped.isEmpty()) {
                        Containers.dropItemStack(level, busPos.getX(), busPos.getY(), busPos.getZ(), dropped);
                    }
                    remainingLimit -= extracted;
                }
            }
        }
    }

    private static void exportItems(
            Level level,
            BlockPos busPos,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            int filterMode,
            int stackLimit) {
        ResourceHandler<ItemResource> handler = resolveItemHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        int remainingLimit = stackLimit;
        if (!blacklist) {
            if (filterMode == 0) {
                for (int i = 0; i < UniversalBusFilter.SLOTS && remainingLimit > 0; i++) {
                    BusFilterEntry entry = filter.get(i);
                    if (entry.kind() != BusFilterEntry.Kind.ITEM) {
                        continue;
                    }
                    remainingLimit -= exportItemStack(level, busPos, network, handler, entry.item(), remainingLimit);
                }
            } else {
                for (ItemStack stored : network.getAllStoredItems()) {
                    if (remainingLimit <= 0) {
                        break;
                    }
                    if (!stored.isEmpty() && filter.containsItem(stored, filterMode)) {
                        remainingLimit -= exportItemStack(level, busPos, network, handler, stored, remainingLimit);
                    }
                }
            }
        } else {
            for (ItemStack stored : network.getAllStoredItems()) {
                if (remainingLimit <= 0) {
                    break;
                }
                if (!stored.isEmpty() && !filter.containsItem(stored, filterMode)) {
                    remainingLimit -= exportItemStack(level, busPos, network, handler, stored, remainingLimit);
                }
            }
        }
    }

    private static int exportItemStack(
            Level level,
            BlockPos busPos,
            ResourceNetwork network,
            ResourceHandler<ItemResource> handler,
            ItemStack target,
            int stackLimit) {
        ItemStack simulatedExtract = network.extractItem(target, stackLimit, true);
        if (simulatedExtract.isEmpty()) {
            return 0;
        }
        ItemStack remainder = ItemUtil.insertItemReturnRemaining(handler, simulatedExtract, true, null);
        int accepted = simulatedExtract.getCount() - remainder.getCount();
        if (accepted <= 0) {
            return 0;
        }
        ItemStack actualExtract = network.extractItem(target, accepted, false);
        if (actualExtract.isEmpty()) {
            return 0;
        }
        ItemStack uninserted = ItemUtil.insertItemReturnRemaining(handler, actualExtract, false, null);
        if (!uninserted.isEmpty()) {
            ItemStack reinserted = network.insertItem(uninserted, false);
            if (!reinserted.isEmpty()) {
                Containers.dropItemStack(
                        level, busPos.getX() + 0.5, busPos.getY() + 0.5, busPos.getZ() + 0.5, reinserted);
            }
        }
        return actualExtract.getCount() - uninserted.getCount();
    }

    // --- Fluids ---

    private static void importFluids(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            long maxMb) {
        if (isSameNetworkFluidStorage(level, targetPos, network)) {
            return;
        }
        ResourceHandler<FluidResource> handler = resolveFluidHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        int remaining = (int) Math.min(Integer.MAX_VALUE, maxMb);
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
            FluidResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty() || !filter.matchesFluid(resource, blacklist)) {
                continue;
            }
            long avail = handler.getAmountAsLong(slot);
            if (avail <= 0L) {
                continue;
            }
            int want = (int) Math.min(remaining, avail);
            int accepted = 0;
            try (Transaction sim = Transaction.openRoot()) {
                int extracted = handler.extract(slot, resource, want, sim);
                if (extracted > 0) {
                    accepted = network.insertFluid(resource, extracted, sim);
                }
            } catch (RuntimeException ignored) {
                continue;
            }
            if (accepted <= 0) {
                continue;
            }
            try (Transaction tx = Transaction.openRoot()) {
                int extracted = handler.extract(slot, resource, accepted, tx);
                if (extracted > 0 && network.insertFluid(resource, extracted, tx) == extracted) {
                    tx.commit();
                    remaining -= extracted;
                }
            } catch (RuntimeException ignored) {
                // Ignore broken external fluid handlers.
            }
        }
    }

    private static void exportFluids(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            long maxMb) {
        if (isSameNetworkFluidStorage(level, targetPos, network)) {
            return;
        }
        ResourceHandler<FluidResource> handler = resolveFluidHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        int remaining = (int) Math.min(Integer.MAX_VALUE, maxMb);
        if (!blacklist) {
            for (int i = 0; i < UniversalBusFilter.SLOTS && remaining > 0; i++) {
                BusFilterEntry entry = filter.get(i);
                if (entry.kind() != BusFilterEntry.Kind.FLUID) {
                    continue;
                }
                FluidResource res = entry.toFluidResource();
                if (res != null) {
                    remaining -= exportFluidResource(network, handler, res, remaining);
                }
            }
        } else {
            for (ResourceNetwork.FluidEntry stored : network.getAllStoredFluids()) {
                if (remaining <= 0) {
                    break;
                }
                if (!stored.resource().isEmpty() && !filter.containsFluid(stored.resource())) {
                    remaining -= exportFluidResource(network, handler, stored.resource(), remaining);
                }
            }
        }
    }

    private static int exportFluidResource(
            ResourceNetwork network, ResourceHandler<FluidResource> handler, FluidResource resource, int maxMb) {
        if (maxMb <= 0) {
            return 0;
        }
        int accepted = 0;
        try (Transaction sim = Transaction.openRoot()) {
            int extracted = network.extractFluid(resource, maxMb, sim);
            if (extracted > 0) {
                int left = extracted;
                for (int slot = 0, size = handler.size(); slot < size && left > 0; slot++) {
                    left -= handler.insert(slot, resource, left, sim);
                }
                accepted = extracted - left;
            }
        } catch (RuntimeException ignored) {
            return 0;
        }
        if (accepted <= 0) {
            return 0;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = network.extractFluid(resource, accepted, tx);
            if (extracted <= 0) {
                return 0;
            }
            int left = extracted;
            for (int slot = 0, size = handler.size(); slot < size && left > 0; slot++) {
                left -= handler.insert(slot, resource, left, tx);
            }
            if (left == 0) {
                tx.commit();
                return extracted;
            }
        } catch (RuntimeException ignored) {
            // Roll back cleanly on external handler failure.
        }
        return 0;
    }

    // --- Gases / Chemicals ---

    private static void importGases(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            long maxMb) {
        if (isSameNetworkChemicalStorage(level, targetPos, network)) {
            return;
        }
        IChemicalStorageHandler handler = resolveChemicalHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        long remaining = maxMb;
        for (int slot = 0, size = handler.size(); slot < size && remaining > 0L; slot++) {
            ChemicalResource resource = handler.getResource(slot);
            if (resource == null || resource.isEmpty() || !filter.matchesChemical(resource, blacklist)) {
                continue;
            }
            long avail = handler.getAmount(slot);
            if (avail <= 0L) {
                continue;
            }
            long want = Math.min(remaining, avail);
            long canInsert = network.insertChemical(resource, want, true);
            if (canInsert <= 0L) {
                continue;
            }
            long extracted = handler.extract(slot, resource, canInsert, false);
            if (extracted > 0L) {
                long inserted = network.insertChemical(resource, extracted, false);
                if (inserted < extracted) {
                    handler.insert(slot, resource, extracted - inserted, false);
                }
                remaining -= inserted;
            }
        }
    }

    private static void exportGases(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            long maxMb) {
        if (isSameNetworkChemicalStorage(level, targetPos, network)) {
            return;
        }
        IChemicalStorageHandler handler = resolveChemicalHandler(level, targetPos, accessSide);
        if (handler == null) {
            return;
        }
        long remaining = maxMb;
        if (!blacklist) {
            for (int i = 0; i < UniversalBusFilter.SLOTS && remaining > 0L; i++) {
                BusFilterEntry entry = filter.get(i);
                if (entry.kind() != BusFilterEntry.Kind.GAS) {
                    continue;
                }
                ChemicalResource res = entry.toChemicalResource();
                if (res != null) {
                    remaining -= exportChemicalResource(network, handler, res, remaining);
                }
            }
        } else {
            for (ResourceNetwork.ChemicalEntry stored : network.getAllStoredChemicals()) {
                if (remaining <= 0L) {
                    break;
                }
                if (!stored.resource().isEmpty() && !filter.containsChemical(stored.resource())) {
                    remaining -= exportChemicalResource(network, handler, stored.resource(), remaining);
                }
            }
        }
    }

    private static long exportChemicalResource(
            ResourceNetwork network, IChemicalStorageHandler handler, ChemicalResource resource, long maxMb) {
        long canExtract = network.extractChemical(resource, maxMb, true);
        if (canExtract <= 0L) {
            return 0L;
        }
        long canAccept = MekanismChemicalBridge.insertAcrossSlots(handler, resource, canExtract, true);
        if (canAccept <= 0L) {
            return 0L;
        }
        long extracted = network.extractChemical(resource, canAccept, false);
        if (extracted <= 0L) {
            return 0L;
        }
        long inserted = MekanismChemicalBridge.insertAcrossSlots(handler, resource, extracted, false);
        if (inserted < extracted) {
            network.insertChemical(resource, extracted - inserted, false);
        }
        return inserted;
    }

    // --- Single-Resource Pools: Energy (FE), Experience (XP), Source (Ars Nouveau), Souls (IF) ---

    private static void importPool(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            NetworkPoolType type,
            long maxAmount) {
        if (maxAmount <= 0L || !filter.matchesPool(type, blacklist)) {
            return;
        }
        if (isSameNetworkPoolStorage(level, targetPos, network, type)) {
            return;
        }
        ResourceNetwork.PoolSummary summary = network.getPoolSummary(type);
        long free = Math.max(0L, summary.capacity() - summary.stored());
        long want = Math.min(maxAmount, free);
        if (want <= 0L) {
            return;
        }

        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway) {
            if (gateway.getNetwork() != network) {
                long extracted = gateway.extractGatewayPool(type, want);
                if (extracted > 0L) {
                    long inserted = network.insertPool(type, extracted);
                    if (inserted < extracted) {
                        gateway.insertGatewayPool(type, extracted - inserted);
                    }
                }
            }
            return;
        }

        switch (type) {
            case ENERGY -> {
                EnergyHandler energy = resolveEnergyHandler(level, targetPos, accessSide);
                if (energy == null) {
                    return;
                }
                int chunk = (int) Math.min(Integer.MAX_VALUE, want);
                int canExtract;
                try (Transaction sim = Transaction.openRoot()) {
                    canExtract = energy.extract(chunk, sim);
                } catch (RuntimeException ignored) {
                    return;
                }
                if (canExtract <= 0) {
                    return;
                }
                int extracted;
                try (Transaction tx = Transaction.openRoot()) {
                    extracted = energy.extract(canExtract, tx);
                    if (extracted > 0) {
                        tx.commit();
                    }
                } catch (RuntimeException ignored) {
                    return;
                }
                if (extracted <= 0) {
                    return;
                }
                long inserted = network.insertPool(NetworkPoolType.ENERGY, extracted);
                if (inserted < extracted) {
                    int refund = (int) Math.min(Integer.MAX_VALUE, extracted - inserted);
                    try (Transaction refundTx = Transaction.openRoot()) {
                        if (energy.insert(refund, refundTx) > 0) {
                            refundTx.commit();
                        }
                    } catch (RuntimeException ignored) {
                        // External handler declined refund.
                    }
                }
            }
            case EXPERIENCE -> {
                if (targetEntity instanceof XpObeliskBlockEntity obelisk) {
                    long extracted = obelisk.extractXp(want);
                    if (extracted > 0L) {
                        long inserted = network.insertPool(NetworkPoolType.EXPERIENCE, extracted);
                        if (inserted < extracted) {
                            obelisk.insertXp(extracted - inserted);
                        }
                    }
                }
            }
            case SOURCE -> {
                if (targetEntity instanceof SourceVesselBlockEntity vessel) {
                    long extracted = vessel.extractSource(want);
                    if (extracted > 0L) {
                        long inserted = network.insertPool(NetworkPoolType.SOURCE, extracted);
                        if (inserted < extracted) {
                            vessel.insertSource(extracted - inserted);
                        }
                    }
                } else {
                    int pulled =
                            ArsNouveauBridge.pullFromBlock(
                                    level, targetPos, accessSide, (int) Math.min(Integer.MAX_VALUE, want));
                    if (pulled > 0) {
                        long inserted = network.insertPool(NetworkPoolType.SOURCE, pulled);
                        if (inserted < pulled) {
                            ArsNouveauBridge.pushToBlock(level, targetPos, accessSide, (int) (pulled - inserted));
                        }
                    }
                }
            }
            case SOULS -> {
                if (targetEntity instanceof SoulPhylacteryBlockEntity phylactery) {
                    long extracted = phylactery.extractSouls(want);
                    if (extracted > 0L) {
                        long inserted = network.insertPool(NetworkPoolType.SOULS, extracted);
                        if (inserted < extracted) {
                            phylactery.insertSouls(extracted - inserted);
                        }
                    }
                } else {
                    int pulled =
                            IndustrialForegoingSoulsBridge.pullFromBlock(
                                    level, targetPos, accessSide, (int) Math.min(Integer.MAX_VALUE, want));
                    if (pulled > 0) {
                        long inserted = network.insertPool(NetworkPoolType.SOULS, pulled);
                        if (inserted < pulled) {
                            IndustrialForegoingSoulsBridge.pushToBlock(
                                    level, targetPos, accessSide, (int) (pulled - inserted));
                        }
                    }
                }
            }
        }
    }

    private static void exportPool(
            Level level,
            BlockPos targetPos,
            Direction accessSide,
            ResourceNetwork network,
            UniversalBusFilter filter,
            boolean blacklist,
            NetworkPoolType type,
            long maxAmount) {
        if (maxAmount <= 0L) {
            return;
        }
        boolean allowed = blacklist ? !filter.containsEssence(type) : filter.containsEssence(type);
        if (!allowed) {
            return;
        }
        if (isSameNetworkPoolStorage(level, targetPos, network, type)) {
            return;
        }
        ResourceNetwork.PoolSummary summary = network.getPoolSummary(type);
        long want = Math.min(maxAmount, summary.stored());
        if (want <= 0L) {
            return;
        }

        BlockEntity targetEntity = level.getBlockEntity(targetPos);
        if (targetEntity instanceof NetworkGatewayBlockEntity gateway) {
            if (gateway.getNetwork() != network) {
                long extracted = network.extractPool(type, want);
                if (extracted > 0L) {
                    long inserted = gateway.insertGatewayPool(type, extracted);
                    if (inserted < extracted) {
                        network.insertPool(type, extracted - inserted);
                    }
                }
            }
            return;
        }

        switch (type) {
            case ENERGY -> {
                EnergyHandler energy = resolveEnergyHandler(level, targetPos, accessSide);
                if (energy == null) {
                    return;
                }
                int chunk = (int) Math.min(Integer.MAX_VALUE, want);
                int canAccept;
                try (Transaction sim = Transaction.openRoot()) {
                    canAccept = energy.insert(chunk, sim);
                } catch (RuntimeException ignored) {
                    return;
                }
                if (canAccept <= 0) {
                    return;
                }
                long extracted = network.extractPool(NetworkPoolType.ENERGY, canAccept);
                if (extracted <= 0L) {
                    return;
                }
                int inserted = 0;
                try (Transaction tx = Transaction.openRoot()) {
                    inserted = energy.insert((int) extracted, tx);
                    if (inserted > 0) {
                        tx.commit();
                    }
                } catch (RuntimeException ignored) {
                    inserted = 0;
                }
                if (inserted < extracted) {
                    network.insertPool(NetworkPoolType.ENERGY, extracted - inserted);
                }
            }
            case EXPERIENCE -> {
                if (targetEntity instanceof XpObeliskBlockEntity obelisk) {
                    long extracted = network.extractPool(NetworkPoolType.EXPERIENCE, want);
                    if (extracted > 0L) {
                        long inserted = obelisk.insertXp(extracted);
                        if (inserted < extracted) {
                            network.insertPool(NetworkPoolType.EXPERIENCE, extracted - inserted);
                        }
                    }
                }
            }
            case SOURCE -> {
                if (targetEntity instanceof SourceVesselBlockEntity vessel) {
                    long extracted = network.extractPool(NetworkPoolType.SOURCE, want);
                    if (extracted > 0L) {
                        long inserted = vessel.insertSource(extracted);
                        if (inserted < extracted) {
                            network.insertPool(NetworkPoolType.SOURCE, extracted - inserted);
                        }
                    }
                } else {
                    long extracted = network.extractPool(NetworkPoolType.SOURCE, want);
                    if (extracted > 0L) {
                        int pushed =
                                ArsNouveauBridge.pushToBlock(
                                        level, targetPos, accessSide, (int) Math.min(Integer.MAX_VALUE, extracted));
                        if (pushed < extracted) {
                            network.insertPool(NetworkPoolType.SOURCE, extracted - pushed);
                        }
                    }
                }
            }
            case SOULS -> {
                if (targetEntity instanceof SoulPhylacteryBlockEntity phylactery) {
                    long extracted = network.extractPool(NetworkPoolType.SOULS, want);
                    if (extracted > 0L) {
                        long inserted = phylactery.insertSouls(extracted);
                        if (inserted < extracted) {
                            network.insertPool(NetworkPoolType.SOULS, extracted - inserted);
                        }
                    }
                } else {
                    long extracted = network.extractPool(NetworkPoolType.SOULS, want);
                    if (extracted > 0L) {
                        int pushed =
                                IndustrialForegoingSoulsBridge.pushToBlock(
                                        level, targetPos, accessSide, (int) Math.min(Integer.MAX_VALUE, extracted));
                        if (pushed < extracted) {
                            network.insertPool(NetworkPoolType.SOULS, extracted - pushed);
                        }
                    }
                }
            }
        }
    }

    // --- Handler resolution & loop protection ---

    private static @Nullable ResourceHandler<ItemResource> resolveItemHandler(
            Level level, BlockPos targetPos, Direction accessSide) {
        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, targetPos, accessSide);
        return handler != null ? handler : level.getCapability(Capabilities.Item.BLOCK, targetPos, null);
    }

    private static @Nullable ResourceHandler<FluidResource> resolveFluidHandler(
            Level level, BlockPos targetPos, Direction accessSide) {
        ResourceHandler<FluidResource> handler = level.getCapability(Capabilities.Fluid.BLOCK, targetPos, accessSide);
        return handler != null ? handler : level.getCapability(Capabilities.Fluid.BLOCK, targetPos, null);
    }

    private static @Nullable EnergyHandler resolveEnergyHandler(Level level, BlockPos targetPos, Direction accessSide) {
        EnergyHandler handler = level.getCapability(Capabilities.Energy.BLOCK, targetPos, accessSide);
        return handler != null ? handler : level.getCapability(Capabilities.Energy.BLOCK, targetPos, null);
    }

    public static @Nullable IChemicalStorageHandler resolveChemicalHandler(
            Level level, BlockPos targetPos, Direction accessSide) {
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof IChemicalStorageNode nativeNode) {
            return nativeNode.getChemicalHandler();
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getChemicalHandler();
        }
        if (be instanceof InterfaceBlockEntity networkInterface) {
            return networkInterface.getChemicalHandler();
        }
        return MekanismChemicalBridge.getBlockHandler(level, targetPos, accessSide);
    }

    private static boolean isSameNetworkFluidStorage(Level level, BlockPos targetPos, ResourceNetwork network) {
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof INetworkNode node && node.getNetwork() == network) {
            return true;
        }
        return network.isFluidStorageExposed(level, targetPos);
    }

    private static boolean isSameNetworkChemicalStorage(Level level, BlockPos targetPos, ResourceNetwork network) {
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof INetworkNode node && node.getNetwork() == network) {
            return true;
        }
        return network.isChemicalStorageExposed(level, targetPos);
    }

    private static boolean isSameNetworkPoolStorage(
            Level level, BlockPos targetPos, ResourceNetwork network, NetworkPoolType type) {
        BlockEntity be = level.getBlockEntity(targetPos);
        if (be instanceof ControllerBlockEntity controller && controller.getNetwork() == network) {
            return true;
        }
        if (be instanceof INetworkNode node && node.getNetwork() == network) {
            return true;
        }
        return type == NetworkPoolType.ENERGY && network.isStorageBusEnergyTarget(level, targetPos);
    }
}
