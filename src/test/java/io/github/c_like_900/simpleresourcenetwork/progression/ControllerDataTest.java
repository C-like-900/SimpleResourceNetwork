package io.github.c_like_900.simpleresourcenetwork.progression;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import io.github.c_like_900.simpleresourcenetwork.blockentity.CrafterEnergyMode;
import io.github.c_like_900.simpleresourcenetwork.filter.TerminalFilter;

import net.minecraft.nbt.NbtOps;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Real codec regression checks for block NBT and portable item components. */
public final class ControllerDataTest {
    private static int assertions;

    public static void main(String[] args) {
        legacyMigration();
        codecRoundTrips();
        rejectsMalformedSchemas();
        snapshotsAreImmutable();
        independentAttributes();
        independentEffects();
        energyAccounting();
        crafterEnergyModes();
        System.out.println("ControllerData: " + assertions + " assertions passed");
    }

    private static void legacyMigration() {
        for (int tier = 0; tier <= 5; tier++) {
            List<Integer> slots = Collections.nCopies(6, tier);
            ControllerData migratedSlots =
                    new ControllerData(ControllerData.migrateLegacyLevels(slots), List.of(), 123);
            JsonObject legacyJson = new JsonObject();
            JsonArray levels = new JsonArray();
            for (int legacyLevel : Collections.nCopies(7, tier)) {
                levels.add(legacyLevel);
            }
            legacyJson.add("levels", levels);
            legacyJson.addProperty("energy", 123);
            ControllerData migratedBranches = decode(legacyJson);
            check(migratedSlots.equals(migratedBranches), "six slot and seven branch migration agree for tier " + tier);
            check(
                    migratedBranches.level(DevelopmentAttribute.PATTERN_CAPACITY) == 2,
                    "legacy baseline 27 patterns survives tier " + tier);
            check(
                    migratedBranches.level(DevelopmentAttribute.INTERFACE_BATCH) == 4,
                    "legacy baseline 64 interface items survives tier " + tier);
            check(
                    migratedBranches.level(DevelopmentAttribute.ENERGY_EFFICIENCY) == 0
                            && migratedBranches.level(DevelopmentAttribute.DRAWER_EFFICIENCY) == 0,
                    "new efficiencies are not awarded by migration");
            check(roundTrip(migratedBranches).equals(migratedBranches), "legacy migration persists exactly once");
        }
        ControllerData mixed =
                new ControllerData(ControllerData.migrateLegacyLevels(List.of(5, 1, 2, 3, 4, 5)), List.of(), 0);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            int expected =
                    switch (attribute) {
                        case ENERGY_EFFICIENCY,
                                DRAWER_EFFICIENCY,
                                STORAGE_SLOTS,
                                STORAGE_CELL_CAPACITY,
                                RELAY_CONNECTIONS,
                                SYNTHESIS_SPEED,
                                SYNTHESIS_BATCH,
                                SYNTHESIS_EFFICIENCY,
                                CONDENSER_SPEED,
                                CONDENSER_YIELD,
                                GATEWAY_EFFICIENCY,
                                ENERGY_CELL_CAPACITY,
                                ENERGY_CELL_TRANSFER,
                                FLUID_DRAWER_CAPACITY,
                                FLUID_VAULT_SLOTS,
                                FLUID_VAULT_CELL_CAPACITY,
                                XP_STORAGE_CAPACITY,
                                SOURCE_STORAGE_CAPACITY,
                                SOUL_STORAGE_CAPACITY,
                                ESSENCE_COLLECT_RADIUS,
                                GAS_DRAWER_CAPACITY,
                                GAS_VAULT_SLOTS,
                                GAS_VAULT_CELL_CAPACITY,
                                CRAFTER_ENERGY_TRANSFER,
                                PIPE_SPEED,
                                PIPE_THROUGHPUT,
                                PIPE_PULL_MODE,
                                PIPE_SMART_LOGISTICS,
                                STOCK_KEEPER,
                                PROJECTOR_SPEED,
                                PROJECTOR_RANGE,
                                PROJECTOR_TILING,
                                PROJECTOR_SMART_BUILD,
                                DECONSTRUCTOR_EFFICIENCY,
                                DECONSTRUCTOR_SPEED,
                                DECONSTRUCTOR_XP ->
                                0;
                        case PATTERN_CAPACITY -> 2;
                        case INTERFACE_BATCH -> 4;
                        default -> List.of(5, 5, 1, 2, 3, 4, 5).get(attribute.branch().ordinal());
                    };
            check(
                    mixed.level(attribute) == expected,
                    "mixed legacy tiers map only to their own attributes: " + attribute);
        }
        check(
                ControllerData.migrateLegacyLevels(List.of(-1, 8, -10, 5, 100, 0))
                        .equals(ControllerData.migrateBranchLevels(List.of(0, 0, 5, 0, 5, 5, 0))),
                "invalid historic slot values are bounded");
        expectIllegal(() -> ControllerData.migrateLegacyLevels(List.of(1, 2)), "wrong slot count rejected");
        check(
                !decode(legacy(Collections.nCopies(7, 0))).equals(ControllerData.EMPTY),
                "old zero-level controller retains baseline capabilities unlike fresh controller");
    }

    private static void codecRoundTrips() {
        List<Integer> levels = new ArrayList<>();
        for (int i = 0; i < DevelopmentAttribute.COUNT; i++) {
            levels.add(i % 6);
        }
        ControllerData source = new ControllerData(levels, List.of(sampleFilter()), 1_050_000);
        check(roundTrip(source).equals(source), "keyed schema round-trips levels, filters and energy");
        var nbt = ControllerData.CODEC.encodeStart(NbtOps.INSTANCE, source).getOrThrow();
        check(
                ControllerData.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow().equals(source),
                "actual block NBT codec retains all fields");
        JsonObject encoded = encode(source);
        check(
                encoded.get("schema").getAsInt() == 12 && !encoded.has("levels"),
                "new saves exclusively use keyed schema 12");
        check(encoded.getAsJsonObject("attributes").size() == 50, "all fifty attributes are persisted");
        // Key order is deliberately reversed: decoding must never depend on map iteration order.
        JsonObject reversed = new JsonObject();
        List<DevelopmentAttribute> attributes = new ArrayList<>(List.of(DevelopmentAttribute.values()));
        Collections.reverse(attributes);
        for (DevelopmentAttribute attribute : attributes) {
            reversed.addProperty(attribute.key(), source.level(attribute));
        }
        encoded.add("attributes", reversed);
        check(decode(encoded).equals(source), "stable keys remain independent of field order");
        check(decode(legacy(levels)).levels().equals(levels), "current positional attribute list remains readable");
        JsonObject oldWithFilter = encode(source);
        oldWithFilter.remove("schema");
        oldWithFilter.remove("attributes");
        oldWithFilter.add("levels", legacy(List.of(5, 4, 3, 2, 1, 4, 5)).get("levels"));
        ControllerData migrated = decode(oldWithFilter);
        check(
                migrated.filters().equals(source.filters()) && migrated.energy() == source.energy(),
                "old seven-level codec retains filters and energy");
        List<Integer> legacyAttributes = List.of(5, 4, 3, 2, 1, 0, 1, 2, 3, 4, 2, 3, 4, 5, 4, 3);
        ControllerData positional = decode(legacy(legacyAttributes));
        check(
                positional.levels().subList(0, 16).equals(legacyAttributes),
                "legacy sixteen ordinals retain every level");
        check(
                positional.level(DevelopmentAttribute.STORAGE_SLOTS) == 0
                        && positional.level(DevelopmentAttribute.STORAGE_CELL_CAPACITY) == 0,
                "positional migration never grants new storage levels");
        JsonObject schemaTwo = encode(positional);
        schemaTwo.addProperty("schema", 2);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 16) {
                schemaTwo.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(decode(schemaTwo).equals(positional), "schema two keyed data migrates sixteen exact keys");
        JsonObject schemaThree = encode(positional);
        schemaThree.addProperty("schema", 3);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 18) {
                schemaThree.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaThree).equals(positional),
                "schema three preserves old18 attributes and grants no new upgrades");
        JsonObject schemaFour = encode(positional);
        schemaFour.addProperty("schema", 4);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 24) {
                schemaFour.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaFour).equals(positional),
                "schema four preserves old 24 attributes and grants no new upgrades");
        JsonObject schemaFive = encode(positional);
        schemaFive.addProperty("schema", 5);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 25) {
                schemaFive.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaFive).equals(positional),
                "schema five preserves old 25 attributes and grants no new fluid or essence upgrades");
        JsonObject schemaSix = encode(positional);
        schemaSix.addProperty("schema", 6);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 34) {
                schemaSix.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaSix).equals(positional),
                "schema six preserves old 34 attributes and grants no new gas upgrades");
        JsonObject schemaSeven = encode(positional);
        schemaSeven.addProperty("schema", 7);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 37) {
                schemaSeven.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaSeven).equals(positional),
                "schema seven preserves old 37 attributes and grants no crafter energy transfer upgrade");
        JsonObject schemaEight = encode(positional);
        schemaEight.addProperty("schema", 8);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 38) {
                schemaEight.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaEight).equals(positional),
                "schema eight preserves old 38 attributes and grants no logistic pipe upgrades");
        JsonObject schemaNine = encode(positional);
        schemaNine.addProperty("schema", 9);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 42) {
                schemaNine.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaNine).equals(positional),
                "schema nine preserves old 42 attributes and grants no stock keeper upgrade");
        JsonObject schemaTen = encode(positional);
        schemaTen.addProperty("schema", 10);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 43) {
                schemaTen.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaTen).equals(positional),
                "schema ten preserves old 43 attributes and grants no matter projector upgrades");
        JsonObject schemaEleven = encode(positional);
        schemaEleven.addProperty("schema", 11);
        for (DevelopmentAttribute attribute : DevelopmentAttribute.values()) {
            if (attribute.ordinal() >= 47) {
                schemaEleven.getAsJsonObject("attributes").remove(attribute.key());
            }
        }
        check(
                decode(schemaEleven).equals(positional),
                "schema eleven preserves old 47 attributes and grants no quantum deconstructor upgrades");
        schemaTwo.getAsJsonObject("attributes").remove("wireless_efficiency");
        schemaTwo.getAsJsonObject("attributes").addProperty("unknown_storage", 5);
        rejects(schemaTwo, "schema two unknown keys cannot replace a known legacy key");
        check(
                decode(legacy(Collections.nCopies(6, 3)))
                        .equals(
                                new ControllerData(
                                        ControllerData.migrateLegacyLevels(Collections.nCopies(6, 3)), List.of(), 0)),
                "six-slot positional saves preserve the legacy capability baseline");
        ControllerData maximumLevels =
                new ControllerData(Collections.nCopies(DevelopmentAttribute.COUNT, 5), List.of(), Integer.MAX_VALUE);
        check(
                roundTrip(maximumLevels).equals(maximumLevels),
                "levels above default purchase maxima are never downgraded");
        check(
                roundTrip(ControllerData.EMPTY).equals(ControllerData.EMPTY),
                "fresh zero attributes remain fresh after reload");
    }

    private static void rejectsMalformedSchemas() {
        JsonObject invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.getAsJsonObject("attributes").addProperty("energy_capacity", -1);
        rejects(invalidSchema, "negative level rejected");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.getAsJsonObject("attributes").addProperty("import_speed", 6);
        rejects(invalidSchema, "over-limit level rejected");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.getAsJsonObject("attributes").remove("link_range");
        rejects(invalidSchema, "missing key rejected");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.getAsJsonObject("attributes").addProperty("unknown", 1);
        rejects(invalidSchema, "unknown key rejected");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.addProperty("schema", 13);
        rejects(invalidSchema, "future schema rejected instead of losing levels");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.addProperty("energy", -1);
        rejects(invalidSchema, "negative energy rejected");
        invalidSchema = encode(ControllerData.EMPTY);
        invalidSchema.add("levels", legacy(Collections.nCopies(7, 5)).get("levels"));
        rejects(invalidSchema, "ambiguous dual schema rejected");
        for (int size : List.of(0, 5, 8, 15, 17, 19)) {
            rejects(legacy(Collections.nCopies(size, 0)), "unexpected list size rejected " + size);
        }
        rejects(new JsonObject(), "missing progress rejected");
        expectIllegal(
                () -> new ControllerData(Collections.nCopies(7, 0), List.of(), 0),
                "constructor requires normalized attributes");
        expectIllegal(
                () -> new ControllerData(Collections.nCopies(DevelopmentAttribute.COUNT, 6), List.of(), 0),
                "constructor rejects excessive levels");
        ControllerData duplicated =
                new ControllerData(
                        Collections.nCopies(DevelopmentAttribute.COUNT, 0), List.of(sampleFilter(), sampleFilter()), 0);
        check(
                ControllerData.CODEC.encodeStart(JsonOps.INSTANCE, duplicated).error().isPresent(),
                "duplicate filter identifiers rejected");
        invalidSchema =
                encode(
                        new ControllerData(
                                Collections.nCopies(DevelopmentAttribute.COUNT, 0), List.of(sampleFilter()), 0));
        invalidSchema.getAsJsonArray("filters").get(0).getAsJsonObject().addProperty("name", "bad\nname");
        rejects(invalidSchema, "malformed filter names rejected");
    }

    private static void snapshotsAreImmutable() {
        List<Integer> levels = new ArrayList<>(Collections.nCopies(DevelopmentAttribute.COUNT, 0));
        List<TerminalFilter> filters = new ArrayList<>(List.of(sampleFilter()));
        ControllerData data = new ControllerData(levels, filters, 0);
        levels.set(0, 5);
        filters.clear();
        check(data.levels().get(0) == 0 && data.filters().size() == 1, "caller changes cannot mutate data");
        try {
            data.levels().set(0, 5);
            throw new AssertionError("mutable levels");
        } catch (UnsupportedOperationException expected) {
            assertions++;
        }
    }

    private static void independentAttributes() {
        check(
                DevelopmentBranch.COUNT == 15 && DevelopmentAttribute.values().length == 50,
                "fifteen families contain fifty independent attributes");
        check(
                Arrays.stream(DevelopmentAttribute.values()).map(DevelopmentAttribute::key).distinct().count() == 50,
                "stable attribute keys are unique");
        for (DevelopmentAttribute changed : DevelopmentAttribute.values()) {
            List<Integer> levels = new ArrayList<>(ControllerData.EMPTY.levels());
            levels.set(changed.ordinal(), 1);
            ControllerData data = roundTrip(new ControllerData(levels, List.of(), 0));
            for (DevelopmentAttribute other : DevelopmentAttribute.values()) {
                check(data.level(other) == (other == changed ? 1 : 0), "independent level " + changed + " / " + other);
            }
        }
        check(
                DevelopmentAttribute.IMPORT_SPEED.effectTable().equals("transferInterval"),
                "speed retains old configurable effect table");
        check(
                DevelopmentAttribute.IMPORT_BATCH.effectTable().equals("transferBatch"),
                "batch retains separate configurable effect table");
        check(
                DevelopmentAttribute.PATTERN_CAPACITY.defaultMaximum() == 2
                        && DevelopmentAttribute.INTERFACE_BATCH.defaultMaximum() == 4,
                "finite capacity steps have meaningful default maxima");
    }

    private static void energyAccounting() {
        check(DevelopmentEnergy.nodeDrain(10, 4, 0) == 20, "baseline remains two FE per functional node");
        check(DevelopmentEnergy.nodeDrain(10, 4, 0.75) == 14, "drawer discount affects only drawer upkeep");
        check(DevelopmentEnergy.nodeDrain(10, 0, 0.75) == 20, "drawer discount cannot reduce other node upkeep");
        check(DevelopmentEnergy.nodeDrain(11, 10, 0.15) == 19, "small fractional savings accumulate across drawers");
        check(
                DevelopmentEnergy.finalDrain(DevelopmentEnergy.nodeDrain(11, 10, 0.15), 0.25) == 14,
                "global discount applies after aggregate drawer discount");
        check(DevelopmentEnergy.finalDrain(0, 0.25) == 1, "total drain has one FE floor");
        check(DevelopmentEnergy.finalDrain(100, 0.25) == 75, "global efficiency reduces all costs");
    }

    private static void independentEffects() {
        for (DevelopmentAttribute changed : DevelopmentAttribute.values()) {
            List<Integer> levels = new ArrayList<>(ControllerData.EMPTY.levels());
            levels.set(changed.ordinal(), DevelopmentConfig.maxLevel(changed));
            ControllerData data = new ControllerData(levels, List.of(), 0);
            for (DevelopmentAttribute other : DevelopmentAttribute.values()) {
                if (other != changed) {
                    check(
                            DevelopmentConfig.effect(other, data.level(other)) == DevelopmentConfig.effect(other, 0),
                            "changing " + changed + " leaves actual effect of " + other + " unchanged");
                }
            }
        }
        check(
                DevelopmentAttribute.STORAGE_SLOTS.defaultMaximum() == 3
                        && DevelopmentAttribute.FLUID_VAULT_SLOTS.defaultMaximum() == 3
                        && DevelopmentAttribute.GAS_VAULT_SLOTS.defaultMaximum() == 3
                        && DevelopmentAttribute.ESSENCE_COLLECT_RADIUS.defaultMaximum() == 2
                        && DevelopmentAttribute.PROJECTOR_TILING.defaultMaximum() == 3
                        && DevelopmentAttribute.PROJECTOR_RANGE.defaultMaximum() == 4
                        && DevelopmentAttribute.PROJECTOR_SMART_BUILD.defaultMaximum() == 1
                        && DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY.defaultMaximum() == 4
                        && DevelopmentAttribute.DECONSTRUCTOR_SPEED.defaultMaximum() == 4
                        && DevelopmentAttribute.DECONSTRUCTOR_XP.defaultMaximum() == 1,
                "storage slots, fluid/gas vault slots, xp magnet, projector, and deconstructor tracks have expected"
                        + " purchase steps");
        check(
                DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY, 0) == 25
                        && DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_EFFICIENCY, 4) == 50
                        && DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_SPEED, 0) == 80
                        && DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_SPEED, 4) == 8
                        && DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_XP, 0) == 0
                        && DevelopmentConfig.effect(DevelopmentAttribute.DECONSTRUCTOR_XP, 1) == 1,
                "deconstructor upgrades scale КПД 25%->50%, cycle 80t->8t, and unlock XP extraction");
        check(
                DevelopmentConfig.effect(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, 0) == 3
                        && DevelopmentConfig.effect(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, 1) == 5
                        && DevelopmentConfig.effect(DevelopmentAttribute.ESSENCE_COLLECT_RADIUS, 2) == 7,
                "xp magnet scales cleanly from 3x3 to 5x5 to 7x7");
        int[] slotEffects = {27, 36, 45, 54, 54, 54};
        int[] cellEffects = {64, 256, 512, 1024, 2048, 4096};
        int[] fluidDrawerBuckets = {32, 128, 512, 2_048, 8_192, 32_768};
        int[] fluidVaultCellBuckets = {16, 64, 256, 1_024, 4_096, 16_384};
        int[] gasDrawerBuckets = {64, 256, 1_024, 4_096, 16_384, 65_536};
        int[] gasVaultCellBuckets = {32, 128, 512, 2_048, 8_192, 32_768};
        int[] crafterEnergyRates = {0, 1_000, 4_000, 16_000, 64_000, 256_000};
        for (int level = 0; level <= 5; level++) {
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.CRAFTER_ENERGY_TRANSFER, level)
                            == crafterEnergyRates[level],
                    "crafter energy transfer rate at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.STORAGE_SLOTS, level) == slotEffects[level],
                    "bulk storage slots at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.STORAGE_CELL_CAPACITY, level) == cellEffects[level],
                    "bulk storage cell capacity at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.FLUID_VAULT_SLOTS, level) == slotEffects[level],
                    "fluid vault slots at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.FLUID_DRAWER_CAPACITY, level)
                            == fluidDrawerBuckets[level],
                    "fluid drawer bucket capacity at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.FLUID_VAULT_CELL_CAPACITY, level)
                            == fluidVaultCellBuckets[level],
                    "fluid vault cell bucket capacity at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.GAS_VAULT_SLOTS, level) == slotEffects[level],
                    "gas vault slots at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.GAS_DRAWER_CAPACITY, level)
                            == gasDrawerBuckets[level],
                    "gas drawer bucket capacity at level " + level);
            check(
                    DevelopmentConfig.effect(DevelopmentAttribute.GAS_VAULT_CELL_CAPACITY, level)
                            == gasVaultCellBuckets[level],
                    "gas vault cell bucket capacity at level " + level);
        }
        check(
                DevelopmentConfig.effect(DevelopmentAttribute.PATTERN_CAPACITY, 0) == 9
                        && DevelopmentConfig.effect(DevelopmentAttribute.PATTERN_CAPACITY, 2) == 27,
                "fresh crafter has nine slots and full capacity has twenty-seven");
        check(
                DevelopmentConfig.effect(DevelopmentAttribute.INTERFACE_BATCH, 0) == 4
                        && DevelopmentConfig.effect(DevelopmentAttribute.INTERFACE_BATCH, 4) == 64,
                "interface batch progresses from four to sixty-four");
        check(
                DevelopmentConfig.effect(DevelopmentAttribute.CRAFTING_SPEED, 5) == 1
                        && DevelopmentConfig.effect(DevelopmentAttribute.CRAFTING_BATCH, 5) == 1728,
                "existing maximum crafting effects are preserved");
    }

    private static void crafterEnergyModes() {
        check(CrafterEnergyMode.OFF.next() == CrafterEnergyMode.ALWAYS, "OFF cycles to ALWAYS");
        check(CrafterEnergyMode.ALWAYS.next() == CrafterEnergyMode.WHILE_WORKING, "ALWAYS cycles to WHILE_WORKING");
        check(CrafterEnergyMode.WHILE_WORKING.next() == CrafterEnergyMode.OFF, "WHILE_WORKING cycles back to OFF");
        check(CrafterEnergyMode.byId(-1) == CrafterEnergyMode.OFF, "invalid mode id defaults to OFF");
        check(CrafterEnergyMode.byId(99) == CrafterEnergyMode.OFF, "out-of-range mode id defaults to OFF");
        check(CrafterEnergyMode.byKey("unknown") == CrafterEnergyMode.OFF, "unknown key defaults to OFF");
        for (CrafterEnergyMode mode : CrafterEnergyMode.values()) {
            check(CrafterEnergyMode.byId(mode.id()) == mode, "mode round-trips by id: " + mode);
            check(CrafterEnergyMode.byKey(mode.key()) == mode, "mode round-trips by key: " + mode);
        }
    }

    private static TerminalFilter sampleFilter() {
        return new TerminalFilter(
                "5a093857-3324-401f-8e2b-12e6c731540b",
                "Стройматериалы",
                "minecraft:bricks",
                0,
                List.of(
                        new TerminalFilter.Rule(TerminalFilter.RuleType.TAG, "minecraft:planks", false),
                        new TerminalFilter.Rule(TerminalFilter.RuleType.ITEM, "minecraft:oak_planks", true)));
    }

    private static JsonObject legacy(List<Integer> levels) {
        JsonObject encoded = new JsonObject();
        JsonArray array = new JsonArray();
        levels.forEach(array::add);
        encoded.add("levels", array);
        return encoded;
    }

    private static JsonObject encode(ControllerData data) {
        return ControllerData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow().getAsJsonObject();
    }

    private static ControllerData decode(JsonElement json) {
        return ControllerData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static ControllerData roundTrip(ControllerData data) {
        return decode(encode(data));
    }

    private static void rejects(JsonElement json, String message) {
        check(ControllerData.CODEC.parse(JsonOps.INSTANCE, json).error().isPresent(), message);
    }

    private static void expectIllegal(Runnable action, String message) {
        try {
            action.run();
            throw new AssertionError(message);
        } catch (IllegalArgumentException expected) {
            assertions++;
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
