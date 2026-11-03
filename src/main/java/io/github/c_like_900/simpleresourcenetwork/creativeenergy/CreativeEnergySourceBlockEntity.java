package io.github.c_like_900.simpleresourcenetwork.creativeenergy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Stateless infinite supply: neither simulations nor committed extraction deplete the source. */
public final class CreativeEnergySourceBlockEntity extends BlockEntity {
    private static final int MAX_TRANSFER = Integer.MAX_VALUE;
    private static final Direction[] OUTPUT_SIDES = Direction.values();
    private final EnergyHandler energy = new InfiniteEnergyHandler();

    public CreativeEnergySourceBlockEntity(BlockPos pos, BlockState state) {
        super(CreativeEnergyFeature.BLOCK_ENTITY.get(), pos, state);
    }

    public EnergyHandler getEnergyHandler() {
        return energy;
    }

    public void serverTick() {
        if (level == null
                || level.isClientSide()
                || isRemoved()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return;
        }
        // Ticking only touches loaded immediate neighbors; a creative source never loads remote chunks.
        for (Direction side : OUTPUT_SIDES) {
            BlockPos targetPos = worldPosition.relative(side);
            if (!level.hasChunkAt(targetPos)) {
                continue;
            }
            EnergyHandler receiver = level.getCapability(Capabilities.Energy.BLOCK, targetPos, side.getOpposite());
            if (receiver == null || receiver == energy) {
                continue;
            }
            // The receiver owns its capacity and per-operation limit. Only its accepted amount is generated.
            try (Transaction transaction = Transaction.openRoot()) {
                int accepted = receiver.insert(MAX_TRANSFER, transaction);
                if (accepted > 0 && energy.extract(accepted, transaction) == accepted) {
                    transaction.commit();
                }
            } catch (RuntimeException failedReceiver) {
                // A broken external receiver must roll back its tentative insert and not starve the other sides.
                // No per-tick warning: a permanently broken neighbor would otherwise flood the server log.
            }
        }
    }

    private static final class InfiniteEnergyHandler implements EnergyHandler {
        @Override
        public long getAmountAsLong() {
            return MAX_TRANSFER;
        }

        @Override
        public long getCapacityAsLong() {
            return MAX_TRANSFER;
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            return 0;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            // No mutable balance means rollback and commit leave exactly the same inexhaustible supply.
            return amount;
        }
    }
}
