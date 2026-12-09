package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterEnergyMode;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledPatternStorageMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.CrafterMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Dedicated-server integration checks for Pattern Provider energy transfer upgrade and three-state modes. */
final class CrafterEnergyTransferChecks {
    private static final Map<BlockPos, SimpleEnergyHandler> EXTERNAL_MACHINES = new HashMap<>();

    private final ServerLevel level;
    private int fixtureIndex;
    private int checks;

    private CrafterEnergyTransferChecks(ServerLevel level) {
        this.level = level;
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(
                Capabilities.Energy.BLOCK,
                (world, pos, state, entity, side) -> EXTERNAL_MACHINES.get(pos),
                Blocks.BLAST_FURNACE);
    }

    static int run(ServerLevel level) {
        EXTERNAL_MACHINES.clear();
        try {
            var suite = new CrafterEnergyTransferChecks(level);
            suite.upgradeGatingAndModeCycling();
            suite.alwaysModeAndControllerReserve();
            suite.whileWorkingModeAndPersistence();
            suite.refundsUnacceptedEnergyOnCommitFailure();
            suite.selfFeedLoopProtection();
            suite.entangledStorageEnergyTransfer();
            return suite.checks;
        } finally {
            EXTERNAL_MACHINES.clear();
        }
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("CrafterEnergyTransfer: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(34_000 + fixtureIndex++ * 48, 130, 34_000);
        final ControllerBlockEntity controller;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(14, 3, 6))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(pos);
            controller.getEnergyStorage().setEnergyDirectly(50_000);
            rebuild();
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CrafterEnergyTester"));
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        }

        void rebuild() {
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getNetwork().setActive(true);
        }

        void develop(DevelopmentAttribute attribute, int target) {
            player.setGameMode(GameType.CREATIVE);
            var menu = new ControllerMenu(140, player.getInventory(), controller);
            player.containerMenu = menu;
            for (int current = controller.getDevelopmentLevel(attribute); current < target; current++) {
                check(
                        menu.clickMenuButton(player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * current)
                                && controller.getDevelopmentLevel(attribute) == current + 1,
                        "controller purchases " + attribute + " level " + (current + 1));
            }
            player.containerMenu = player.inventoryMenu;
            player.setGameMode(GameType.SURVIVAL);
        }

        EnergyCellBlockEntity placeEnergyCell(BlockPos at, long initialEnergy) {
            level.setBlock(at, EnergyCellFeature.BLOCK.get().defaultBlockState(), 3);
            EnergyCellBlockEntity cell = (EnergyCellBlockEntity) level.getBlockEntity(at);
            if (initialEnergy > 0L) {
                cell.insertPool(initialEnergy);
            }
            return cell;
        }

        SimpleEnergyHandler placeExternalMachine(BlockPos at, int capacity, int initialEnergy) {
            SimpleEnergyHandler handler = new SimpleEnergyHandler(capacity, capacity, capacity, initialEnergy);
            EXTERNAL_MACHINES.put(at.immutable(), handler);
            level.setBlock(at, Blocks.BLAST_FURNACE.defaultBlockState(), 3);
            return handler;
        }

