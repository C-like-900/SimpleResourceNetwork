package io.github.c_like_900.srnsmoketest;

import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.teleport.QuantumPadBlock;
import io.github.c_like_900.simpleresourcenetwork.teleport.QuantumPadBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.teleport.ReturnTeleporterData;
import io.github.c_like_900.simpleresourcenetwork.teleport.ReturnTeleporterItem;
import io.github.c_like_900.simpleresourcenetwork.teleport.TeleportFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/**
 * Dedicated-server integration checks for Stage VII (1:1 Quantum Pads &amp; FE Return Teleporter): verifies 1:1
 * pairing, re-linking unlinks old partners cleanly, active blockstate sync with network power, arrival bounce-back
 * immunity, and ReturnTeleporterData binding &amp; FE charge persistence.
 */
final class TeleportChecks {
    private static final BlockPos ORIGIN = new BlockPos(38_000, 120, 38_000);
    private int checks;

    static int run(ServerLevel level) {
        var suite = new TeleportChecks();
        suite.runAll(level);
        return suite.checks;
    }

    private void runAll(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(8, 3, 4))) {
            level.getChunkAt(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        BlockPos ctrlPos = ORIGIN;
        BlockPos padAPos = ORIGIN.offset(1, 0, 0);
        BlockPos padBPos = ORIGIN.offset(2, 0, 0);
        BlockPos padCPos = ORIGIN.offset(3, 0, 0);

        level.setBlock(ctrlPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(padAPos, TeleportFeature.PAD_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(padBPos, TeleportFeature.PAD_BLOCK.get().defaultBlockState(), 3);
        level.setBlock(padCPos, TeleportFeature.PAD_BLOCK.get().defaultBlockState(), 3);

        var ctrl = (ControllerBlockEntity) level.getBlockEntity(ctrlPos);
        ctrl.getEnergyStorage().setEnergyDirectly(200_000);
        NetworkGraph.rebuildNetwork(level, ctrlPos, ctrl.getNetwork());
        ctrl.serverTick();

        var padA = (QuantumPadBlockEntity) level.getBlockEntity(padAPos);
        var padB = (QuantumPadBlockEntity) level.getBlockEntity(padBPos);
        var padC = (QuantumPadBlockEntity) level.getBlockEntity(padCPos);

        check(!padA.isLinked() && !padB.isLinked(), "new Quantum Pads start unlinked");

        // 1. Strict 1:1 pairing A <-> B
        QuantumPadBlockEntity.linkPair(padA, padB);
        check(padA.isLinked() && padBPos.equals(padA.getLinkedPos()), "Pad A linked to Pad B");
        check(padB.isLinked() && padAPos.equals(padB.getLinkedPos()), "Pad B linked symmetrically to Pad A");
        check(
                level.getBlockState(padAPos).getValue(QuantumPadBlock.ACTIVE),
                "powered linked Pad A switches to ACTIVE visual state");

        // 2. Re-linking A <-> C automatically unlinks B (strict 1:1 guarantee!)
        QuantumPadBlockEntity.linkPair(padA, padC);
        check(padCPos.equals(padA.getLinkedPos()), "Pad A now linked to Pad C");
        check(padAPos.equals(padC.getLinkedPos()), "Pad C linked to Pad A");
        check(!padB.isLinked(), "former partner Pad B cleanly unlinked to enforce strict 1:1");

        // 3. Arrival immunity prevents instant bounce-back loop
        UUID fakeUuid = UUID.randomUUID();
        padC.markArrived(fakeUuid);
        check(padC.hasArrivalImmunity(fakeUuid), "arrival immunity prevents instant reverse teleport");

        // 4. Return Teleporter binding + FE charge component round-trip
        ItemStack ret = TeleportFeature.RETURN_ITEM.get().getDefaultInstance();
        ReturnTeleporterData d0 = ReturnTeleporterItem.getData(ret);
        check(!d0.bound() && d0.storedEnergy() == 50_000, "fresh Return Teleporter starts unbound with 50k FE");
        String overworldDim = level.dimension().identifier().toString();
        ReturnTeleporterItem.setData(ret, d0.withBinding(padAPos, overworldDim).withEnergy(180_000));
        ReturnTeleporterData d1 = ReturnTeleporterItem.getData(ret);
        check(d1.bound() && padAPos.equals(d1.targetPos()) && d1.storedEnergy() == 180_000, "binding & FE stored");
        check(
                QuantumPadBlockEntity.resolvePad(level.getServer(), d1.targetPos(), d1.targetDimension(), true) == padA,
                "bound pad resolves cleanly from server registry");

        // 5. Removing pad A unlinks partner pad C
        padA.unlinkPartner();
        check(!padA.isLinked() && !padC.isLinked(), "unlinking clears both sides");

        for (BlockPos p : BlockPos.betweenClosed(ORIGIN.offset(-2, -1, -2), ORIGIN.offset(8, 3, 4))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private void check(boolean ok, String msg) {
        checks++;
        if (!ok) {
            throw new AssertionError("TeleportChecks: " + msg);
        }
    }
}
