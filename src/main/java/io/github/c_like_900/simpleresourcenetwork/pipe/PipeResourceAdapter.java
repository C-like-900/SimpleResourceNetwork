package io.github.c_like_900.simpleresourcenetwork.pipe;

import io.github.c_like_900.simpleresourcenetwork.blockentity.InterfaceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.MekanismChemicalBridge;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.gas.ChemicalResource;
import io.github.c_like_900.simpleresourcenetwork.gas.IChemicalStorageHandler;
import io.github.c_like_900.simpleresourcenetwork.gateway.NetworkGatewayBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.network.IChemicalStorageNode;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import org.jetbrains.annotations.Nullable;

/**
 * Transactional transfer and capability detection adapter covering all seven SRN pipe resource channels: Items, Fluids,
 * FE Energy, Gases (Mekanism + SRN), Experience (XpObelisk), Source (SourceVessel + Ars Nouveau), and Souls
 * (SoulPhylactery + Industrial Foregoing).
 */
public final class PipeResourceAdapter {
    private PipeResourceAdapter() {}

    /** Returns true when the block at {@code targetPos} (from {@code accessSide}) handles {@code channel}. */
    public static boolean supportsChannel(Level level, BlockPos targetPos, Direction accessSide, PipeChannel channel) {
        if (level == null || !level.isLoaded(targetPos)) {
            return false;
        }
        if (level.getBlockState(targetPos).getBlock() instanceof LogisticPipeBlock) {
            return false;
        }
        return switch (channel) {
            case ITEM -> level.getCapability(Capabilities.Item.BLOCK, targetPos, accessSide) != null;
            case FLUID -> level.getCapability(Capabilities.Fluid.BLOCK, targetPos, accessSide) != null;
            case ENERGY -> level.getCapability(Capabilities.Energy.BLOCK, targetPos, accessSide) != null;
            case GAS -> resolveChemicalHandler(level, targetPos, accessSide) != null;
            case EXPERIENCE ->
                    level.getBlockEntity(targetPos) instanceof XpObeliskBlockEntity
                            || level.getBlockEntity(targetPos) instanceof NetworkGatewayBlockEntity;
            case SOURCE ->
                    level.getBlockEntity(targetPos) instanceof SourceVesselBlockEntity
                            || level.getBlockEntity(targetPos) instanceof NetworkGatewayBlockEntity
                            || ArsNouveauBridge.inspectBlock(level, targetPos, accessSide) != null;
            case SOUL ->
                    level.getBlockEntity(targetPos) instanceof SoulPhylacteryBlockEntity
                            || level.getBlockEntity(targetPos) instanceof NetworkGatewayBlockEntity
                            || IndustrialForegoingSoulsBridge.inspectBlock(level, targetPos, accessSide) != null;
        };
    }

    /** Returns bitmask of channels supported by {@code targetPos} within {@code pipeType}'s capabilities. */
    public static int supportedMask(Level level, BlockPos targetPos, Direction accessSide, PipeType pipeType) {
        if (level == null || !level.isLoaded(targetPos)) {
            return 0;
        }
        if (level.getBlockState(targetPos).getBlock() instanceof LogisticPipeBlock) {
            return 0;
        }
        int mask = 0;
        for (PipeChannel channel : pipeType.channels()) {
            if (supportsChannel(level, targetPos, accessSide, channel)) {
                mask |= channel.bit();
            }
        }
        return mask;
    }

    public static boolean supportsAny(Level level, BlockPos targetPos, Direction accessSide, PipeType pipeType) {
        return supportedMask(level, targetPos, accessSide, pipeType) != 0;
    }

