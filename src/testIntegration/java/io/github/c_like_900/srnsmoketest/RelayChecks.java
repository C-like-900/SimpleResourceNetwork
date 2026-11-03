package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.PatternStorageBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.relay.CraftingRelayRoutes;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayConfig;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Real block entities, bidirectional linking, front-only routing, server menu payment and actual component loot. */
final class RelayChecks {
    private final ServerLevel level;
    private int checks, fixture;

    private RelayChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new RelayChecks(level);
        suite.capacityAndAtomicPairs();
        suite.migration();
        suite.orangeRoutes();
        suite.greenAndDimensionRoutes();
        suite.unavailableAndBreak();
        suite.purchasesAndLoot();
        return suite.checks;
    }

    private void check(boolean value, String message) {
        checks++;
        if (!value) {
            throw new AssertionError("Relay: " + message);
        }
    }

    private BlockPos reset() {
        BlockPos pos = new BlockPos(2600 + 40 * fixture++, 120, 2600);
        for (BlockPos point : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(20, 1, 12))) {
            level.getChunkAt(point);
            level.setBlock(point, Blocks.AIR.defaultBlockState(), 2);
        }
        return pos;
    }

    private WirelessTransceiverBlockEntity relay(BlockPos pos) {
        level.setBlock(pos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        return (WirelessTransceiverBlockEntity) level.getBlockEntity(pos);
    }

    private void capacityAndAtomicPairs() {
        BlockPos pos = reset();
        var hub = relay(pos);
        List<WirelessTransceiverBlockEntity> peers = new ArrayList<>();
        check(hub.getLinkCapacity() == 1, "new block starts with exactly one connection");
        for (int level = 0; level <= 3; level++) {
            hub.setUpgradeLevel(level);
            check(hub.getLinkCapacity() == (1 << level), "capacity progression stage " + level);
        }
        for (int i = 0; i < 8; i++) {
            var peer = relay(pos.offset(4 + i, 0, 3));
            peers.add(peer);
            check(WirelessTransceiverBlockEntity.linkBidirectional(hub, peer), "hub links independent peer " + i);
        }
        var ninth = relay(pos.south(8));
        check(
                !WirelessTransceiverBlockEntity.linkBidirectional(hub, ninth)
                        && hub.getConnectionCount() == 8
                        && ninth.getConnectionCount() == 0,
                "full first endpoint leaves both ends unchanged");
        var free = relay(pos.south(10));
        check(
                !WirelessTransceiverBlockEntity.linkBidirectional(free, peers.getFirst())
                        && free.getConnectionCount() == 0
                        && peers.getFirst().getConnectionCount() == 1,
                "full second endpoint leaves both ends unchanged");
        hub.removeConnection(level.dimension(), peers.getFirst().getBlockPos());
        check(
                hub.getConnectionCount() == 7 && peers.getFirst().getConnectionCount() == 0,
                "pair removal updates exactly its two endpoints");
        check(
                peers.subList(1, 8).stream().allMatch(peer -> peer.hasTarget(level.dimension(), pos)),
                "pair removal preserves every unrelated reciprocal edge");
        check(
                WirelessTransceiverBlockEntity.linkBidirectional(hub, ninth) && hub.getConnectionCount() == 8,
                "released capacity can be reused without replacing another peer");
        check(
                RelayChannel.NETWORK.color() == 0xFF38A5FF
                        && RelayChannel.CRAFTING.color() == 0xFFFF9500
                        && RelayChannel.ENTANGLED.color() == 0xFF38D66B,
                "cyan/orange/green are stable channel identities for HUD and lines");
    }

    private WirelessTransceiverBlockEntity load(CompoundTag tag) {
        var relay =
                new WirelessTransceiverBlockEntity(
                        BlockPos.ZERO, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState());
        relay.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        return relay;
    }

    private void migration() {
        var legacy = new CompoundTag();
        legacy.putString("TargetDim", level.dimension().identifier().toString());
        legacy.putInt("TargetX", 11);
        legacy.putInt("TargetY", 72);
        legacy.putInt("TargetZ", -9);
        var first = load(legacy);
        check(
                first.getLinkCapacity() == 1
                        && first.getConnectionCount() == 1
                        && first.getTargetPos().equals(new BlockPos(11, 72, -9)),
                "legacy single target migrates losslessly at base capacity");
        var multiple = new CompoundTag();
        multiple.putInt("TargetCount", 8);
        multiple.putInt("RelayLevel", 0);
        for (int i = 0; i < 8; i++) {
            multiple.putString("TDim_" + i, level.dimension().identifier().toString());
            multiple.putInt("TX_" + i, i + 1);
            multiple.putInt("TY_" + i, 120);
            multiple.putInt("TZ_" + i, 3);
        }
        var migrated = load(multiple);
        check(
                migrated.getConnectionCount() == 8
                        && migrated.getLinkCapacity() == 8
                        && migrated.getUpgradeLevel() == 3,
                "legacy multipeer data retains eight unique targets and sufficient capacity");
        multiple.putString("TDim_3", "invalid::dimension");
        check(
                load(multiple).getConnectionCount() == 7,
                "invalid target dimension is skipped without deleting valid targets");
    }

    private void orangeRoutes() {
        BlockPos pos = reset();
        level.setBlock(
                pos,
                ModBlocks.PATTERN_STORAGE
                        .get()
                        .defaultBlockState()
                        .setValue(PatternStorageBlock.FACING, Direction.EAST),
                3);
        var storage = (PatternStorageBlockEntity) level.getBlockEntity(pos);
        var source = relay(pos.east());
        var receiver = relay(pos.east(10));
        level.setBlock(pos.east(11), ModBlocks.CRAFTING_CABLE.get().defaultBlockState(), 3);
        BlockPos crafter = pos.east(12);
        level.setBlock(crafter, ModBlocks.CRAFTER.get().defaultBlockState(), 3);
        check(source.getRelayChannel() == RelayChannel.CRAFTING, "relay directly at vault FRONT adopts orange channel");
        check(
                WirelessTransceiverBlockEntity.linkBidirectional(source, receiver)
                        && receiver.getRelayChannel() == RelayChannel.CRAFTING,
                "new remote counterpart inherits the source orange role");
        check(
                CraftingRelayRoutes.referencedStorages(level, crafter).equals(List.of(storage)),
                "remote orange cable/crafter resolves the actual source vault entity");
        var side = relay(pos.south());
        check(side.getRelayChannel() == RelayChannel.NETWORK, "side adjacency to a vault never adopts orange role");
        level.setBlock(pos, storage.getBlockState().setValue(PatternStorageBlock.FACING, Direction.NORTH), 3);
        check(
                CraftingRelayRoutes.referencedStorages(level, crafter).isEmpty(),
                "rotating the only front output severs the old orange reference");
    }

    private void greenAndDimensionRoutes() {
        BlockPos pos = reset();
        level.setBlock(
                pos,
                io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature.STORAGE_BLOCK
                        .get()
                        .defaultBlockState()
                        .setValue(io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock.FACING, Direction.EAST),
                3);
        var green = relay(pos.east());
        var remote = relay(pos.east(8));
        check(
                green.getRelayChannel() == RelayChannel.ENTANGLED
                        && WirelessTransceiverBlockEntity.linkBidirectional(green, remote)
                        && remote.getRelayChannel() == RelayChannel.ENTANGLED,
                "green source and its new remote receiver share the inherited entangled channel");
        green.setUpgradeLevel(1);
        BlockPos vault = pos.south(5);
        level.setBlock(
                vault,
                ModBlocks.PATTERN_STORAGE
                        .get()
                        .defaultBlockState()
                        .setValue(PatternStorageBlock.FACING, Direction.EAST),
                3);
        var orange = relay(vault.east());
        check(
                !WirelessTransceiverBlockEntity.linkBidirectional(green, orange)
                        && orange.getConnectionCount() == 0
                        && green.getConnectionCount() == 1,
                "green/orange mismatch never mutates either endpoint");
        level.setBlock(vault.east(), ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState(), 3);
        var dimensionalSource = (WirelessTransceiverBlockEntity) level.getBlockEntity(vault.east());
        ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        check(nether != null, "cross-dimension target level exists");
        BlockPos targetPos = new BlockPos(2600, 120, 2600);
        nether.getChunkAt(targetPos);
        nether.removeBlock(targetPos, false);
        nether.setBlock(targetPos, ModBlocks.DIMENSIONAL_TRANSCEIVER.get().defaultBlockState(), 3);
        var dimensionalTarget = (WirelessTransceiverBlockEntity) nether.getBlockEntity(targetPos);
        check(
                WirelessTransceiverBlockEntity.linkBidirectional(dimensionalSource, dimensionalTarget)
                        && dimensionalTarget.getRelayChannel() == RelayChannel.CRAFTING,
                "both dimensional endpoints carry orange channel across dimensions; source="
                        + dimensionalSource.getClass().getSimpleName()
                        + "/"
                        + dimensionalSource.getRelayChannel()
                        + "/"
                        + dimensionalSource.isRemoved()
                        + "/"
                        + dimensionalSource.getConnectionCount()
                        + ", target="
                        + dimensionalTarget.getClass().getSimpleName()
                        + "/"
                        + dimensionalTarget.getRelayChannel()
                        + "/"
                        + dimensionalTarget.isRemoved()
                        + "/"
                        + dimensionalTarget.getConnectionCount());
        BlockPos remoteCrafter = targetPos.east();
        nether.getChunkAt(remoteCrafter);
        nether.setBlock(remoteCrafter, ModBlocks.CRAFTER.get().defaultBlockState(), 3);
        check(
                CraftingRelayRoutes.referencedStorages(nether, remoteCrafter)
                        .equals(List.of(level.getBlockEntity(vault))),
                "cross-dimension orange discovery returns the source entity in the source dimension");
    }

    private void unavailableAndBreak() {
        BlockPos pos = reset();
        var first = relay(pos);
        var second = relay(pos.east(5));
        check(WirelessTransceiverBlockEntity.linkBidirectional(first, second), "break fixture starts reciprocal");
        level.setBlock(second.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        first.reconcileLinks();
        check(first.getConnectionCount() == 0, "nonplayer block removal releases reciprocal capacity");
        var far = new BlockPos(2_000_000, 120, 2_000_000);
        boolean loadedBefore = level.hasChunk(far.getX() >> 4, far.getZ() >> 4);
        first.addConnection(level.dimension(), far);
        check(
                first.resolveTargets(level.getServer()).isEmpty() && first.getConnectionCount() == 1,
                "unavailable target stays saved and cannot route");
        first.reconcileLinks();
        check(
                first.getConnectionCount() == 1 && level.hasChunk(far.getX() >> 4, far.getZ() >> 4) == loadedBefore,
                "resolution and reconciliation never force-load target chunks");
    }

    private void purchasesAndLoot() {
        BlockPos pos = reset();
        var relay = relay(pos);
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "RelayDev"));
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5);
        player.getInventory().clearContent();
        player.setGameMode(GameType.SURVIVAL);
        var menu = new RelayMenu(97, player.getInventory(), relay);
        player.containerMenu = menu;
        check(
                menu.priceCount() == RelayConfig.cost(1).size() && !menu.affordable(),
                "survival menu shows complete normal price before purchase");
        var price = RelayConfig.cost(1);
        for (int i = 0; i < price.size() - 1; i++) {
            player.getInventory().setItem(i, price.get(i).copy());
        }
        check(
                !menu.clickMenuButton(player, 100)
                        && relay.getUpgradeLevel() == 0
                        && player.getInventory().getItem(0).getCount() == price.getFirst().getCount(),
                "missing last material rolls back all earlier extractions and level");
        player.getInventory().setItem(price.size() - 1, price.getLast().copy());
        check(
                menu.clickMenuButton(player, 100) && relay.getUpgradeLevel() == 1 && player.getInventory().isEmpty(),
                "survival purchase atomically pays every material and credits only this relay");
        check(
                !menu.clickMenuButton(player, 100) && relay.getUpgradeLevel() == 1,
                "replayed old-level purchase is rejected");
        player.setGameMode(GameType.CREATIVE);
        for (int stage = 2; stage <= 3; stage++) {
            for (int i = 0; i < 20; i++) {
                menu.broadcastChanges();
            }
            var costs = RelayConfig.cost(stage);
            check(
                    menu.priceCount() == costs.size() && menu.affordable(),
                    "creative keeps the configured price visible for stage " + stage);
            check(
                    menu.clickMenuButton(player, 100 + relay.getUpgradeLevel()) && player.getInventory().isEmpty(),
                    "creative credits stage without resources " + stage);
        }
        check(
                relay.getLinkCapacity() == 8
                        && RelayConfig.cost(3).stream()
                                .anyMatch(
                                        stack ->
                                                stack.is(
                                                        io.github.c_like_900.simpleresourcenetwork.antimatter
                                                                .AntimatterFeature.ANTIMATTER
                                                                .get())),
                "advanced relay stage includes antimatter and opens eight connections");
        var snapshot = relay.saveWithoutMetadata(level.registryAccess());
        check(load(snapshot).getUpgradeLevel() == 3, "saved block data retains development");
        AABB area = new AABB(pos).inflate(2);
        for (var old : level.getEntitiesOfClass(ItemEntity.class, area)) {
            old.discard();
        }
        player.setGameMode(GameType.SURVIVAL);
        level.destroyBlock(pos, true, player);
        var drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(
                drops.size() == 1 && drops.getFirst().getItem().getOrDefault(RelayFeature.LEVEL.get(), 0) == 3,
                "actual loot copies the relay level component on pickup");
        var placed = relay(pos);
        placed.applyComponentsFromItemStack(drops.getFirst().getItem());
        check(
                placed.getLinkCapacity() == 8 && placed.getConnectionCount() == 0,
                "reinstalled relay retains upgrades without restoring obsolete world links");
        player.containerMenu = player.inventoryMenu;
        check(!menu.clickMenuButton(player, 103), "old menu has no authority after closing and breaking its block");
    }
}
