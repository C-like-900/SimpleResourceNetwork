package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlock;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellData;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellFeature;
import io.github.c_like_900.simpleresourcenetwork.energycell.EnergyCellMenu;
import io.github.c_like_900.simpleresourcenetwork.experience.XpMath;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskData;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.UUID;

/** Server integration checks for EnergyCell and XpObelisk storage, upgrades, UI actions, and network pools. */
final class EnergyAndXpStorageChecks {
    private final ServerLevel level;
    private int checks;
    private int fixtureIndex;

    private EnergyAndXpStorageChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new EnergyAndXpStorageChecks(level);
        suite.energyCellStorageSidesTransferAndPool();
        suite.xpObeliskExchangeMagnetBottlesAndPool();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("EnergyAndXpStorage: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(27_000 + fixtureIndex++ * 48, 130, 27_000);
        final ControllerBlockEntity controller;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(10, 2, 6))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(pos);
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getEnergyStorage().setEnergyDirectly(50_000);
            controller.getNetwork().setActive(true);
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "EnergyXpTester"));
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        }

        void develop(DevelopmentAttribute attribute, int target) {
            player.setGameMode(GameType.CREATIVE);
            var menu = new ControllerMenu(101, player.getInventory(), controller);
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
    }

    private void energyCellStorageSidesTransferAndPool() {
        var fixture = new Fixture();
        BlockPos cellPos = fixture.pos.east();
        BlockPos neighborCellPos = cellPos.east();
        level.setBlock(cellPos, EnergyCellFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(neighborCellPos, EnergyCellFeature.BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var cell = (EnergyCellBlockEntity) level.getBlockEntity(cellPos);
        var neighbor = (EnergyCellBlockEntity) level.getBlockEntity(neighborCellPos);
        check(
                cell != null && cell.getCapacity() == 1_000_000L && cell.getMaxTransfer() == 4_000,
                "fresh energy cell starts at 1M FE and 4k FE/t");

        EnergyHandler upCap = level.getCapability(Capabilities.Energy.BLOCK, cellPos, Direction.UP);
        check(upCap != null, "energy cell exposes NeoForge energy capability");

        // Simulated rollback leaves charge untouched.
        try (Transaction tx = Transaction.openRoot()) {
            check(upCap.insert(4_000, tx) == 4_000, "simulated insert accepts 4k FE");
        }
        check(cell.getStoredEnergy() == 0L, "aborted energy transaction rolls back cleanly");

        // All 6 external faces accept energy input and refuse external extraction.
        for (Direction side : Direction.values()) {
            EnergyHandler sideCap = level.getCapability(Capabilities.Energy.BLOCK, cellPos, side);
            check(sideCap != null, "energy cell exposes capability on side " + side);
            try (Transaction tx = Transaction.openRoot()) {
                check(sideCap.insert(1_000, tx) == 1_000, "side " + side + " accepts FE input");
            }
        }

        // Committed transfer obeys transfer limit; internal insert fills battery.
        try (Transaction tx = Transaction.openRoot()) {
            check(upCap.insert(10_000, tx) == 4_000, "sided insert clamps to 4k FE/t limit");
            check(cell.getEnergyHandler(null).insert(496_000, tx) == 496_000, "internal insert reaches 500k FE");
            tx.commit();
        }
        for (Direction side : Direction.values()) {
            EnergyHandler sideCap = level.getCapability(Capabilities.Energy.BLOCK, cellPos, side);
            try (Transaction tx = Transaction.openRoot()) {
                check(sideCap.extract(1_000, tx) == 0, "external side " + side + " is input-only");
            }
        }
        cell.serverTick();
        check(
                cell.getStoredEnergy() == 500_000L
                        && level.getBlockState(cellPos).getValue(EnergyCellBlock.FILL_LEVEL) == 3,
                "half-full cell displays fill_level 3");

        // Side/redstone buttons were removed from EnergyCellMenu (input-only on all 6 sides).
        var menu = new EnergyCellMenu(88, fixture.player.getInventory(), cell);
        fixture.player.containerMenu = menu;
        check(
                !menu.clickMenuButton(fixture.player, EnergyCellMenu.BUTTON_SIDE_BASE + Direction.EAST.ordinal())
                        && !menu.clickMenuButton(fixture.player, EnergyCellMenu.BUTTON_REDSTONE),
                "removed side/redstone menu buttons cleanly no-op");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        // Upgrade capacity & transfer rate via controller.
        fixture.develop(DevelopmentAttribute.ENERGY_CELL_CAPACITY, 1);
        fixture.develop(DevelopmentAttribute.ENERGY_CELL_TRANSFER, 1);
        check(
                cell.getCapacity() == 4_000_000L && cell.getMaxTransfer() == 16_000,
                "level 1 upgrades scale to 4M FE and 16k FE/t");

        // Cell never pushes energy out to adjacent blocks; external input scales to 16k FE/t.
        cell.serverTick();
        check(
                neighbor.getStoredEnergy() == 0L && cell.getStoredEnergy() == 500_000L,
                "input-only cell does not auto-push energy into adjacent cell");
        try (Transaction tx = Transaction.openRoot()) {
            check(upCap.insert(20_000, tx) == 16_000, "upgraded external input clamps to 16k FE/t");
            tx.commit();
        }
        check(cell.getStoredEnergy() == 516_000L, "upgraded input added 16k FE");

        // Network pool aggregates both energy cells and supports insertPool/extractPool.
        check(network.extractPool(NetworkPoolType.ENERGY, 16_000L) == 16_000L, "network extractPool withdraws 16k FE");
        ResourceNetwork.PoolSummary pool = network.getPoolSummary(NetworkPoolType.ENERGY);
        check(
                pool.nodeCount() == 2 && pool.stored() == 500_000L && pool.capacity() == 8_000_000L,
                "network energy pool sums both cells: stored=" + pool.stored() + ", cap=" + pool.capacity());

        // Data component codec round-trip.
        EnergyCellData data = cell.getCellData();
        var nbt = EnergyCellData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(
                EnergyCellData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data),
                "energy cell data round-trips");
    }

    private void xpObeliskExchangeMagnetBottlesAndPool() {
        var fixture = new Fixture();
        BlockPos obeliskPos = fixture.pos.east();
        level.setBlock(obeliskPos, XpObeliskFeature.BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var obelisk = (XpObeliskBlockEntity) level.getBlockEntity(obeliskPos);
        check(
                obelisk != null && obelisk.getCapacity() == 10_000L && obelisk.getCollectRadius() == 3,
                "fresh obelisk is 10k XP / 3x3 magnet");

        // Exact player XP deposit and withdraw via real XpObeliskMenu (zero point loss!).
        XpMath.setPlayerTotalXp(fixture.player, XpMath.xpForLevel(35)); // 35 levels
        long startXp = XpMath.playerTotalXp(fixture.player);
        var menu = new XpObeliskMenu(89, fixture.player.getInventory(), obelisk);
        fixture.player.containerMenu = menu;
        check(menu.clickMenuButton(fixture.player, XpObeliskMenu.BUTTON_DEPOSIT_ALL), "deposit all XP succeeds");
        check(
                obelisk.getStoredXp() == startXp && XpMath.playerTotalXp(fixture.player) == 0L,
                "all 35 levels moved cleanly with zero loss");
        check(
                menu.clickMenuButton(fixture.player, XpObeliskMenu.BUTTON_WITHDRAW_TO_30),
                "withdraw to level 30 succeeds");
        check(
                fixture.player.experienceLevel == 30
                        && XpMath.playerTotalXp(fixture.player) == XpMath.xpForLevel(30)
                        && obelisk.getStoredXp() == startXp - XpMath.xpForLevel(30),
                "withdraw to level 30 gives exact 1395 XP and conserves total XP");

        // Automatic bidirectional bottle stack conversion (left input -> right output).
        obelisk.getInventory().setItem(XpObeliskBlockEntity.INPUT_SLOT, new ItemStack(Items.GLASS_BOTTLE, 3));
        long beforeFill = obelisk.getStoredXp();
        obelisk.serverTick();
        ItemStack filledOut = obelisk.getInventory().getItem(XpObeliskBlockEntity.OUTPUT_SLOT);
        check(
                obelisk.getStoredXp() == beforeFill - 3L * XpObeliskBlockEntity.XP_PER_BOTTLE
                        && obelisk.getInventory().getItem(XpObeliskBlockEntity.INPUT_SLOT).isEmpty()
                        && filledOut.is(Items.EXPERIENCE_BOTTLE)
                        && filledOut.getCount() == 3,
                "glass bottles in left slot automatically fill into XP bottles in right slot");

        obelisk.getInventory().setItem(XpObeliskBlockEntity.OUTPUT_SLOT, ItemStack.EMPTY);
        obelisk.getInventory().setItem(XpObeliskBlockEntity.INPUT_SLOT, new ItemStack(Items.EXPERIENCE_BOTTLE, 3));
        obelisk.serverTick();
        ItemStack emptyOut = obelisk.getInventory().getItem(XpObeliskBlockEntity.OUTPUT_SLOT);
        check(
                obelisk.getStoredXp() == beforeFill
                        && obelisk.getInventory().getItem(XpObeliskBlockEntity.INPUT_SLOT).isEmpty()
                        && emptyOut.is(Items.GLASS_BOTTLE)
                        && emptyOut.getCount() == 3,
                "XP bottles in left slot automatically drain into XP and glass bottles in right slot");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        // Orb magnet absorbs nearby ExperienceOrb.
        long beforeOrb = obelisk.getStoredXp();
        ExperienceOrb orb =
                new ExperienceOrb(level, obeliskPos.getX() + 0.5, obeliskPos.getY() + 1.0, obeliskPos.getZ() + 0.5, 42);
        level.addFreshEntity(orb);
        for (int t = 0; t < 10; t++) {
            obelisk.serverTick();
        }
        check(obelisk.getStoredXp() == beforeOrb + 42L && !orb.isAlive(), "orb magnet absorbs nearby XP orb cleanly");

        // Controller upgrades expand capacity & magnet area (3x3 -> 5x5 -> 7x7), and network pool aggregates XP.
        fixture.develop(DevelopmentAttribute.XP_STORAGE_CAPACITY, 1);
        fixture.develop(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, 1);
        check(obelisk.getCollectRadius() == 5, "level 1 magnet upgrade expands to 5x5");
        fixture.develop(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, 2);
        check(
                obelisk.getCapacity() == 50_000L && obelisk.getCollectRadius() == 7,
                "upgraded obelisk reaches 50k XP and 7x7 magnet");
        ResourceNetwork.PoolSummary xpPool = network.getPoolSummary(NetworkPoolType.EXPERIENCE);
        check(
                xpPool.nodeCount() == 1 && xpPool.stored() == obelisk.getStoredXp() && xpPool.capacity() == 50_000L,
                "network XP pool reports exact obelisk stock and capacity");

        // Codec round-trip.
        XpObeliskData data = obelisk.getObeliskData();
        var nbt = XpObeliskData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(XpObeliskData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data), "XP obelisk data round-trips");
    }
}