    /**
     * Transfers up to {@code maxAmount} units of {@code channel} from {@code srcPos}/{@code srcSide} into {@code
     * dstPos}/{@code dstSide}, enforcing both source and destination filters and atomic rollback semantics.
     */
    public static long transfer(
            Level level,
            PipeChannel channel,
            BlockPos srcPos,
            Direction srcSide,
            PipeChannelConfig srcConfig,
            @Nullable TerminalFilter srcNetworkFilter,
            BlockPos dstPos,
            Direction dstSide,
            PipeChannelConfig dstConfig,
            @Nullable TerminalFilter dstNetworkFilter,
            long maxAmount,
            boolean smartLogistics) {
        if (level == null || level.isClientSide() || maxAmount <= 0L) {
            return 0L;
        }
        if (srcPos.equals(dstPos)) {
            return 0L;
        }
        return switch (channel) {
            case ITEM ->
                    transferItems(
                            level,
                            srcPos,
                            srcSide,
                            srcConfig,
                            srcNetworkFilter,
                            dstPos,
                            dstSide,
                            dstConfig,
                            dstNetworkFilter,
                            (int) Math.min(Integer.MAX_VALUE, maxAmount),
                            smartLogistics);
            case FLUID ->
                    transferFluids(
                            level,
                            srcPos,
                            srcSide,
                            srcConfig,
                            dstPos,
                            dstSide,
                            dstConfig,
                            (int) Math.min(Integer.MAX_VALUE, maxAmount));
            case ENERGY ->
                    transferEnergy(
                            level, srcPos, srcSide, dstPos, dstSide, (int) Math.min(Integer.MAX_VALUE, maxAmount));
            case GAS -> transferGas(level, srcPos, srcSide, srcConfig, dstPos, dstSide, dstConfig, maxAmount);
            case EXPERIENCE -> transferExperience(level, srcPos, dstPos, maxAmount);
            case SOURCE -> transferSource(level, srcPos, srcSide, dstPos, dstSide, maxAmount);
            case SOUL -> transferSoul(level, srcPos, srcSide, dstPos, dstSide, maxAmount);
        };
    }

    private static long transferItems(
            Level level,
            BlockPos srcPos,
            Direction srcSide,
            PipeChannelConfig srcConfig,
            @Nullable TerminalFilter srcNetworkFilter,
            BlockPos dstPos,
            Direction dstSide,
            PipeChannelConfig dstConfig,
            @Nullable TerminalFilter dstNetworkFilter,
            int maxAmount,
            boolean smartLogistics) {
        ResourceHandler<ItemResource> src = level.getCapability(Capabilities.Item.BLOCK, srcPos, srcSide);
        ResourceHandler<ItemResource> dst = level.getCapability(Capabilities.Item.BLOCK, dstPos, dstSide);
        if (src == null || dst == null || src == dst) {
            return 0L;
        }
        int remaining = maxAmount;
        int totalMoved = 0;
        for (int slot = 0, size = src.size(); slot < size && remaining > 0; slot++) {
            ItemResource resource = src.getResource(slot);
            if (resource == null || resource.isEmpty()) {
                continue;
            }
            long available = src.getAmountAsLong(slot);
            if (available <= 0L) {
                continue;
            }
            ItemStack probeStack = resource.toStack(1);
            if (!matchesItemConfig(probeStack, srcConfig, srcNetworkFilter, smartLogistics, level)
                    || !matchesItemConfig(probeStack, dstConfig, dstNetworkFilter, smartLogistics, level)) {
                continue;
            }
            int toTry = (int) Math.min(remaining, Math.min(Integer.MAX_VALUE, available));
            int canMove;
            try (Transaction sim = Transaction.openRoot()) {
                int pulled = src.extract(slot, resource, toTry, sim);
                canMove = pulled > 0 ? dst.insert(resource, pulled, sim) : 0;
            } catch (RuntimeException ignored) {
                continue;
            }
            if (canMove <= 0) {
                continue;
            }
            try (Transaction tx = Transaction.openRoot()) {
                int pulled = src.extract(slot, resource, canMove, tx);
                int pushed = pulled > 0 ? dst.insert(resource, pulled, tx) : 0;
                if (pushed == pulled && pushed > 0) {
                    tx.commit();
                    totalMoved += pushed;
                    remaining -= pushed;
                }
            } catch (RuntimeException ignored) {
                // Transaction auto-aborts on failure.
            }
        }
        return totalMoved;
    }

