package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorFeature;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.DeconstructorStatus;
import io.github.c_like_900.simpleresourcenetwork.deconstructor.QuantumDeconstructorBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.experience.XpObeliskFeature;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.init.ModDataComponents;
import io.github.c_like_900.simpleresourcenetwork.init.ModItems;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.UpgradeDeviceHub;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.storage.BulkStorageFeature;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologyBuilder;
import io.github.c_like_900.simpleresourcenetwork.topology.NetworkTopologySnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dedicated-server integration checks for Stage III (Quantum Deconstructor): real recipe breakdown at 25%→50% КПД,
 * linear durability scaling, deterministic fractional credits, enchantment XP extraction directly into XP Obelisk (with
 * no book stripping), blacklist &amp; anti-cycle enforcement, Controller hub gating, overflow buffer flushing, and
 * Topology Map classification.
 */
final class QuantumDeconstructorChecks {
    private static final BlockPos ORIGIN = new BlockPos(32_000, 120, 32_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new QuantumDeconstructorChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(8, 3, 4))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        BlockPos ctrlPos = ORIGIN;
        BlockPos cablePos = ORIGIN.offset(1, 0, 0);
        BlockPos decPos = ORIGIN.offset(2, 0, 0);
        BlockPos bulkPos = ORIGIN.offset(1, 0, 1);
        BlockPos xpPos = ORIGIN.offset(1, 1, 0);

        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(cablePos, ModBlocks.CABLE.get().defaultBlockState(), 3);
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        level.setBlock(xpPos, XpObeliskFeature.BLOCK.get().defaultBlockState(), 3);

        var controller = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        controller.getEnergyStorage().setEnergyDirectly(500_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();

        // 1. Before placing Deconstructor, its hub count is 0 and upgrades are device-locked
        check(
                controller.getUpgradeDeviceHubCounts().get(UpgradeDeviceHub.DECONSTRUCTOR.ordinal()) == 0
                        && !controller.isAttributeDeviceUnlocked(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY),
                "deconstructor upgrades locked until block is connected");

        // Place Quantum Deconstructor and rebuild network
        level.setBlock(decPos, DeconstructorFeature.BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();

        check(
                controller.getUpgradeDeviceHubCounts().get(UpgradeDeviceHub.DECONSTRUCTOR.ordinal()) == 1
                        && controller.isAttributeDeviceUnlocked(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY)
                        && controller.isAttributeDeviceUnlocked(DevelopmentAttribute.DECONSTRUCTOR_SPEED)
                        && controller.isAttributeDeviceUnlocked(DevelopmentAttribute.DECONSTRUCTOR_XP),
                "connecting Quantum Deconstructor unlocks its upgrade branch");

        var deconstructor = (QuantumDeconstructorBlockEntity) level.getBlockEntity(decPos);
        var xpObelisk = (XpObeliskBlockEntity) level.getBlockEntity(xpPos);
        var bulk = (BulkStorageBlockEntity) level.getBlockEntity(bulkPos);
        check(deconstructor.getEfficiencyPercent() == 25, "fresh deconstructor starts at 25% КПД");
        check(deconstructor.getCycleTicks() == 80, "fresh deconstructor starts at 80t cycle");

        // 2. Full Iron Chestplate (8 iron ingots) at 25% КПД -> exact 2 iron ingots directly into BulkStorage!
        deconstructor.getInventory().setItem(0, new ItemStack(Items.IRON_CHESTPLATE));
        for (int t = 0; t < 80; t++) {
            deconstructor.serverTick();
        }
        check(deconstructor.getInventory().getItem(0).isEmpty(), "iron chestplate consumed after 80 ticks");
        long ironCount = controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot"));
        check(ironCount == 2L, "25% КПД of 8-ingot chestplate yields exact 2 iron ingots (got " + ironCount + ")");

        // 3. Linear durability scaling + deterministic fractional credits (25% durability * 25% КПД * 8 = 0.50 each)
        ItemStack quarterArmorA = new ItemStack(Items.IRON_CHESTPLATE);
        quarterArmorA.setDamageValue((quarterArmorA.getMaxDamage() * 3) / 4);
        deconstructor.getInventory().setItem(0, quarterArmorA);
        for (int t = 0; t < 80; t++) {
            deconstructor.serverTick();
        }
        check(
                controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot")) == 2L,
                "first 25%-durability chestplate banks 0.5 iron credit without duping");
        ItemStack quarterArmorB = new ItemStack(Items.IRON_CHESTPLATE);
        quarterArmorB.setDamageValue((quarterArmorB.getMaxDamage() * 3) / 4);
        deconstructor.getInventory().setItem(0, quarterArmorB);
        for (int t = 0; t < 80; t++) {
            deconstructor.serverTick();
        }
        check(
                controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot")) == 3L,
                "second 25%-durability chestplate combines fractional credits to emit exact 1 iron ingot");

        // 4. Blacklisted items (Antimatter) and anti-cycle items (Iron Ingot) are rejected safely
        deconstructor.getInventory().setItem(0, new ItemStack(AntimatterFeature.ANTIMATTER.get()));
        deconstructor.serverTick();
        check(
                deconstructor.getStatus() == DeconstructorStatus.UNSUPPORTED
                        && !deconstructor.getInventory().getItem(0).isEmpty(),
                "non_deconstructable tag strictly blocks Antimatter");
        deconstructor.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 9));
        deconstructor.serverTick();
        check(
                deconstructor.getStatus() == DeconstructorStatus.UNSUPPORTED
                        && deconstructor.getInventory().getItem(0).getCount() == 9,
                "1-block-to-9-ingots unpacking cycle is rejected");
        deconstructor.getInventory().setItem(0, ItemStack.EMPTY);