        CrafterBlockEntity placeCrafter(BlockPos at, Direction facing) {
            level.setBlock(at, ModBlocks.CRAFTER.get().defaultBlockState().setValue(CrafterBlock.FACING, facing), 3);
            return (CrafterBlockEntity) level.getBlockEntity(at);
        }
    }

    private void upgradeGatingAndModeCycling() {
        var f = new Fixture();
        EnergyCellBlockEntity sourceCell = f.placeEnergyCell(f.pos.west(), 20_000L);
        CrafterBlockEntity crafter = f.placeCrafter(f.pos.east(), Direction.EAST);
        SimpleEnergyHandler targetMachine = f.placeExternalMachine(f.pos.east(2), 100_000, 0);
        f.rebuild();
        check(sourceCell.getNetwork() == f.controller.getNetwork(), "source cell joined source network");

        CrafterMenu menu = (CrafterMenu) crafter.createMenu(141, f.player.getInventory(), f.player);
        check(!menu.isEnergyTransferUnlocked(), "energy transfer is locked at controller level 0");
        check(menu.getEnergyTransferUpgradeLevel() == 0, "synchronized upgrade level is 0");
        check(menu.getEnergyMode() == CrafterEnergyMode.OFF, "initial energy mode is OFF");
        check(
                !menu.clickMenuButton(f.player, CrafterMenu.CYCLE_ENERGY_MODE_BUTTON),
                "server rejects energy mode toggle while locked");
        check(crafter.getEnergyMode() == CrafterEnergyMode.OFF, "mode remains OFF after rejected click");

        // Even if mode were somehow forced to ALWAYS while un-upgraded, zero FE may be sent.
        crafter.setEnergyMode(CrafterEnergyMode.ALWAYS);
        crafter.serverTick();
        check(targetMachine.getAmountAsInt() == 0, "un-upgraded provider transfers 0 FE even if mode forced");
        crafter.setEnergyMode(CrafterEnergyMode.OFF);

        // Purchase level 1 (1,000 FE/t) and verify clean 3-state cycling via menu button.
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 1);
        check(menu.isEnergyTransferUnlocked(), "level 1 unlocks energy transfer in menu");
        check(menu.getEnergyTransferUpgradeLevel() == 1, "menu reflects level 1");

        check(menu.clickMenuButton(f.player, CrafterMenu.CYCLE_ENERGY_MODE_BUTTON), "click 1: OFF -> ALWAYS");
        check(crafter.getEnergyMode() == CrafterEnergyMode.ALWAYS, "mode is ALWAYS");
        check(menu.clickMenuButton(f.player, CrafterMenu.CYCLE_ENERGY_MODE_BUTTON), "click 2: ALWAYS -> WHILE_WORKING");
        check(crafter.getEnergyMode() == CrafterEnergyMode.WHILE_WORKING, "mode is WHILE_WORKING");
        check(menu.clickMenuButton(f.player, CrafterMenu.CYCLE_ENERGY_MODE_BUTTON), "click 3: WHILE_WORKING -> OFF");
        check(crafter.getEnergyMode() == CrafterEnergyMode.OFF, "mode wraps back to OFF");
    }

    private void alwaysModeAndControllerReserve() {
        var f = new Fixture();
        EnergyCellBlockEntity sourceCell = f.placeEnergyCell(f.pos.west(), 10_000L);
        CrafterBlockEntity crafter = f.placeCrafter(f.pos.east(), Direction.EAST);
        SimpleEnergyHandler targetMachine = f.placeExternalMachine(f.pos.east(2), 100_000, 0);
        f.rebuild();
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 1);

        // Mode OFF sends nothing.
        crafter.setEnergyMode(CrafterEnergyMode.OFF);
        crafter.serverTick();
        check(targetMachine.getAmountAsInt() == 0, "OFF mode transfers 0 FE");

        // Mode ALWAYS at level 1 sends 1,000 FE/t from sourceCell.
        crafter.setEnergyMode(CrafterEnergyMode.ALWAYS);
        crafter.serverTick();
        check(targetMachine.getAmountAsInt() == 1_000, "level 1 ALWAYS sends exactly 1,000 FE per tick");
        check(sourceCell.getStoredEnergy() == 9_000L, "energy drawn from network EnergyCell pool first");

        // Upgrade to level 2 (4,000 FE/t).
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 2);
        crafter.serverTick();
        check(targetMachine.getAmountAsInt() == 5_000, "level 2 ALWAYS sends 4,000 FE per tick");
        check(sourceCell.getStoredEnergy() == 5_000L, "4,000 FE deducted from EnergyCell");

        // Drain sourceCell completely so provider must draw from controller buffer while keeping safety reserve.
        sourceCell.extractPool(sourceCell.getStoredEnergy());
        check(sourceCell.getStoredEnergy() == 0L, "sourceCell drained");
        f.controller.getEnergyStorage().setEnergyDirectly(1_500);
        f.controller.serverTick();
        int beforeControllerEnergy = f.controller.getEnergyStorage().getEnergyStored();
        int beforeTargetEnergy = targetMachine.getAmountAsInt();
        crafter.serverTick();
        int afterControllerEnergy = f.controller.getEnergyStorage().getEnergyStored();
        int transferredFromController = targetMachine.getAmountAsInt() - beforeTargetEnergy;
        check(transferredFromController > 0, "provider falls back to controller energy buffer when pool is empty");
        check(
                afterControllerEnergy >= 100
                        && afterControllerEnergy == beforeControllerEnergy - transferredFromController,
                "controller keeps safety reserve and conserves exact FE");
        f.controller.serverTick();
        check(f.controller.getNetwork().isActive(), "network stays online after controller buffer transfer");
    }

    private void whileWorkingModeAndPersistence() {
        var f = new Fixture();
        EnergyCellBlockEntity sourceCell = f.placeEnergyCell(f.pos.west(), 50_000L);
        CrafterBlockEntity crafter = f.placeCrafter(f.pos.east(), Direction.EAST);
        SimpleEnergyHandler targetMachine = f.placeExternalMachine(f.pos.east(2), 100_000, 0);
        // StorageBus + Barrel so pattern has an input resource in network.
        level.setBlock(
                f.pos.north(),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.NORTH),
                3);
        level.setBlock(f.pos.north(2), Blocks.BARREL.defaultBlockState(), 3);
        Container barrel = (Container) level.getBlockEntity(f.pos.north(2));
        barrel.setItem(0, new ItemStack(Items.RAW_IRON, 16));
        f.rebuild();
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 2);

        PatternData processingPattern =
                new PatternData(List.of(new ItemStack(Items.RAW_IRON)), new ItemStack(Items.IRON_INGOT), true);
        ItemStack patternCard = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        patternCard.set(ModDataComponents.PATTERN_DATA.get(), processingPattern);
        crafter.getPatternInventory().setStackInSlot(0, patternCard);

        crafter.setEnergyMode(CrafterEnergyMode.WHILE_WORKING);
        for (int i = 0; i < 5; i++) {
            crafter.serverTick();
        }
        check(targetMachine.getAmountAsInt() == 0, "WHILE_WORKING transfers 0 FE when idle");

        check(crafter.startCraft(processingPattern, 1), "processing craft job starts on provider");
        check(crafter.isBusy(), "provider reports busy while executing pattern");
        crafter.serverTick();
        check(targetMachine.getAmountAsInt() == 4_000, "WHILE_WORKING transfers 4,000 FE/t while job is active");
        check(sourceCell.getStoredEnergy() == 46_000L, "source cell deducted during active craft");

        crafter.cancelCraft();
        check(!crafter.isBusy(), "provider returns to idle after craft cancellation");
        for (int i = 0; i < 5; i++) {
            crafter.serverTick();
        }
        check(targetMachine.getAmountAsInt() == 4_000, "WHILE_WORKING stops transferring FE immediately once idle");

        // Verify NBT save/load preserves EnergySupplyMode.
        CompoundTag saved = crafter.saveWithoutMetadata(level.registryAccess());
        CrafterBlockEntity reloaded = new CrafterBlockEntity(crafter.getBlockPos(), crafter.getBlockState());
        reloaded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                reloaded.getEnergyMode() == CrafterEnergyMode.WHILE_WORKING,
                "EnergySupplyMode survives NBT save and reload");
    }

    private void refundsUnacceptedEnergyOnCommitFailure() {
        var f = new Fixture();
        EnergyCellBlockEntity sourceCell = f.placeEnergyCell(f.pos.west(), 10_000L);
        CrafterBlockEntity crafter = f.placeCrafter(f.pos.east(), Direction.EAST);
        // Receiver simulates accepting 4,000 FE, then fails on actual second call (commit phase).
        SimpleEnergyHandler flaky =
                new SimpleEnergyHandler(100_000, 100_000, 100_000, 0) {
                    private int calls;

                    @Override
                    public int insert(int amount, TransactionContext transaction) {
                        calls++;
                        if (calls == 2) {
                            throw new IllegalStateException("Simulated target commit failure");
                        }
                        return super.insert(amount, transaction);
                    }
                };
        EXTERNAL_MACHINES.put(f.pos.east(2).immutable(), flaky);
        level.setBlock(f.pos.east(2), Blocks.BLAST_FURNACE.defaultBlockState(), 3);
        f.rebuild();
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 2);

        crafter.setEnergyMode(CrafterEnergyMode.ALWAYS);
        crafter.serverTick();
        check(flaky.getAmountAsInt() == 0, "flaky receiver stores 0 FE after commit failure");
        check(sourceCell.getStoredEnergy() == 10_000L, "unaccepted FE is fully refunded to network pool");
    }

    private void selfFeedLoopProtection() {
        var f = new Fixture();
        // Same-network EnergyCell directly in front of the provider must NOT receive looped energy.
        EnergyCellBlockEntity sameNetCell = f.placeEnergyCell(f.pos.east(2), 1_000L);
        CrafterBlockEntity crafter = f.placeCrafter(f.pos.east(), Direction.EAST);
        f.rebuild();
        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 2);
        check(sameNetCell.getNetwork() == f.controller.getNetwork(), "cell is part of same network");

        crafter.setEnergyMode(CrafterEnergyMode.ALWAYS);
        int controllerBefore = f.controller.getEnergyStorage().getEnergyStored();
        crafter.serverTick();
        check(
                sameNetCell.getStoredEnergy() == 1_000L
                        && f.controller.getEnergyStorage().getEnergyStored() == controllerBefore,
                "provider refuses to self-feed an EnergyCell on the same network");

        // External battery exposed via StorageBus on the same network must also be protected from looping.
        var f2 = new Fixture();
        CrafterBlockEntity crafter2 = f2.placeCrafter(f2.pos.east(), Direction.EAST);
        SimpleEnergyHandler busTarget = f2.placeExternalMachine(f2.pos.east(2), 100_000, 5_000);
        // StorageBus facing NORTH connects to cables on its SOUTH (back) face.
        level.setBlock(f2.pos.south(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(f2.pos.south(2), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(f2.pos.south(2).east(), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(f2.pos.south(2).east(2), ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(
                f2.pos.south().east(2),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.NORTH),
                3);
        f2.rebuild();
        f2.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 2);
        check(
                f2.controller.getNetwork().isStorageBusEnergyTarget(level, f2.pos.east(2)),
                "network recognizes external battery behind StorageBus");

        crafter2.setEnergyMode(CrafterEnergyMode.ALWAYS);
        int controller2Before = f2.controller.getEnergyStorage().getEnergyStored();
        crafter2.serverTick();
        check(
                busTarget.getAmountAsInt() == 5_000
                        && f2.controller.getEnergyStorage().getEnergyStored() == controller2Before,
                "provider refuses to loop energy into a StorageBus-attached battery");
    }

    private void entangledStorageEnergyTransfer() {
        var f = new Fixture();
        EnergyCellBlockEntity sourceCell = f.placeEnergyCell(f.pos.west(), 20_000L);
        // Entangled Pattern Storage facing EAST -> green cable -> remote Crafter facing EAST -> external machine.
        BlockPos storagePos = f.pos.east();
        level.setBlock(
                storagePos,
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST),
                3);
        EntangledPatternStorageBlockEntity storage =
                (EntangledPatternStorageBlockEntity) level.getBlockEntity(storagePos);
        level.setBlock(storagePos.east(), EntangledFeature.CABLE_BLOCK.get().defaultBlockState(), 3);
        CrafterBlockEntity remoteProvider = f.placeCrafter(storagePos.east(2), Direction.EAST);
        SimpleEnergyHandler remoteMachine = f.placeExternalMachine(storagePos.east(3), 100_000, 0);
        f.rebuild();
        storage.refreshProviders();
        check(remoteProvider.isEntangledProcessingProvider(), "remote crafter operates on green entangled channel");

        EntangledPatternStorageMenu menu =
                (EntangledPatternStorageMenu) storage.createMenu(142, f.player.getInventory(), f.player);
        check(!menu.isEnergyTransferUnlocked(), "entangled storage energy transfer starts locked");
        check(
                !menu.clickMenuButton(f.player, EntangledPatternStorageMenu.CYCLE_ENERGY_MODE_BUTTON),
                "locked entangled storage rejects mode toggle");

        f.develop(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, 1);
        check(menu.isEnergyTransferUnlocked(), "level 1 unlocks entangled storage energy transfer");
        check(
                menu.clickMenuButton(f.player, EntangledPatternStorageMenu.CYCLE_ENERGY_MODE_BUTTON),
                "entangled storage menu toggles OFF -> ALWAYS");
        check(storage.getEnergyMode() == CrafterEnergyMode.ALWAYS, "entangled storage mode is ALWAYS");

        storage.serverTick();
        check(
                remoteMachine.getAmountAsInt() == 1_000 && sourceCell.getStoredEnergy() == 19_000L,
                "entangled storage delivers 1,000 FE/t across green channel in ALWAYS mode");

        check(
                menu.clickMenuButton(f.player, EntangledPatternStorageMenu.CYCLE_ENERGY_MODE_BUTTON),
                "entangled storage menu toggles ALWAYS -> WHILE_WORKING");
        check(storage.getEnergyMode() == CrafterEnergyMode.WHILE_WORKING, "entangled storage mode is WHILE_WORKING");
        storage.serverTick();
        check(remoteMachine.getAmountAsInt() == 1_000, "entangled storage sends 0 FE when idle in WHILE_WORKING mode");
    }
}
