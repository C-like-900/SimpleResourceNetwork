package io.github.c_like_900.srnsmoketest;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterCondenserData;
import io.github.c_like_900.simpleresourcenetwork.antimatter.AntimatterFeature;
import io.github.c_like_900.simpleresourcenetwork.block.CrafterBlock;
import io.github.c_like_900.simpleresourcenetwork.block.PatternStorageBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.WirelessTransceiverBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.entangled.EntangledFeature;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerData;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.menu.ControllerMenu;
import io.github.c_like_900.simpleresourcenetwork.network.NetworkGraph;
import io.github.c_like_900.simpleresourcenetwork.network.RelayChannel;
import io.github.c_like_900.simpleresourcenetwork.progression.ControllerData;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentAttribute;
import io.github.c_like_900.simpleresourcenetwork.progression.DevelopmentConfig;
import io.github.c_like_900.simpleresourcenetwork.relay.RelayFeature;
import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Controller-owned effects, one-time legacy relay migration and real machine resource/credit conservation. */
final class CentralMachineDevelopmentChecks {
    private final ServerLevel level;
    private int nextFixture;
    private int checks;

    private CentralMachineDevelopmentChecks(ServerLevel level) {
        this.level = level;
    }

    static int run(ServerLevel level) {
        var suite = new CentralMachineDevelopmentChecks(level);
        suite.schemaMigration();
        suite.sharedRelayDevelopment();
        suite.legacyRelayMigration();
        suite.synthesisCyclesAndIsolation();
        suite.synthesisPartialBudgetsAndReload();
        suite.condenserCreditsAndIsolation();
        suite.antimatterPassthroughAndReload();
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Central machine development: " + message);
        }
    }

    private final class Fixture {
        final BlockPos pos = new BlockPos(22_000 + nextFixture++ * 48, 140, 22_000);
        final ControllerBlockEntity controller;
        final FakePlayer player;

        Fixture() {
            for (BlockPos block : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(18, 2, 6))) {
                level.getChunkAt(block);
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(pos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
            controller = (ControllerBlockEntity) level.getBlockEntity(pos);
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getEnergyStorage().setEnergyDirectly(0);
            controller.getNetwork().setActive(true);
            player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CentralDevelopment"));
            player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
        }

        void develop(DevelopmentAttribute attribute, int target) {
            player.setGameMode(GameType.CREATIVE);
            var menu = new ControllerMenu(95, player.getInventory(), controller);
            player.containerMenu = menu;
            for (int current = controller.getDevelopmentLevel(attribute); current < target; current++) {
                check(
                        menu.clickMenuButton(player, attribute.ordinal() + ControllerMenu.UPGRADE_STRIDE * current)
                                && controller.getDevelopmentLevel(attribute) == current + 1,
                        "real controller menu purchases " + attribute + " level " + (current + 1));
            }
            player.containerMenu = player.inventoryMenu;
            player.setGameMode(GameType.SURVIVAL);
        }

        MatterSynthesizerBlockEntity synthesizer() {
            level.setBlock(pos.east(), GeneratorFeature.BLOCK.get().defaultBlockState(), 3);
            var machine = (MatterSynthesizerBlockEntity) level.getBlockEntity(pos.east());
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getNetwork().setActive(true);
            return machine;
        }

        AntimatterCondenserBlockEntity condenser() {
            level.setBlock(pos.east(), AntimatterFeature.BLOCK.get().defaultBlockState(), 3);
            var machine = (AntimatterCondenserBlockEntity) level.getBlockEntity(pos.east());
            NetworkGraph.rebuildNetwork(level, pos, controller.getNetwork());
            controller.getNetwork().setActive(true);
            return machine;
        }
    }

    private void schemaMigration() {
        var attributes = new JsonObject();
        List<Integer> expected = new ArrayList<>();
        for (int index = 0; index < 18; index++) {
            var attribute = DevelopmentAttribute.values()[index];
            int value = Math.min(index % 6, DevelopmentConfig.maxLevel(attribute));
            expected.add(value);
            attributes.addProperty(attribute.key(), value);
        }
        var filter =
                new TerminalFilter(
                        UUID.randomUUID().toString(), "Saved category", "minecraft:iron_ingot", 0, List.of());
        var old = new JsonObject();
        old.addProperty("schema", 3);
        old.add("attributes", attributes);
        old.addProperty("energy", 1234);
        old.add("filters", TerminalFilter.LIST_CODEC.encodeStart(JsonOps.INSTANCE, List.of(filter)).getOrThrow());
        var migrated = ControllerData.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
        check(
                migrated.levels().subList(0, 18).equals(expected)
                        && migrated.levels().subList(18, DevelopmentAttribute.COUNT).stream()
                                .allMatch(value -> value == 0)
                        && migrated.energy() == 1234
                        && migrated.filters().equals(List.of(filter)),
                "schema3 preserves eighteen stable attributes, energy and filters while initializing six new tracks to"
                        + " zero");
        var encoded = ControllerData.CODEC.encodeStart(JsonOps.INSTANCE, migrated).getOrThrow().getAsJsonObject();
        check(
                encoded.get("schema").getAsInt() == 12
                        && encoded.getAsJsonObject("attributes").size() == DevelopmentAttribute.COUNT
                        && !encoded.has("levels")
                        && ControllerData.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(migrated),
                "migrated controller re-encodes as the complete keyed schema12 and round-trips without loss");
        var schema11 = encoded.deepCopy();
        schema11.addProperty("schema", 11);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 47) {
                schema11.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema11).getOrThrow().equals(migrated),
                "schema11 preserves forty-seven attributes and initializes quantum deconstructor upgrades to zero");
        var schema10 = encoded.deepCopy();
        schema10.addProperty("schema", 10);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 43) {
                schema10.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema10).getOrThrow().equals(migrated),
                "schema10 preserves forty-three attributes and initializes matter projector upgrades to zero");
        var schema9 = encoded.deepCopy();
        schema9.addProperty("schema", 9);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 42) {
                schema9.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema9).getOrThrow().equals(migrated),
                "schema9 preserves forty-two attributes and initializes stock keeper upgrade to zero");
        var schema8 = encoded.deepCopy();
        schema8.addProperty("schema", 8);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 38) {
                schema8.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema8).getOrThrow().equals(migrated),
                "schema8 preserves thirty-eight attributes and initializes logistic pipe upgrades to zero");
        var schema7 = encoded.deepCopy();
        schema7.addProperty("schema", 7);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 37) {
                schema7.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema7).getOrThrow().equals(migrated),
                "schema7 preserves thirty-seven attributes and initializes crafter energy transfer to zero");
        var schema6 = encoded.deepCopy();
        schema6.addProperty("schema", 6);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 34) {
                schema6.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema6).getOrThrow().equals(migrated),
                "schema6 preserves thirty-four attributes and initializes new gas tracks to zero");
        var schema5 = encoded.deepCopy();
        schema5.addProperty("schema", 5);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 25) {
                schema5.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema5).getOrThrow().equals(migrated),
                "schema5 preserves twenty-five attributes and initializes new fluid and essence tracks to zero");
        var schema4 = schema5.deepCopy();
        schema4.addProperty("schema", 4);
        schema4.getAsJsonObject("attributes").remove(DevelopmentAttribute.GATEWAY_EFFICIENCY.key());
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, schema4).getOrThrow().equals(migrated),
                "schema4 preserves twenty-four attributes and initializes gateway, fluid and essence tracks to zero");
        var schema2 = old.deepCopy();
        schema2.addProperty("schema", 2);
        schema2.getAsJsonObject("attributes").remove(DevelopmentAttribute.STORAGE_SLOTS.key());
        schema2.getAsJsonObject("attributes").remove(DevelopmentAttribute.STORAGE_CELL_CAPACITY.key());
        var migrated2 = ControllerData.CODEC.parse(JsonOps.INSTANCE, schema2).getOrThrow();
        check(
                migrated2.levels().subList(0, 16).equals(expected.subList(0, 16))
                        && migrated2.levels().subList(16, DevelopmentAttribute.COUNT).stream()
                                .allMatch(value -> value == 0),
                "schema2 also preserves all sixteen old keys and supplies storage and machine defaults");
        var malformed = old.deepCopy();
        malformed.getAsJsonObject("attributes").remove(DevelopmentAttribute.ENERGY_CAPACITY.key());
        check(
                ControllerData.CODEC.parse(JsonOps.INSTANCE, malformed).error().isPresent(),
                "incomplete schema3 cannot silently shift or reset existing controller tracks");
    }

    private WirelessTransceiverBlockEntity relay(BlockPos pos) {
        level.setBlock(pos, ModBlocks.WIRELESS_TRANSCEIVER.get().defaultBlockState(), 3);
        return (WirelessTransceiverBlockEntity) level.getBlockEntity(pos);
    }

    private void sharedRelayDevelopment() {
        var fixture = new Fixture();
        var ordinary = relay(fixture.pos.east());
        level.setBlock(
                fixture.pos.south(),
                ModBlocks.PATTERN_STORAGE
                        .get()
                        .defaultBlockState()
                        .setValue(PatternStorageBlock.FACING, Direction.EAST),
                3);
        var orange = relay(fixture.pos.south().east());
        level.setBlock(
                fixture.pos.north(),
                EntangledFeature.STORAGE_BLOCK.get().defaultBlockState().setValue(CrafterBlock.FACING, Direction.EAST),
                3);
        var green = relay(fixture.pos.north().east());
        var orangePeer = relay(fixture.pos.south().east(10));
        var greenPeer = relay(fixture.pos.north().east(10));
        NetworkGraph.rebuildNetwork(level, fixture.pos, fixture.controller.getNetwork());
        fixture.controller.getNetwork().setActive(true);
        check(
                ordinary.getLinkCapacity() == 1
                        && orange.getLinkCapacity() == 1
                        && green.getLinkCapacity() == 1
                        && orangePeer.getLinkCapacity() == 1
                        && greenPeer.getLinkCapacity() == 1,
                "fresh bound and unbound relays begin with one connection");
        check(
                WirelessTransceiverBlockEntity.linkBidirectional(orange, orangePeer)
                        && WirelessTransceiverBlockEntity.linkBidirectional(green, greenPeer),
                "orange and green source relays link their own independent reciprocal peers");
        check(
                orange.getRelayChannel() == RelayChannel.CRAFTING
                        && orangePeer.getRelayChannel() == RelayChannel.CRAFTING
                        && green.getRelayChannel() == RelayChannel.ENTANGLED
                        && greenPeer.getRelayChannel() == RelayChannel.ENTANGLED,
                "central relay progression retains source-specific orange and green routing identities");
        var all = List.of(ordinary, orange, green, orangePeer, greenPeer);
        for (int stage = 1; stage <= DevelopmentConfig.maxLevel(DevelopmentAttribute.RELAY_CONNECTIONS); stage++) {
            fixture.develop(DevelopmentAttribute.RELAY_CONNECTIONS, stage);
            int capacity = 1 << stage;
            check(
                    all.stream()
                            .allMatch(
                                    item ->
                                            item.getLinkCapacity() == capacity
                                                    && item.getDevelopmentNetwork() == fixture.controller.getNetwork()),
                    "one controller relay purchase immediately affects every ordinary/source/reciprocal relay at stage "
                            + stage);
        }
        var isolated = new Fixture();
        var separate = relay(isolated.pos.east());
        separate.setNetwork(isolated.controller.getNetwork());
        check(
                separate.getLinkCapacity() == 1
                        && isolated.controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 0,
                "relay capacity changes never leak to another controller's network");
    }

    private void legacyRelayMigration() {
        var fixture = new Fixture();
        var legacy = relay(fixture.pos.east());
        legacy.setUpgradeLevel(3);
        legacy.setNetwork(fixture.controller.getNetwork());
        check(
                fixture.controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 3
                        && legacy.getUpgradeLevel() == 0
                        && legacy.getLinkCapacity() == 8,
                "an old paid stage migrates into controller development and consumes its per-block entitlement");
        var saved = legacy.saveWithoutMetadata(level.registryAccess());
        var dropped = new ItemStack(ModBlocks.WIRELESS_TRANSCEIVER.get());
        dropped.applyComponents(legacy.collectComponents());
        check(
                dropped.getOrDefault(RelayFeature.LEVEL.get(), 0) == 0,
                "the migrated block's item component cannot carry a reusable paid relay stage");
        var other = new Fixture();
        var copied = relay(other.pos.east());
        copied.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        copied.applyComponentsFromItemStack(dropped.copy());
        copied.setNetwork(other.controller.getNetwork());
        copied.reconcileLinks();
        check(
                copied.getUpgradeLevel() == 0
                        && copied.getLinkCapacity() == 1
                        && other.controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 0,
                "moving or copying post-migration NBT/item data cannot upgrade a second controller");
        legacy.reconcileLinks();
        check(
                fixture.controller.getDevelopmentLevel(DevelopmentAttribute.RELAY_CONNECTIONS) == 3,
                "reconciling an already consumed entitlement does not change or charge its original controller again");
    }

    private static MatterSynthesizerData trained(int energy, int progress, int output) {
        return new MatterSynthesizerData(
                new ItemStack(Items.COBBLESTONE),
                1,
                1,
                true,
                false,
                energy,
                progress,
                ItemStack.EMPTY,
                output == 0 ? ItemStack.EMPTY : new ItemStack(Items.COBBLESTONE, output));
    }

    private void ticks(MatterSynthesizerBlockEntity machine, int amount) {
        for (int tick = 0; tick < amount; tick++) {
            machine.serverTick();
        }
    }

    private void synthesisCyclesAndIsolation() {
        var fixture = new Fixture();
        var machine = fixture.synthesizer();
        machine.restoreData(trained(1000, 0, 0));
        check(
                machine.getCycleTicks() == 20 && machine.getEnergyPerItem() == 256,
                "base synthesis uses twenty ticks and 256 FE per item");
        ticks(machine, 19);
        check(
                machine.getInventory().getItem(MatterSynthesizerBlockEntity.OUTPUT_SLOT).isEmpty()
                        && machine.getEnergy() == 1000,
                "base machine cannot produce early or charge energy before its twentieth tick");
        machine.serverTick();
        check(
                machine.getInventory().getItem(MatterSynthesizerBlockEntity.OUTPUT_SLOT).getCount() == 1
                        && machine.getEnergy() == 744,
                "twentieth base tick creates exactly one item and spends 256 FE");
        fixture.develop(DevelopmentAttribute.SYNTHESIS_SPEED, 2);
        fixture.develop(DevelopmentAttribute.SYNTHESIS_BATCH, 2);
        fixture.develop(DevelopmentAttribute.SYNTHESIS_EFFICIENCY, 2);
        machine.restoreData(trained(2000, 0, 0));
        check(
                machine.getCycleTicks() == 12 && machine.getEnergyPerItem() == 204,
                "controller level 2 changes the actual cycle to 12 ticks and discounted integer cost to 204 FE");
        ticks(machine, 11);
        check(
                machine.getInventory().getItem(1).isEmpty(),
                "upgraded synthesis still respects its exact cycle boundary");
        machine.serverTick();
        check(
                machine.getInventory().getItem(1).getCount() == 4
                        && machine.getEnergy() == 1184
                        && fixture.controller.getEnergyStorage().getEnergyStored() == 0,
                "level 2 batch produces four actual items for 816 local FE without inventing network energy");
        var isolated = new Fixture();
        var other = isolated.synthesizer();
        other.restoreData(trained(1000, 0, 0));
        ticks(other, 20);
        check(
                other.getCycleTicks() == 20
                        && other.getEnergyPerItem() == 256
                        && other.getInventory().getItem(1).getCount() == 1
                        && other.getEnergy() == 744,
                "another controller's synthesizer retains base timing, output and energy consumption");
    }

    private MatterSynthesizerBlockEntity reload(MatterSynthesizerBlockEntity machine) {
        var saved = machine.saveCustomOnly(level.registryAccess());
        var restored = new MatterSynthesizerBlockEntity(machine.getBlockPos(), machine.getBlockState());
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        level.setBlockEntity(restored);
        restored.setNetwork(machine.getNetwork());
        return restored;
    }

    private void synthesisPartialBudgetsAndReload() {
        var fixture = new Fixture();
        var machine = fixture.synthesizer();
        fixture.develop(DevelopmentAttribute.SYNTHESIS_SPEED, 2);
        fixture.develop(DevelopmentAttribute.SYNTHESIS_BATCH, 2);
        fixture.develop(DevelopmentAttribute.SYNTHESIS_EFFICIENCY, 2);
        machine.restoreData(trained(410, 11, 0));
        machine.serverTick();
        check(
                machine.getInventory().getItem(1).getCount() == 2 && machine.getEnergy() == 2,
                "a four-item batch with 410 FE produces only two items and leaves the exact 2 FE remainder");
        ticks(machine, 24);
        check(
                machine.getInventory().getItem(1).getCount() == 2 && machine.getEnergy() == 2,
                "an energy-starved synthesizer cannot finish unpaid items on later ticks");
        machine.restoreData(trained(2000, 6, 0));
        machine = reload(machine);
        check(
                machine.getProgressTicks() == 6
                        && machine.getEnergy() == 2000
                        && machine.getContributed() == 1
                        && machine.getRequired() == 1
                        && machine.isUnlocked(),
                "loading a replacement synthesizer before attaching its level preserves research, FE and half-cycle"
                        + " progress");
        ticks(machine, 5);
        check(
                machine.getInventory().getItem(1).isEmpty(),
                "restored half-cycle cannot produce before its sixth remaining tick");
        machine.serverTick();
        check(
                machine.getInventory().getItem(1).getCount() == 4 && machine.getEnergy() == 1184,
                "restored cycle produces one exact upgraded batch and charges once");
        fixture.develop(
                DevelopmentAttribute.SYNTHESIS_BATCH, DevelopmentConfig.maxLevel(DevelopmentAttribute.SYNTHESIS_BATCH));
        fixture.develop(
                DevelopmentAttribute.SYNTHESIS_EFFICIENCY,
                DevelopmentConfig.maxLevel(DevelopmentAttribute.SYNTHESIS_EFFICIENCY));
        machine.restoreData(trained(1000, 11, 62));
        machine.serverTick();
        check(
                machine.getInventory().getItem(1).getCount() == 64 && machine.getEnergy() == 744,
                "maximum batch clamps to two output spaces and pays exactly two 128 FE items");
    }

    private static AntimatterCondenserData condenserState(
            long progress, long required, ItemStack output, ItemStack first, ItemStack second, ItemStack third) {
        return new AntimatterCondenserData(List.of(first, second, third), output, progress, required, false);
    }

    private static ItemStack antimatter(int count) {
        return new ItemStack(AntimatterFeature.ANTIMATTER.get(), count);
    }

    private void condenserCreditsAndIsolation() {
        var fixture = new Fixture();
        var machine = fixture.condenser();
        machine.restoreData(
                condenserState(
                        3, 4096, ItemStack.EMPTY, new ItemStack(Items.DIRT, 64), ItemStack.EMPTY, ItemStack.EMPTY));
        check(
                machine.getNetwork() == fixture.controller.getNetwork()
                        && machine.getItemsPerTick() == 16
                        && machine.getCreditPerItem() == 1,
                "condenser joins the real network at base sixteen items/tick and one credit/item");
        machine.serverTick();
        check(
                machine.getInventory().getItem(0).getCount() == 48 && machine.getProgress() == 19,
                "base condenser destroys exactly sixteen input items and adds sixteen credits");
        fixture.develop(DevelopmentAttribute.CONDENSER_SPEED, 2);
        fixture.develop(DevelopmentAttribute.CONDENSER_YIELD, 3);
        machine.restoreData(
                condenserState(
                        7, 100, ItemStack.EMPTY, new ItemStack(Items.DIRT, 30), ItemStack.EMPTY, ItemStack.EMPTY));
        machine.serverTick();
        check(
                machine.getItemsPerTick() == 64
                        && machine.getCreditPerItem() == 4
                        && machine.getInventory().getItem(0).isEmpty()
                        && machine.getInventory().getItem(3).getCount() == 1
                        && machine.getProgress() == 27
                        && fixture.controller.getEnergyStorage().getEnergyStored() == 0,
                "thirty upgraded inputs plus seven saved credits equal one hundred-credit output plus 27 credits"
                        + " without FE");
        var isolated = new Fixture();
        var other = isolated.condenser();
        other.restoreData(
                condenserState(
                        0, 100, ItemStack.EMPTY, new ItemStack(Items.DIRT, 30), ItemStack.EMPTY, ItemStack.EMPTY));
        other.serverTick();
        check(
                other.getInventory().getItem(0).getCount() == 14
                        && other.getProgress() == 16
                        && other.getInventory().getItem(3).isEmpty()
                        && other.getCreditPerItem() == 1,
                "condenser yield and throughput never leak to an unrelated controller network");
        fixture.develop(
                DevelopmentAttribute.CONDENSER_SPEED, DevelopmentConfig.maxLevel(DevelopmentAttribute.CONDENSER_SPEED));
        fixture.develop(
                DevelopmentAttribute.CONDENSER_YIELD, DevelopmentConfig.maxLevel(DevelopmentAttribute.CONDENSER_YIELD));
        machine.restoreData(
                condenserState(9, 10, antimatter(63), new ItemStack(Items.DIRT, 64), ItemStack.EMPTY, ItemStack.EMPTY));
        machine.serverTick();
        check(
                machine.getInventory().getItem(0).getCount() == 63
                        && machine.getInventory().getItem(3).getCount() == 64
                        && machine.getProgress() == 7,
                "almost-full output consumes one eight-credit input and saves seven credits without destroying the"
                        + " remaining 63 items");
        machine.serverTick();
        check(
                machine.getInventory().getItem(0).getCount() == 63 && machine.getProgress() == 7,
                "a full upgraded output permits no additional destruction or credit overflow");
        machine.setNetwork(null);
        machine.restoreData(
                condenserState(
                        13, 100, ItemStack.EMPTY, new ItemStack(Items.DIRT, 7), ItemStack.EMPTY, ItemStack.EMPTY));
        machine.serverTick();
        check(
                machine.getCreditPerItem() == 1 && machine.getItemsPerTick() == 16 && machine.getProgress() == 20,
                "disconnecting restores base future credit rates while preserving the existing saved credit amount");
    }

    private AntimatterCondenserBlockEntity reload(AntimatterCondenserBlockEntity machine) {
        var saved = machine.saveCustomOnly(level.registryAccess());
        var restored = new AntimatterCondenserBlockEntity(machine.getBlockPos(), machine.getBlockState());
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        level.setBlockEntity(restored);
        restored.setNetwork(machine.getNetwork());
        return restored;
    }

    private void antimatterPassthroughAndReload() {
        var fixture = new Fixture();
        var machine = fixture.condenser();
        fixture.develop(DevelopmentAttribute.CONDENSER_YIELD, 3);
        ItemStack named = antimatter(5);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Preserve antimatter components"));
        machine.restoreData(
                condenserState(17, 100, ItemStack.EMPTY, named, new ItemStack(Items.DIRT, 9), ItemStack.EMPTY));
        machine.serverTick();
        check(
                ItemStack.matches(machine.getInventory().getItem(3), named)
                        && machine.getInventory().getItem(0).isEmpty()
                        && machine.getInventory().getItem(1).getCount() == 9
                        && machine.getProgress() == 17,
                "already-produced named antimatter passes through intact and creates no credit or mixed-component"
                        + " output");
        machine.restoreData(
                condenserState(17, 100, named.copyWithCount(62), named, new ItemStack(Items.DIRT, 9), ItemStack.EMPTY));
        machine.serverTick();
        check(
                machine.getInventory().getItem(3).getCount() == 64
                        && machine.getInventory().getItem(0).getCount() == 3
                        && ItemStack.isSameItemSameComponents(machine.getInventory().getItem(3), named)
                        && machine.getProgress() == 17
                        && machine.getInventory().getItem(1).getCount() == 9,
                "partial passthrough fills only two free output spaces and retains three real antimatter items and all"
                        + " raw input");
        machine = reload(machine);
        check(
                machine.getProgress() == 17
                        && machine.getInventory().getItem(0).getCount() == 3
                        && ItemStack.matches(machine.getInventory().getItem(3), named.copyWithCount(64)),
                "replacement condenser save/load retains named antimatter output, blocked remainder and exact credit");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            AntimatterCondenserData.STREAM_CODEC.encode(buffer, machine.getCondenserData());
            var decoded = AntimatterCondenserData.STREAM_CODEC.decode(buffer);
            check(
                    decoded.progress() == 17
                            && ItemStack.matches(decoded.output(), named.copyWithCount(64))
                            && ItemStack.matches(decoded.inputs().getFirst(), named.copyWithCount(3))
                            && !buffer.isReadable(),
                    "network state codec also preserves passthrough item components and partial counts");
        } finally {
            buffer.release();
        }
        machine.restoreData(
                condenserState(
                        99, 100, ItemStack.EMPTY, new ItemStack(Items.DIRT, 7), ItemStack.EMPTY, ItemStack.EMPTY));
        machine = reload(machine);
        machine.serverTick();
        check(
                machine.getInventory().getItem(0).isEmpty()
                        && machine.getInventory().getItem(3).getCount() == 1
                        && machine.getProgress() == 27,
                "loaded upgraded credit 99 plus seven times four produces one output and 27 remainder exactly once");
        machine.restoreData(
                condenserState(17, 100, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        try (Transaction transaction = Transaction.openRoot()) {
            machine.getItemHandler(null).insert(0, ItemResource.of(named), 5, transaction);
            machine.serverTick();
            check(
                    machine.getInventory().getItem(3).isEmpty() && machine.getProgress() == 17,
                    "passthrough cannot expose uncommitted raw antimatter during another transfer transaction");
        }
        check(
                machine.getInventory().isEmpty() && machine.getProgress() == 17,
                "aborting raw-antimatter insertion restores all items and conversion credit");
    }
}
