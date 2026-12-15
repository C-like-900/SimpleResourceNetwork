package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.item.CraftingPatternItem;
import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepEntryView;
import io.github.c_like_900.simpleresourcenetwork.stock.StockKeepRule;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Dedicated-server integration checks for Stage 2 Auto Stock-Keeping: Controller upgrade unlock, hysteresis (Min/Max),
 * duplicate-order suppression while in-flight, live terminal view building, and NBT persistence.
 */
final class StockKeeperChecks {
    private static final int BASE_X = 6_450;
    private static final int BASE_Y = 120;
    private static final int BASE_Z = 6_450;

    private final ServerLevel level;
    private int checks;

    private StockKeeperChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new StockKeeperChecks(level);
        suite.runAll();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("StockKeeperChecks: " + message);
        }
    }

    private BlockEntity place(int x, int y, int z, BlockState state) {
        BlockPos pos = new BlockPos(x, y, z);
        level.setBlock(pos, state, 3);
        return level.getBlockEntity(pos);
    }

    private void clearBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private void runAll() {
        int ox = BASE_X;
        int oy = BASE_Y;
        int oz = BASE_Z;
        clearBox(ox - 2, oy - 1, oz - 2, ox + 6, oy + 2, oz + 4);

        var controller = (ControllerBlockEntity) place(ox, oy, oz, ModBlocks.CONTROLLER.get().defaultBlockState());
        place(ox + 1, oy, oz, ModBlocks.CABLE.get().defaultBlockState());
        var logsDrawer =
                (StorageDrawerBlockEntity) place(ox, oy, oz - 1, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());
        var planksDrawer =
                (StorageDrawerBlockEntity)
                        place(ox + 1, oy, oz - 1, ModBlocks.STORAGE_DRAWER.get().defaultBlockState());

        controller.getEnergyStorage().setEnergyDirectly(controller.getEnergyStorage().getMaxEnergyStored());
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);

        // 1. Upgrade requires a connected Pattern Provider (Crafter)
        check(!controller.isStockKeeperUnlocked(), "STOCK_KEEPER starts locked on fresh controller");
        check(
                !controller.isAttributeDeviceUnlocked(DevelopmentAttribute.STOCK_KEEPER),
                "STOCK_KEEPER device gate stays locked without a connected Pattern Provider");

        // Place Pattern Provider facing EAST into a vanilla Crafter (with chest in front for output)
        var crafter =
                (CrafterBlockEntity)
                        place(
                                ox + 2,
                                oy,
                                oz,
                                ModBlocks.CRAFTER
                                        .get()
                                        .defaultBlockState()
                                        .setValue(CrafterBlock.FACING, Direction.EAST));
        place(ox + 3, oy, oz, Blocks.CRAFTER.defaultBlockState());

        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);

        check(
                controller.isAttributeDeviceUnlocked(DevelopmentAttribute.STOCK_KEEPER),
                "connecting Pattern Provider unlocks STOCK_KEEPER device gate");

        // Encode 1 Oak Log -> 4 Oak Planks pattern
        PatternData planksPattern =
                new PatternData(List.of(new ItemStack(Items.OAK_LOG, 1)), new ItemStack(Items.OAK_PLANKS, 4), false);
        ItemStack patternCard = new ItemStack(ModItems.CRAFTING_PATTERN.get());
        CraftingPatternItem.setPatternData(patternCard, planksPattern);
        crafter.getPatternInventory().setStackInSlot(0, patternCard);

        // Seed 64 Oak Logs in network
        controller.getNetwork().insertItem(new ItemStack(Items.OAK_LOG, 64), false);

        // 2. While upgrade is locked, a saved rule must NOT schedule crafts
        ItemStack planksTarget = new ItemStack(Items.OAK_PLANKS, 1);
        check(
                controller.setStockKeepRule(new StockKeepRule(planksTarget, 8, 20, true)),
                "controller stores stock-keep rule");
        controller.runStockKeeperCheckNow();
        check(
                controller.getNetwork().getInFlightCraftCount(planksTarget) == 0,
                "locked STOCK_KEEPER upgrade must not trigger autocrafting");

        // 3. Purchase STOCK_KEEPER upgrade legitimately using its configured costs
        List<ItemStack> upgradeCost = DevelopmentConfig.cost(DevelopmentAttribute.STOCK_KEEPER, 1);
        // Place a BulkStorage on the cable so all upgrade cost items fit cleanly
        place(
                ox + 1,
                oy,
                oz + 1,
                io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature.BLOCK.get().defaultBlockState());
        NetworkGraph.rebuildNetwork(level, controller.getBlockPos(), controller.getNetwork());
        controller.getNetwork().setActive(true);
        for (ItemStack req : upgradeCost) {
            controller.getNetwork().insertItem(req.copy(), false);
        }
        String purchaseResult = controller.purchaseDevelopment(DevelopmentAttribute.STOCK_KEEPER, 0);
        check(
                controller.getDevelopmentLevel(DevelopmentAttribute.STOCK_KEEPER) == 1
                        && controller.isStockKeeperUnlocked(),
                "purchasing STOCK_KEEPER upgrade unlocks level 1: " + purchaseResult);

        // 4. First Stock Keeper pass triggers 1 job up to maxAmount (20 planks = 5 cycles * 4)
        controller.runStockKeeperCheckNow();
        int inFlight = controller.getNetwork().getInFlightCraftCount(planksTarget);
        int activeJobCount = controller.getNetwork().getActiveJobsMap().size();
        check(
                inFlight == 20 && activeJobCount == 1,
                "Stock Keeper schedules 20 planks (got inFlight=" + inFlight + ")");

        // 5. Second pass while in flight must NOT spawn duplicate orders
        controller.runStockKeeperCheckNow();
        check(
                controller.getNetwork().getInFlightCraftCount(planksTarget) == 20
                        && controller.getNetwork().getActiveJobsMap().size() == 1,
                "Stock Keeper suppresses duplicate orders while craft is in flight");

        // Verify live terminal view accurately reports stored, inFlight, min, max, enabled, hasPattern
        List<StockKeepEntryView> views = controller.buildStockKeepViews();
        check(views.size() == 1, "buildStockKeepViews exposes configured craftable item");
        StockKeepEntryView view = views.getFirst();
        check(
                view.stored() == 0
                        && view.inFlight() == 20
                        && view.minAmount() == 8
                        && view.maxAmount() == 20
                        && view.enabled()
                        && view.hasPattern(),
                "StockKeepEntryView telemetry matches live network state");

        // 6. Cancel job and test hysteresis (Min = 8, Max = 20):
        // With 10 planks stored (>= Min 8), NO craft should start!
        controller.getNetwork().cancelAllJobs();
        controller.getNetwork().insertItem(new ItemStack(Items.OAK_PLANKS, 10), false);
        controller.runStockKeeperCheckNow();
        check(
                controller.getNetwork().getInFlightCraftCount(planksTarget) == 0,
                "hysteresis holds: 10 planks >= Min 8 does not start restock");

        // Drop stored to 6 (< Min 8) -> orders deficit 20 - 6 = 14 (rounded up to 4 cycles * 4 = 16 planks)
        controller.getNetwork().extractItem(planksTarget, 4, false);
        check(controller.getNetwork().getStoredCount(planksTarget) == 6, "6 planks remain in storage");
        controller.runStockKeeperCheckNow();
        int restockInFlight = controller.getNetwork().getInFlightCraftCount(planksTarget);
        check(
                restockInFlight == 16,
                "dropping below Min 8 triggers craft up to Max 20 (14 needed -> 4 cycles * 4 = 16, got "
                        + restockInFlight
                        + ")");

        // 7. Disabling rule stops restocking; NBT persistence retains rule across reload
        controller.getNetwork().cancelAllJobs();
        controller.setStockKeepRule(new StockKeepRule(planksTarget, 8, 20, false));
        controller.runStockKeeperCheckNow();
        check(
                controller.getNetwork().getInFlightCraftCount(planksTarget) == 0,
                "disabled stock-keep rule does not trigger restock");

        var savedTag = controller.saveCustomOnly(level.registryAccess());
        var reloaded = new ControllerBlockEntity(controller.getBlockPos(), controller.getBlockState());
        reloaded.setLevel(level);
        reloaded.loadWithComponents(
                net.minecraft.world.level.storage.TagValueInput.create(
                        net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
        check(
                reloaded.getStockKeepRules().size() == 1
                        && reloaded.getStockKeepRules().getFirst().minAmount() == 8
                        && reloaded.getStockKeepRules().getFirst().maxAmount() == 20
                        && !reloaded.getStockKeepRules().getFirst().enabled()
                        && reloaded.isStockKeeperUnlocked(),
                "Controller NBT save/load preserves StockKeepRules and STOCK_KEEPER unlock level");

        // 8. Removing rule cleans list cleanly
        check(controller.removeStockKeepRule(planksTarget), "removeStockKeepRule deletes rule");
        check(controller.getStockKeepRules().isEmpty(), "stockKeepRules list is empty after removal");
    }
}