    private static long transferFluids(
            Level level,
            BlockPos srcPos,
            Direction srcSide,
            PipeChannelConfig srcConfig,
            BlockPos dstPos,
            Direction dstSide,
            PipeChannelConfig dstConfig,
            int maxAmount) {
        ResourceHandler<FluidResource> src = level.getCapability(Capabilities.Fluid.BLOCK, srcPos, srcSide);
        ResourceHandler<FluidResource> dst = level.getCapability(Capabilities.Fluid.BLOCK, dstPos, dstSide);
        if (src == null || dst == null || src == dst) {
            return 0L;
        }
        int remaining = maxAmount;
        int totalMoved = 0;
        for (int slot = 0, size = src.size(); slot < size && remaining > 0; slot++) {
            FluidResource resource = src.getResource(slot);
            if (resource == null || resource.isEmpty()) {
                continue;
            }
            long available = src.getAmountAsLong(slot);
            if (available <= 0L) {
                continue;
            }
            Identifier fluidId = BuiltInRegistries.FLUID.getKey(resource.getFluid());
            String idStr = fluidId == null ? "" : fluidId.toString();
            if (!matchesResourceConfig(idStr, srcConfig) || !matchesResourceConfig(idStr, dstConfig)) {
                continue;
            }
            int toTry = (int) Math.min(remaining, Math.min(Integer.MAX_VALUE, available));
            int canMove;
            try (Transaction sim = Transaction.openRoot()) {
                int pulled = src.extract(slot, resource, toTry, sim);
                canMove = pulled > 0 ? dst.insert(resource, pulled, sim) : 0;
            } catch (RuntimeException ignored) {
                continue;
            }
            if (canMove <= 0) {
                continue;
            }
            try (Transaction tx = Transaction.openRoot()) {
                int pulled = src.extract(slot, resource, canMove, tx);
                int pushed = pulled > 0 ? dst.insert(resource, pulled, tx) : 0;
                if (pushed == pulled && pushed > 0) {
                    tx.commit();
                    totalMoved += pushed;
                    remaining -= pushed;
                }
            } catch (RuntimeException ignored) {
                // Transaction auto-aborts on failure.
            }
        }
        return totalMoved;
    }

    private static long transferEnergy(
            Level level, BlockPos srcPos, Direction srcSide, BlockPos dstPos, Direction dstSide, int maxAmount) {
        EnergyHandler src = level.getCapability(Capabilities.Energy.BLOCK, srcPos, srcSide);
        EnergyHandler dst = level.getCapability(Capabilities.Energy.BLOCK, dstPos, dstSide);
        if (src == null || dst == null || src == dst) {
            return 0L;
        }
        int canMove;
        try (Transaction sim = Transaction.openRoot()) {
            int pulled = src.extract(maxAmount, sim);
            canMove = pulled > 0 ? dst.insert(pulled, sim) : 0;
        } catch (RuntimeException ignored) {
            return 0L;
        }
        if (canMove <= 0) {
            return 0L;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int pulled = src.extract(canMove, tx);
            int pushed = pulled > 0 ? dst.insert(pulled, tx) : 0;
            if (pushed == pulled && pushed > 0) {
                tx.commit();
                return pushed;
            }
        } catch (RuntimeException ignored) {
            return 0L;
        }
        return 0L;
    }

    private static long transferGas(
            Level level,
            BlockPos srcPos,
            Direction srcSide,
            PipeChannelConfig srcConfig,
            BlockPos dstPos,
            Direction dstSide,
            PipeChannelConfig dstConfig,
            long maxAmount) {
        IChemicalStorageHandler src = resolveChemicalHandler(level, srcPos, srcSide);
        IChemicalStorageHandler dst = resolveChemicalHandler(level, dstPos, dstSide);
        if (src == null || dst == null || src == dst) {
            return 0L;
        }
        long remaining = maxAmount;
        long totalMoved = 0L;
        for (int slot = 0, size = src.size(); slot < size && remaining > 0L; slot++) {
            ChemicalResource chem = src.getResource(slot);
            if (chem == null || chem.isEmpty()) {
                continue;
            }
            long available = src.getAmount(slot);
            if (available <= 0L) {
                continue;
            }
            String idStr = chem.id().toString();
            if (!matchesResourceConfig(idStr, srcConfig) || !matchesResourceConfig(idStr, dstConfig)) {
                continue;
            }
            long toTry = Math.min(remaining, available);
            long simPulled = src.extract(slot, chem, toTry, true);
            if (simPulled <= 0L) {
                continue;
            }
            long simAccepted = simulateChemicalInsert(dst, chem, simPulled);
            if (simAccepted <= 0L) {
                continue;
            }
            long pulled = src.extract(slot, chem, simAccepted, false);
            if (pulled <= 0L) {
                continue;
            }
            long pushed = executeChemicalInsert(dst, chem, pulled);
            if (pushed < pulled) {
                // Refund any unaccepted remainder safely back into source.
                src.insert(slot, chem, pulled - pushed, false);
            }
            if (pushed > 0L) {
                totalMoved += pushed;
                remaining -= pushed;
            }
        }
        return totalMoved;
    }

    private static long simulateChemicalInsert(IChemicalStorageHandler dst, ChemicalResource chem, long amount) {
        long left = amount;
        for (int i = 0, size = dst.size(); i < size && left > 0L; i++) {
            long accepted = dst.insert(i, chem, left, true);
            if (accepted > 0L) {
                left -= accepted;
            }
        }
        return amount - left;
    }

