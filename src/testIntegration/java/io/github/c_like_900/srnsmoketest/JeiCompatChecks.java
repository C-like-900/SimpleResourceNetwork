package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ImportBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternTerminalBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.item.PatternResourceEntry;
import io.github.c_like_900.simpleresourcenetwork.menu.ImportBusMenu;
import io.github.c_like_900.simpleresourcenetwork.menu.PatternTerminalMenu;
import io.github.c_like_900.simpleresourcenetwork.network.BusFilterEntry;
import io.github.c_like_900.simpleresourcenetwork.network.payload.BusFilterClickPayload;
import io.github.c_like_900.simpleresourcenetwork.patterneditor.JeiTransferPatternPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.List;

/**
 * Dedicated-server integration checks for Stage XI JEI 26.2 server-side bridges: verifies atomic Pattern Terminal JEI
 * recipe transfer (both 3x3 crafting and multi-resource fluid processing) and exact Bus ghost-filter assignment without
 * requiring JEI at runtime.
 */
final class JeiCompatChecks {
    private static final BlockPos ORIGIN = new BlockPos(46_000, 120, 46_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new JeiCompatChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-1, -1, -1), ORIGIN.offset(4, 2, 2))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        BlockPos ptPos = ORIGIN;
        BlockPos busPos = ORIGIN.offset(1, 0, 0);
        level.setBlock(ptPos, ModBlocks.PATTERN_TERMINAL.get().defaultBlockState(), 3);
        level.setBlock(busPos, ModBlocks.IMPORT_BUS.get().defaultBlockState(), 3);

        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(ptPos.getX() + 0.5, ptPos.getY(), ptPos.getZ() + 1.5);

        // 1. JEI 3x3 Crafting recipe transfer (Oak Log -> 4 Oak Planks)
        var ptBe = (PatternTerminalBlockEntity) level.getBlockEntity(ptPos);
        var ptMenu = new PatternTerminalMenu(141, player.getInventory(), ptBe);
        player.containerMenu = ptMenu;
        ptMenu.applyJeiTransfer(
                new JeiTransferPatternPayload(
                        141, false, List.of(new ItemStack(Items.OAK_LOG)), List.of(), List.of(), List.of()),
                player);
        check(!ptBe.isProcessingMode(), "crafting JEI transfer switches Pattern Terminal to 3x3 mode");
        check(ptBe.getGhostSlot(0).is(Items.OAK_LOG), "crafting JEI transfer placed Oak Log in slot 0");
        check(ptBe.getOutputPreview(0).is(Items.OAK_PLANKS), "crafting JEI transfer computed Oak Planks result");

        // 2. JEI Processing recipe transfer (Iron Ore + 1000 mB Water -> Iron Ingot + 500 mB Lava)
        var waterIn = PatternResourceEntry.ofFluid(Fluids.WATER, 1_000L);
        var lavaOut = PatternResourceEntry.ofFluid(Fluids.LAVA, 500L);
        ptMenu.applyJeiTransfer(
                new JeiTransferPatternPayload(
                        141,
                        true,
                        List.of(new ItemStack(Items.RAW_IRON, 2)),
                        List.of(new ItemStack(Items.IRON_INGOT, 3)),
                        List.of(waterIn),
                        List.of(lavaOut)),
                player);
        check(ptBe.isProcessingMode(), "processing JEI transfer switches Pattern Terminal to processing mode");
        check(
                ptBe.getGhostSlot(0).is(Items.RAW_IRON) && ptBe.getGhostSlot(0).getCount() == 2,
                "processing JEI transfer preserved input count");
        check(
                ptBe.getOutputPreview(0).is(Items.IRON_INGOT) && ptBe.getOutputPreview(0).getCount() == 3,
                "processing JEI transfer preserved output count");
        check(
                ptBe.getResourceInput(0) != null && ptBe.getResourceInput(0).amount() == 1_000L,
                "processing JEI transfer populated fluid input slot");
        check(
                ptBe.getResourceOutput(0) != null && ptBe.getResourceOutput(0).amount() == 500L,
                "processing JEI transfer populated fluid output slot");

        // 3. JEI Ghost-Drop exact item & fluid into Universal Import Bus filter
        var busBe = (ImportBusBlockEntity) level.getBlockEntity(busPos);
        var busMenu = (ImportBusMenu) busBe.createMenu(142, player.getInventory(), player);
        player.containerMenu = busMenu;
        busMenu.handleFilterClick(
                player,
                new BusFilterClickPayload(
                        142,
                        0,
                        BusFilterClickPayload.ACTION_SET_EXACT,
                        BusFilterEntry.ofItem(new ItemStack(Items.DIAMOND))));
        busMenu.handleFilterClick(
                player,
                new BusFilterClickPayload(
                        142,
                        1,
                        BusFilterClickPayload.ACTION_SET_EXACT,
                        BusFilterEntry.ofFluid(Identifier.withDefaultNamespace("water"))));
        check(busBe.getUniversalFilter().get(0).item().is(Items.DIAMOND), "JEI ghost-drop set Diamond on bus slot 0");
        check(
                busBe.getUniversalFilter().get(1).kind() == BusFilterEntry.Kind.FLUID
                        && "minecraft:water".equals(busBe.getUniversalFilter().get(1).resourceId()),
                "JEI ghost-drop set Water fluid on bus slot 1");

        player.containerMenu = player.inventoryMenu;
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-1, -1, -1), ORIGIN.offset(4, 2, 2))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("JeiCompatChecks: " + msg);
        }
    }
}
