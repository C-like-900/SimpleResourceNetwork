package io.github.c_like_900.simpleresourcenetwork.terminal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Missing components are old fully featured terminals. New production paths explicitly stamp FRESH. */
public record TerminalData(
        int crafting,
        int patterns,
        int jobs,
        int quantum,
        int revision,
        boolean quantumEnabled,
        List<QuantumRule> rules) {
    public static final int MAX_RULES = 9;
    public static final TerminalData FRESH = new TerminalData(0, 0, 0, 0, 0, false, List.of());
    public static final TerminalData LEGACY = new TerminalData(1, 1, 1, 0, 0, false, List.of());

    private record Saved(
            int crafting,
            int patterns,
            int jobs,
            int quantum,
            int revision,
            boolean quantumEnabled,
            List<QuantumRule> rules) {}

    private static final Codec<Saved> SAVED_CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.intRange(0, 1).fieldOf("crafting").forGetter(Saved::crafting),
                                            Codec.intRange(0, 1).fieldOf("patterns").forGetter(Saved::patterns),
                                            Codec.intRange(0, 1).fieldOf("jobs").forGetter(Saved::jobs),
                                            Codec.intRange(0, 3).fieldOf("quantum").forGetter(Saved::quantum),
                                            Codec.intRange(0, Integer.MAX_VALUE)
                                                    .optionalFieldOf("revision", 0)
                                                    .forGetter(Saved::revision),
                                            Codec.BOOL
                                                    .optionalFieldOf("quantum_enabled", false)
                                                    .forGetter(Saved::quantumEnabled),
                                            QuantumRule.CODEC
                                                    .listOf(0, MAX_RULES)
                                                    .optionalFieldOf("rules", List.of())
                                                    .forGetter(Saved::rules))
                                    .apply(instance, Saved::new));
    public static final Codec<TerminalData> CODEC =
            SAVED_CODEC.flatXmap(
                    saved -> {
                        try {
                            return DataResult.success(
                                    new TerminalData(
                                            saved.crafting(),
                                            saved.patterns(),
                                            saved.jobs(),
                                            saved.quantum(),
                                            saved.revision(),
                                            saved.quantumEnabled(),
                                            saved.rules()));
                        } catch (IllegalArgumentException invalid) {
                            return DataResult.error(invalid::getMessage);
                        }
                    },
                    data ->
                            DataResult.success(
                                    new Saved(
                                            data.crafting(),
                                            data.patterns(),
                                            data.jobs(),
                                            data.quantum(),
                                            data.revision(),
                                            data.quantumEnabled(),
                                            data.rules())));
    public static final StreamCodec<RegistryFriendlyByteBuf, TerminalData> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public TerminalData {
        if (crafting < 0
                || crafting > 1
                || patterns < 0
                || patterns > 1
                || jobs < 0
                || jobs > 1
                || quantum < 0
                || quantum > 3
                || revision < 0
                || rules == null
                || rules.size() > MAX_RULES) {
            throw new IllegalArgumentException("Invalid terminal development");
        }
        Set<Integer> occupied = new HashSet<>();
        for (QuantumRule rule : rules) {
            if (rule == null || !occupied.add(rule.slot())) {
                throw new IllegalArgumentException("Duplicate or missing quantum rule");
            }
        }
        rules = List.copyOf(rules);
    }

    public static TerminalData get(ItemStack stack) {
        TerminalData data = stack.get(TerminalFeature.DATA.get());
        return data == null ? LEGACY : data;
    }

    public static TerminalData fresh() {
        return FRESH;
    }

    public int level(TerminalUpgrade upgrade) {
        return switch (upgrade) {
            case CRAFTING -> crafting;
            case PATTERNS -> patterns;
            case JOBS -> jobs;
            case QUANTUM -> quantum;
        };
    }

    public boolean has(TerminalUpgrade upgrade) {
        return level(upgrade) > 0;
    }

    public boolean canCraft() {
        return crafting > 0;
    }

    public boolean canPatterns() {
        return patterns > 0;
    }

    public boolean canJobs() {
        return jobs > 0;
    }

    public int ruleCapacity() {
        return TerminalConfig.ruleCapacity(quantum);
    }

    public TerminalData withLevel(TerminalUpgrade upgrade, int level) {
        if (level < 0 || level > upgrade.maxLevel()) {
            throw new IllegalArgumentException("Invalid terminal level");
        }
        return new TerminalData(
                upgrade == TerminalUpgrade.CRAFTING ? level : crafting,
                upgrade == TerminalUpgrade.PATTERNS ? level : patterns,
                upgrade == TerminalUpgrade.JOBS ? level : jobs,
                upgrade == TerminalUpgrade.QUANTUM ? level : quantum,
                nextRevision(),
                quantumEnabled,
                rules);
    }

    public TerminalData withRules(List<QuantumRule> rules) {
        return new TerminalData(crafting, patterns, jobs, quantum, nextRevision(), quantumEnabled, rules);
    }

    public TerminalData withEnabled(boolean enabled) {
        return new TerminalData(crafting, patterns, jobs, quantum, nextRevision(), enabled, rules);
    }

    private int nextRevision() {
        return Math.incrementExact(revision);
    }
}
