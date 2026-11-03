package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergyFeature;
import io.github.c_like_900.simpleresourcenetwork.creativeenergy.CreativeEnergySourceBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Uses the real registered source, ticker, sided capabilities and consumers on a dedicated server. */
final class CreativeEnergySourceChecks {
    private static final BlockPos SOURCE_POS = new BlockPos(1_920, 120, 1_920);
    private static final BlockPos FAILING_RECEIVER_POS = SOURCE_POS.offset(15, 0, 0);
    private static final SimpleEnergyHandler FAILING_RECEIVER =
            new SimpleEnergyHandler(100) {
                @Override
                public int insert(int amount, TransactionContext transaction) {
                    super.insert(amount, transaction);
                    throw new IllegalStateException("Deliberately broken test receiver");
                }
            };
    private final ServerLevel level;
    private int checks;

    private CreativeEnergySourceChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new CreativeEnergySourceChecks(level);
        suite.capabilityTransactions();
        suite.sidedPushAndRefill();
        suite.synthesizerRefill();
        suite.failingReceiverIsolation();
        return suite.checks;
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(
                Capabilities.Energy.BLOCK,
                (world, pos, state, entity, side) -> pos.equals(FAILING_RECEIVER_POS) ? FAILING_RECEIVER : null,
                Blocks.BARREL);
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Creative energy source: " + message);
        }
    }

    private BlockEntity place(BlockPos pos, BlockState state) {
        level.getChunkAt(pos);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private CreativeEnergySourceBlockEntity source(BlockPos pos) {
        for (Direction side : Direction.values()) {
            level.getChunkAt(pos.relative(side));
            level.setBlock(pos.relative(side), Blocks.AIR.defaultBlockState(), 3);
        }
        return (CreativeEnergySourceBlockEntity) place(pos, CreativeEnergyFeature.BLOCK.get().defaultBlockState());
    }

    private void tick(CreativeEnergySourceBlockEntity source) {
        var ticker =
                CreativeEnergyFeature.BLOCK
                        .get()
                        .getTicker(level, source.getBlockState(), CreativeEnergyFeature.BLOCK_ENTITY.get());
        check(ticker != null, "registered block supplies a server ticker");
        ticker.tick(level, source.getBlockPos(), source.getBlockState(), source);
    }

    private void capabilityTransactions() {
        var source = source(SOURCE_POS);
        EnergyHandler energy = source.getEnergyHandler();
        for (Direction side : Direction.values()) {
            var sided = level.getCapability(Capabilities.Energy.BLOCK, SOURCE_POS, side);
            check(sided == energy, "registered FE output is available from " + side);
            try (Transaction transaction = Transaction.openRoot()) {
                check(
                        sided.insert(123, transaction) == 0
                                && sided.extract(0, transaction) == 0
                                && sided.extract(456, transaction) == 456,
                        "each face rejects input and simulates requested output: " + side);
            }
        }
        check(
                level.getCapability(Capabilities.Energy.BLOCK, SOURCE_POS, null) == energy,
                "unsided capability also exposes the infinite supply");
        var receiver = new SimpleEnergyHandler(100, 7, 100);
        try (Transaction outer = Transaction.openRoot()) {
            try (Transaction nested = Transaction.open(outer)) {
                int accepted = receiver.insert(energy.extract(1_000, nested), nested);
                check(accepted == 7, "external FE receiver preserves its seven-FE insertion limit");
                nested.commit();
            }
            check(receiver.getAmountAsLong() == 7, "nested commit remains tentative in the parent transaction");
        }
        check(receiver.getAmountAsLong() == 0, "parent abort restores the receiving buffer");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    receiver.insert(energy.extract(Integer.MAX_VALUE, transaction), transaction) == 7,
                    "committed pull still respects the external receiver limit");
            check(
                    energy.extract(Integer.MAX_VALUE, transaction) == Integer.MAX_VALUE
                            && energy.extract(Integer.MAX_VALUE, transaction) == Integer.MAX_VALUE,
                    "repeated maximal pulls cannot overflow or exhaust a creative source");
            transaction.commit();
        }
        check(
                receiver.getAmountAsLong() == 7
                        && energy.getAmountAsLong() == Integer.MAX_VALUE
                        && energy.getCapacityAsLong() == Integer.MAX_VALUE,
                "committed receiver gains energy while the source remains inexhaustible");
        try (Transaction transaction = Transaction.openRoot()) {
            boolean negativeInsertRejected = false;
            boolean negativeExtractRejected = false;
            try {
                energy.insert(-1, transaction);
            } catch (IllegalArgumentException expected) {
                negativeInsertRejected = true;
            }
            try {
                energy.extract(-1, transaction);
            } catch (IllegalArgumentException expected) {
                negativeExtractRejected = true;
            }
            check(
                    negativeInsertRejected && negativeExtractRejected,
                    "negative transfer requests follow the EnergyHandler exception contract");
        }
    }

    private void sidedPushAndRefill() {
        var source = source(SOURCE_POS);
        for (Direction side : Direction.values()) {
            place(SOURCE_POS.relative(side), ModBlocks.CONTROLLER.get().defaultBlockState());
        }
        tick(source);
        for (Direction side : Direction.values()) {
            var controller = (ControllerBlockEntity) level.getBlockEntity(SOURCE_POS.relative(side));
            check(
                    controller.getEnergyStorage().getAmountAsLong()
                            == controller.getEnergyStorage().getCapacityAsLong(),
                    "actual ticker fills the controller's dynamically configured buffer on " + side);
            controller.getEnergyStorage().setEnergyDirectly(controller.getEnergyStorage().getCapacityAsInt() - 7);
        }
        tick(source);
        for (Direction side : Direction.values()) {
            var controller = (ControllerBlockEntity) level.getBlockEntity(SOURCE_POS.relative(side));
            check(
                    controller.getEnergyStorage().getAmountAsLong()
                            == controller.getEnergyStorage().getCapacityAsLong(),
                    "last seven FE fill the real controller without overflow on " + side);
        }
        var controller = (ControllerBlockEntity) level.getBlockEntity(SOURCE_POS.east());
        for (int iteration = 0; iteration < 5; iteration++) {
            int full = controller.getEnergyStorage().getAmountAsInt();
            controller.serverTick();
            check(controller.getEnergyStorage().getAmountAsInt() < full, "real controller tick spends supplied FE");
            tick(source);
            check(controller.getEnergyStorage().getAmountAsInt() == full, "next source ticker refills consumed FE");
        }
        level.setBlock(SOURCE_POS.east(), Blocks.AIR.defaultBlockState(), 3);
        tick(source);
        var replacement =
                (ControllerBlockEntity) place(SOURCE_POS.east(), ModBlocks.CONTROLLER.get().defaultBlockState());
        tick(source);
        check(
                replacement.getEnergyStorage().getAmountAsInt() == replacement.getEnergyStorage().getCapacityAsInt(),
                "removing and replacing a neighbor redirects power to the current capability");
    }

    private void synthesizerRefill() {
        BlockPos position = SOURCE_POS.offset(8, 0, 0);
        var source = source(position);
        var synthesizer =
                (MatterSynthesizerBlockEntity)
                        place(position.above(), GeneratorFeature.BLOCK.get().defaultBlockState());
        for (int iteration = 0; iteration < 3; iteration++) {
            synthesizer.getEnergyStorage().set(0);
            tick(source);
            check(
                    synthesizer.getEnergy() == synthesizer.getEnergyCapacity(),
                    "actual ticker repeatedly powers the adjacent matter synthesizer to its capacity");
        }
    }

    private void failingReceiverIsolation() {
        BlockPos position = SOURCE_POS.offset(16, 0, 0);
        var source = source(position);
        FAILING_RECEIVER.set(0);
        place(FAILING_RECEIVER_POS, Blocks.BARREL.defaultBlockState());
        var controller = (ControllerBlockEntity) place(position.east(), ModBlocks.CONTROLLER.get().defaultBlockState());
        try (Transaction transaction = Transaction.openRoot()) {
            tick(source);
            check(
                    controller.getEnergyStorage().getAmountAsInt() == 0,
                    "source ticker leaves an existing transaction alone");
        }
        tick(source);
        check(FAILING_RECEIVER.getAmountAsInt() == 0, "failed external insertion rolls back the receiver");
        check(
                controller.getEnergyStorage().getAmountAsInt() == controller.getEnergyStorage().getCapacityAsInt(),
                "broken receiver cannot prevent another side from receiving FE");
    }
}