        // 5. Enchanted Sword with DECONSTRUCTOR_XP = 0 -> materials only, 0 XP extracted
        var enchRegistry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var sharpness = enchRegistry.getOrThrow(Enchantments.SHARPNESS);
        ItemStack enchantedSword = new ItemStack(Items.IRON_SWORD);
        ItemEnchantments.Mutable swordEnch = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        swordEnch.set(sharpness, 4);
        enchantedSword.set(DataComponents.ENCHANTMENTS, swordEnch.toImmutable());
        deconstructor.getInventory().setItem(0, enchantedSword);
        for (int t = 0; t < 80; t++) {
            deconstructor.serverTick();
        }
        check(xpObelisk.getStoredXp() == 0L, "locked DECONSTRUCTOR_XP does not extract enchantment XP");

        // 6. Upgrade Controller to Max Deconstructor (КПД 50%, Speed 8t, XP unlocked)
        List<Integer> maxLevels = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        maxLevels.set(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY.ordinal(), 4);
        maxLevels.set(DevelopmentAttribute.DECONSTRUCTOR_SPEED.ordinal(), 4);
        maxLevels.set(DevelopmentAttribute.DECONSTRUCTOR_XP.ordinal(), 1);
        ItemStack upgradedCtrl = new ItemStack(ModItems.CONTROLLER.get());
        upgradedCtrl.set(ModDataComponents.CONTROLLER_DATA.get(), new ControllerData(maxLevels, List.of(), 500_000));
        controller.applyComponentsFromItemStack(upgradedCtrl);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();

        check(deconstructor.getEfficiencyPercent() == 50, "lv4 efficiency reaches exact 50% КПД");
        check(deconstructor.getCycleTicks() == 8, "lv4 speed reaches exact 8t cycle");
        check(deconstructor.isXpExtractionUnlocked(), "lv1 XP upgrade unlocks XP extraction");

        // Full Iron Chestplate at 50% КПД -> +4 iron ingots (in just 8 ticks!)
        long ironBefore50 = controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot"));
        deconstructor.getInventory().setItem(0, new ItemStack(Items.IRON_CHESTPLATE));
        for (int t = 0; t < 8; t++) {
            deconstructor.serverTick();
        }
        long ironAfter50 = controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot"));
        check(
                ironAfter50 - ironBefore50 == 4L,
                "50% КПД of 8-ingot chestplate yields exact 4 iron ingots (got " + (ironAfter50 - ironBefore50) + ")");

        // 7. Enchanted Book with DECONSTRUCTOR_XP unlocked -> feeds XP directly into XP Obelisk!
        ItemStack enchantedBook = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable bookEnch = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        bookEnch.set(sharpness, 5);
        enchantedBook.set(DataComponents.STORED_ENCHANTMENTS, bookEnch.toImmutable());
        deconstructor.getInventory().setItem(0, enchantedBook);
        for (int t = 0; t < 8; t++) {
            deconstructor.serverTick();
        }
        check(
                deconstructor.getInventory().getItem(0).isEmpty() && xpObelisk.getStoredXp() > 0L,
                "enchanted book extracts XP straight into network XP Obelisk (stored=" + xpObelisk.getStoredXp() + ")");
        check(deconstructor.getLastExtractedXp() == xpObelisk.getStoredXp(), "GUI telemetry records extracted XP");

        // 8. Overflow buffer fallback when network has no item storage, then auto-flushes when BulkStorage returns
        level.setBlock(bulkPos, Blocks.AIR.defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();
        deconstructor.getInventory().setItem(0, new ItemStack(Items.IRON_CHESTPLATE));
        for (int t = 0; t < 8; t++) {
            deconstructor.serverTick();
        }
        check(
                deconstructor.getInventory().getItem(QuantumDeconstructorBlockEntity.INPUT_SLOTS).is(Items.IRON_INGOT)
                        && deconstructor.getInventory().getItem(QuantumDeconstructorBlockEntity.INPUT_SLOTS).getCount()
                                == 4,
                "when network storage is absent, output safely lands in internal overflow buffer");
        level.setBlock(bulkPos, BulkStorageFeature.BLOCK.get().defaultBlockState(), 3);
        NetworkGraph.rebuildNetwork(level, ctrlPos, controller.getNetwork());
        controller.serverTick();
        deconstructor.serverTick();
        check(
                deconstructor.getInventory().getItem(QuantumDeconstructorBlockEntity.INPUT_SLOTS).isEmpty()
                        && controller.getNetwork().getMonitorItemCount(Identifier.parse("minecraft:iron_ingot")) == 4L,
                "overflow buffer automatically flushes into network storage when space becomes available");

        // 9. Topology Map classifies Quantum Deconstructor under CAT_MACHINE
        var topo = NetworkTopologyBuilder.build(controller, 95);
        check(
                topo.nodes().stream()
                        .anyMatch(
                                n ->
                                        n.blockId().equals("simple_resource_network:quantum_deconstructor")
                                                && n.category() == NetworkTopologySnapshot.CAT_MACHINE),
                "NetworkTopologyBuilder classifies Quantum Deconstructor as CAT_MACHINE");
        check(bulk != null, "fixture sanity");
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("QuantumDeconstructorChecks: " + msg);
        }
    }
}
