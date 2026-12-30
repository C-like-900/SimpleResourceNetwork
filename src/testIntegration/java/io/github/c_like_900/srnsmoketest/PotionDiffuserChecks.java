package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionDiffuserMath;
import io.github.c_like_900.simpleresourcenetwork.potion.PotionFeature;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Dedicated-server integration checks for Stage VIII (Alchemical Potion Diffuser): verifies zero-waste idling with no
 * targets, automatic bottled-potion extraction from SRN storage with ×6 duration expansion, empty Glass Bottle return
 * back into the network, and live potion effect application onto entities in radius.
 */
final class PotionDiffuserChecks {
    private static final BlockPos ORIGIN = new BlockPos(40_000, 120, 40_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new PotionDiffuserChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(6, 4, 6))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        // Pump pending chunk-status callbacks so entity sections for freshly loaded chunks become TRACKED.
        while (level.getChunkSource().pollTask()) {}

        BlockPos ctrlPos = ORIGIN;
        BlockPos bulkPos = ORIGIN.offset(1, 0, 0);
        BlockPos diffPos = ORIGIN.offset(2, 0, 0);
        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(diffPos, PotionFeature.BLOCK.get().defaultBlockState(), 3);

        var swiftPotion = BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace("swiftness")).orElseThrow();
        var speedEffect = BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace("speed")).orElseThrow();
        ItemStack swiftBottle = PotionContents.createItemStack(Items.POTION, swiftPotion);

        var bulk = (BulkStorageBlockEntity) level.getBlockEntity(bulkPos);
        try (Transaction tx = Transaction.openRoot()) {
            bulk.getItemHandler().insert(ItemResource.of(swiftBottle), 4, tx);
            tx.commit();
        }

        var ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        ctrl.getEnergyStorage().setEnergyDirectly(100_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, ctrl.getNetwork());
        ctrl.serverTick();

        var diffuser = (PotionDiffuserBlockEntity) level.getBlockEntity(diffPos);
        diffuser.applyConfig(
                new PotionDiffuserMath.DiffuserConfig(24, PotionDiffuserMath.TARGET_ALL, PotionDiffuserMath.RS_ALWAYS));
        check(diffuser.setChannelFilter(0, swiftBottle), "Swiftness potion filter accepted on channel 0");

        // 1. No targets nearby -> ZERO bottles consumed!
        int hitEmpty = diffuser.executeDiffusionPulse(level);
        check(hitEmpty == 0, "no targets in radius -> 0 affected");
        check(ctrl.getNetwork().getStoredCount(swiftBottle) == 4, "zero potion wasted when no targets nearby");

        // 2. Spawn a live Cow nearby and run a diffusion pulse
        var cowType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("cow"));
        var target = (LivingEntity) cowType.create(level, EntitySpawnReason.COMMAND);
        target.snapTo(diffPos.getX() + 3.5, diffPos.getY(), diffPos.getZ() + 0.5, 0f, 0f);
        boolean added = level.addFreshEntity(target);
        check(added, "Cow spawned cleanly in test level");

        int hit = diffuser.executeDiffusionPulse(level);
        check(hit >= 1, "diffuser applied aura to target entity in radius");
        check(target.hasEffect(speedEffect), "target received real Speed effect from Swiftness potion");
        check(ctrl.getNetwork().getStoredCount(swiftBottle) == 3, "consumed exactly 1 Swiftness bottle from network");
        check(
                ctrl.getNetwork().getStoredCount(new ItemStack(Items.GLASS_BOTTLE)) == 1,
                "returned empty Glass Bottle cleanly back into network storage");
        check(
                diffuser.getChannelChargeTicks(0) == 21_600 - PotionDiffuserMath.PULSE_INTERVAL_TICKS,
                "single 3m bottle yielded ×6 duration charge minus 1 pulse");

        target.discard();
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(6, 4, 6))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("PotionDiffuserChecks: " + msg);
        }
    }
}
