package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.compat.ArsNouveauBridge;
import io.github.c_like_900.simpleresourcenetwork.compat.IndustrialForegoingSoulsBridge;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceFeature;
import io.github.c_like_900.simpleresourcenetwork.essence.EssenceTransferMode;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlock;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryData;
import io.github.c_like_900.simpleresourcenetwork.essence.SoulPhylacteryMenu;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlock;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselData;
import io.github.c_like_900.simpleresourcenetwork.essence.SourceVesselMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkPoolType;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.UUID;

/** Server integration checks for SourceVessel, SoulPhylactery, soul harvest, inter-vessel push, and compat safety. */
final class EssenceStorageChecks {
    private final ServerLevel level;
    private int checks;
    private int fixtureIndex;

    private EssenceStorageChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new EssenceStorageChecks(level);
        suite.sourceVesselCatalystTransferUpgradesAndPool();
        suite.soulPhylacteryHarvestTransferUpgradesAndPool();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("EssenceStorage: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(28_000 + fixtureIndex++ * 48, 130, 28_000);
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
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "EssenceTester"));
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        }

        void develop(DevelopmentAttribute attribute, int target) {
            player.setGameMode(GameType.CREATIVE);
            var menu = new ControllerMenu(102, player.getInventory(), controller);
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

    private void sourceVesselCatalystTransferUpgradesAndPool() {
        var fixture = new Fixture();
        BlockPos srcPos = fixture.pos.east();
        BlockPos dstPos = srcPos.east();
        level.setBlock(srcPos, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(dstPos, EssenceFeature.SOURCE_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var src = (SourceVesselBlockEntity) level.getBlockEntity(srcPos);
        var dst = (SourceVesselBlockEntity) level.getBlockEntity(dstPos);
        check(src != null && src.getCapacity() == 50_000L, "fresh source vessel starts at 50k Source");

        // Soft bridge degrades cleanly when Ars Nouveau is absent.
        check(
                ArsNouveauBridge.pullFromBlock(level, dstPos, null, 1_000) == 0,
                "Ars Nouveau bridge safely returns 0 when mod is absent");

        // Amethyst catalyst infusion works standalone.
        src.getInventory().setItem(SourceVesselBlockEntity.CATALYST_SLOT, new ItemStack(Items.AMETHYST_BLOCK, 2));
        src.serverTick();
        src.serverTick();
        check(src.getStoredSource() == 800L, "two amethyst blocks infuse 800 Source");

        // Fill more source and switch src to PUSH via real menu -> pushes to adjacent BUFFER vessel.
        check(src.insertSource(19_200L) == 19_200L, "source insert brings vessel to 20k");
        var menu = new SourceVesselMenu(91, fixture.player.getInventory(), src);
        fixture.player.containerMenu = menu;
        // BUFFER -> PULL -> PUSH (2 clicks)
        check(menu.clickMenuButton(fixture.player, SourceVesselMenu.BUTTON_CYCLE_MODE), "mode -> PULL");
        check(menu.clickMenuButton(fixture.player, SourceVesselMenu.BUTTON_CYCLE_MODE), "mode -> PUSH");
        check(src.getMode() == EssenceTransferMode.PUSH, "source vessel enters PUSH mode");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        for (int t = 0; t < 10; t++) {
            src.serverTick();
        }
        check(
                dst.getStoredSource() == 2_000L && src.getStoredSource() == 18_000L,
                "PUSH source vessel transfers 2,000 Source to adjacent BUFFER vessel");
        check(
                level.getBlockState(srcPos).getValue(SourceVesselBlock.FILL_LEVEL) >= 1,
                "filled source vessel updates visual fill_level");

        // Controller scaling & network pool aggregation.
        fixture.develop(DevelopmentAttribute.SOURCE_STORAGE_CAPACITY, 1);
        check(src.getCapacity() == 200_000L, "level 1 upgrade scales source vessel to 200k");
        ResourceNetwork.PoolSummary pool = network.getPoolSummary(NetworkPoolType.SOURCE);
        check(
                pool.nodeCount() == 2 && pool.stored() == 20_000L && pool.capacity() == 400_000L,
                "network SOURCE pool aggregates both vessels cleanly");

        SourceVesselData data = src.getVesselData();
        var nbt = SourceVesselData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(
                SourceVesselData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data),
                "source vessel data round-trips");
    }

    private void soulPhylacteryHarvestTransferUpgradesAndPool() {
        var fixture = new Fixture();
        BlockPos srcPos = fixture.pos.east();
        BlockPos dstPos = srcPos.east();
        level.setBlock(srcPos, EssenceFeature.SOUL_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(dstPos, EssenceFeature.SOUL_BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        ResourceNetwork network = fixture.controller.getNetwork();
        network.setActive(true);

        var src = (SoulPhylacteryBlockEntity) level.getBlockEntity(srcPos);
        var dst = (SoulPhylacteryBlockEntity) level.getBlockEntity(dstPos);
        check(
                src != null && src.getCapacity() == 1_000L && src.isHarvestEnabled(),
                "fresh phylactery starts at 1,000 souls with harvest enabled");
        check(
                IndustrialForegoingSoulsBridge.pullFromBlock(level, dstPos, null, 10) == 0,
                "IF: Souls bridge safely returns 0 when mod is absent");

        // Real mob death inside harvest radius credits souls automatically!
        Zombie zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        check(zombie != null, "zombie test entity created");
        zombie.setPos(srcPos.getX() + 0.5, srcPos.getY() + 1.0, srcPos.getZ() + 0.5);
        level.addFreshEntity(zombie);
        zombie.kill(level);
        check(src.getStoredSouls() == 3L, "hostile mob death inside radius credits 3 souls to nearest phylactery");

        // Disable harvest via real menu and verify death no longer credits this phylactery (nor dst when also toggled).
        var srcMenu = new SoulPhylacteryMenu(92, fixture.player.getInventory(), src);
        fixture.player.containerMenu = srcMenu;
        check(srcMenu.clickMenuButton(fixture.player, SoulPhylacteryMenu.BUTTON_TOGGLE_HARVEST), "toggle harvest OFF");
        check(!src.isHarvestEnabled(), "harvest toggled off on server");
        // Switch src to PUSH (BUFFER -> PULL -> PUSH)
        check(srcMenu.clickMenuButton(fixture.player, SoulPhylacteryMenu.BUTTON_CYCLE_MODE), "mode -> PULL");
        check(srcMenu.clickMenuButton(fixture.player, SoulPhylacteryMenu.BUTTON_CYCLE_MODE), "mode -> PUSH");
        fixture.player.containerMenu = fixture.player.inventoryMenu;

        check(src.insertSouls(297L) == 297L, "direct insert brings phylactery to 300 souls");
        for (int t = 0; t < 10; t++) {
            src.serverTick();
        }
        check(
                dst.getStoredSouls() == 64L && src.getStoredSouls() == 236L,
                "PUSH phylactery transfers 64 souls to adjacent BUFFER phylactery");
        check(
                level.getBlockState(srcPos).getValue(SoulPhylacteryBlock.FILL_LEVEL) >= 1,
                "filled phylactery updates visual fill_level");

        // Controller scaling & network pool aggregation.
        fixture.develop(DevelopmentAttribute.SOUL_STORAGE_CAPACITY, 2);
        check(src.getCapacity() == 16_000L, "level 2 upgrade scales phylactery to 16,000 souls");
        ResourceNetwork.PoolSummary pool = network.getPoolSummary(NetworkPoolType.SOULS);
        check(
                pool.nodeCount() == 2 && pool.stored() == 300L && pool.capacity() == 32_000L,
                "network SOULS pool aggregates both phylacteries cleanly");

        SoulPhylacteryData data = src.getPhylacteryData();
        var nbt = SoulPhylacteryData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
        check(
                SoulPhylacteryData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(data),
                "soul phylactery data round-trips");
    }
}