    private static long executeChemicalInsert(IChemicalStorageHandler dst, ChemicalResource chem, long amount) {
        long left = amount;
        for (int i = 0, size = dst.size(); i < size && left > 0L; i++) {
            long accepted = dst.insert(i, chem, left, false);
            if (accepted > 0L) {
                left -= accepted;
            }
        }
        return amount - left;
    }

    private static @Nullable IChemicalStorageHandler resolveChemicalHandler(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof IChemicalStorageNode node) {
            return node.getChemicalHandler();
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getChemicalHandler();
        }
        if (be instanceof InterfaceBlockEntity networkInterface) {
            return networkInterface.getChemicalHandler();
        }
        return MekanismChemicalBridge.getBlockHandler(level, pos, side);
    }

    private static long transferExperience(Level level, BlockPos srcPos, BlockPos dstPos, long maxAmount) {
        BlockEntity srcBe = level.getBlockEntity(srcPos);
        BlockEntity dstBe = level.getBlockEntity(dstPos);
        if (srcBe == null || dstBe == null || srcBe == dstBe) {
            return 0L;
        }
        long srcAvail = inspectXpAvailable(srcBe);
        long dstSpace = inspectXpSpace(dstBe);
        long toMove = Math.min(maxAmount, Math.min(srcAvail, dstSpace));
        if (toMove <= 0L) {
            return 0L;
        }
        long extracted = extractXp(srcBe, toMove);
        if (extracted <= 0L) {
            return 0L;
        }
        long inserted = insertXp(dstBe, extracted);
        if (inserted < extracted) {
            insertXp(srcBe, extracted - inserted);
        }
        return inserted;
    }

    private static long inspectXpAvailable(BlockEntity be) {
        if (be instanceof XpObeliskBlockEntity obelisk) {
            return obelisk.getStoredXp();
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolStored(NetworkPoolType.EXPERIENCE);
        }
        return 0L;
    }

    private static long inspectXpSpace(BlockEntity be) {
        if (be instanceof XpObeliskBlockEntity obelisk) {
            return Math.max(0L, obelisk.getCapacity() - obelisk.getStoredXp());
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolCapacity(NetworkPoolType.EXPERIENCE);
        }
        return 0L;
    }

    private static long extractXp(BlockEntity be, long amount) {
        if (be instanceof XpObeliskBlockEntity obelisk) {
            return obelisk.extractXp(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.extractGatewayPool(NetworkPoolType.EXPERIENCE, amount);
        }
        return 0L;
    }

    private static long insertXp(BlockEntity be, long amount) {
        if (be instanceof XpObeliskBlockEntity obelisk) {
            return obelisk.insertXp(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.insertGatewayPool(NetworkPoolType.EXPERIENCE, amount);
        }
        return 0L;
    }

    private static long transferSource(
            Level level, BlockPos srcPos, Direction srcSide, BlockPos dstPos, Direction dstSide, long maxAmount) {
        long srcAvailable = inspectSourceAvailable(level, srcPos, srcSide);
        long dstSpace = inspectSourceSpace(level, dstPos, dstSide);
        long toMove = Math.min(maxAmount, Math.min(srcAvailable, dstSpace));
        if (toMove <= 0L) {
            return 0L;
        }
        long pulled = extractSource(level, srcPos, srcSide, toMove);
        if (pulled <= 0L) {
            return 0L;
        }
        long pushed = insertSource(level, dstPos, dstSide, pulled);
        if (pushed < pulled) {
            insertSource(level, srcPos, srcSide, pulled - pushed);
        }
        return pushed;
    }

    private static long inspectSourceAvailable(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SourceVesselBlockEntity vessel) {
            return vessel.getStoredSource();
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolStored(NetworkPoolType.SOURCE);
        }
        var stats = ArsNouveauBridge.inspectBlock(level, pos, side);
        return stats == null ? 0L : stats.stored();
    }

    private static long inspectSourceSpace(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SourceVesselBlockEntity vessel) {
            return Math.max(0L, vessel.getCapacity() - vessel.getStoredSource());
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolCapacity(NetworkPoolType.SOURCE);
        }
        var stats = ArsNouveauBridge.inspectBlock(level, pos, side);
        return stats == null ? 0L : Math.max(0L, stats.capacity() - stats.stored());
    }

    private static long extractSource(Level level, BlockPos pos, Direction side, long amount) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SourceVesselBlockEntity vessel) {
            return vessel.extractSource(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.extractGatewayPool(NetworkPoolType.SOURCE, amount);
        }
        return ArsNouveauBridge.pullFromBlock(level, pos, side, (int) Math.min(Integer.MAX_VALUE, amount));
    }

    private static long insertSource(Level level, BlockPos pos, Direction side, long amount) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SourceVesselBlockEntity vessel) {
            return vessel.insertSource(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.insertGatewayPool(NetworkPoolType.SOURCE, amount);
        }
        return ArsNouveauBridge.pushToBlock(level, pos, side, (int) Math.min(Integer.MAX_VALUE, amount));
    }

    private static long transferSoul(
            Level level, BlockPos srcPos, Direction srcSide, BlockPos dstPos, Direction dstSide, long maxAmount) {
        long srcAvailable = inspectSoulAvailable(level, srcPos, srcSide);
        long dstSpace = inspectSoulSpace(level, dstPos, dstSide);
        long toMove = Math.min(maxAmount, Math.min(srcAvailable, dstSpace));
        if (toMove <= 0L) {
            return 0L;
        }
        long pulled = extractSoul(level, srcPos, srcSide, toMove);
        if (pulled <= 0L) {
            return 0L;
        }
        long pushed = insertSoul(level, dstPos, dstSide, pulled);
        if (pushed < pulled) {
            insertSoul(level, srcPos, srcSide, pulled - pushed);
        }
        return pushed;
    }

    private static long inspectSoulAvailable(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SoulPhylacteryBlockEntity phylactery) {
            return phylactery.getStoredSouls();
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolStored(NetworkPoolType.SOULS);
        }
        var stats = IndustrialForegoingSoulsBridge.inspectBlock(level, pos, side);
        return stats == null ? 0L : stats.stored();
    }

    private static long inspectSoulSpace(Level level, BlockPos pos, Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SoulPhylacteryBlockEntity phylactery) {
            return Math.max(0L, phylactery.getCapacity() - phylactery.getStoredSouls());
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.getGatewayPoolCapacity(NetworkPoolType.SOULS);
        }
        var stats = IndustrialForegoingSoulsBridge.inspectBlock(level, pos, side);
        return stats == null ? 0L : Math.max(0L, stats.capacity() - stats.stored());
    }

    private static long extractSoul(Level level, BlockPos pos, Direction side, long amount) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SoulPhylacteryBlockEntity phylactery) {
            return phylactery.extractSouls(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.extractGatewayPool(NetworkPoolType.SOULS, amount);
        }
        return IndustrialForegoingSoulsBridge.pullFromBlock(
                level, pos, side, (int) Math.min(Integer.MAX_VALUE, amount));
    }

    private static long insertSoul(Level level, BlockPos pos, Direction side, long amount) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof SoulPhylacteryBlockEntity phylactery) {
            return phylactery.insertSouls(amount);
        }
        if (be instanceof NetworkGatewayBlockEntity gateway) {
            return gateway.insertGatewayPool(NetworkPoolType.SOULS, amount);
        }
        return IndustrialForegoingSoulsBridge.pushToBlock(level, pos, side, (int) Math.min(Integer.MAX_VALUE, amount));
    }

    public static boolean matchesItemConfig(
            ItemStack candidate,
            PipeChannelConfig config,
            @Nullable TerminalFilter networkFilter,
            boolean smartLogistics,
            @Nullable Level level) {
        if (candidate.isEmpty()) {
            return false;
        }
        boolean hasSlots = config.hasItemFilterEntries();
        boolean hasNetFilter = smartLogistics && networkFilter != null;
        if (!hasSlots && !hasNetFilter) {
            return true;
        }
        boolean matched = false;
        if (hasSlots) {
            for (ItemStack entry : config.itemFilter()) {
                if (entry.isEmpty()) {
                    continue;
                }
                boolean same =
                        config.matchComponents()
                                ? ItemStack.isSameItemSameComponents(candidate, entry)
                                : ItemStack.isSameItem(candidate, entry);
                if (same) {
                    matched = true;
                    break;
                }
            }
        }
        if (!matched && hasNetFilter) {
            matched = networkFilter.matches(candidate, level);
        }
        return config.blacklist() ? !matched : matched;
    }

    public static boolean matchesResourceConfig(String resourceId, PipeChannelConfig config) {
        if (resourceId == null || resourceId.isEmpty()) {
            return false;
        }
        if (!config.hasResourceFilterEntries()) {
            return true;
        }
        boolean matched = false;
        for (String entry : config.resourceFilter()) {
            if (!entry.isEmpty() && entry.equals(resourceId)) {
                matched = true;
                break;
            }
        }
        return config.blacklist() ? !matched : matched;
    }
}
