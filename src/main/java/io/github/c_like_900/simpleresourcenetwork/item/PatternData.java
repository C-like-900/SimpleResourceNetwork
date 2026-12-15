package io.github.c_like_900.simpleresourcenetwork.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Recipe samples and their ordered processing actions. Ghost amounts are independent of stack limits. Processing
 * patterns may also specify fluid and gas/chemical inputs and outputs in millibuckets (mB).
 */
public record PatternData(
        List<ItemStack> inputs,
        List<ItemStack> outputs,
        boolean isProcessing,
        List<PatternStep> steps,
        List<PatternResourceEntry> resourceInputs,
        List<PatternResourceEntry> resourceOutputs) {
    public static final int MAX_INPUTS = 81;
    public static final int MAX_OUTPUTS = 27;
    public static final int MAX_AMOUNT = 9999;
    public static final int MAX_RESOURCE_INPUTS = 18;
    public static final int MAX_RESOURCE_OUTPUTS = 9;
    public static final PatternData EMPTY = new PatternData(List.of(), List.of(), false);

    // Same on-disk shape as ItemStack.CODEC, whose vanilla count limit (99) is too small for recipe samples.
    public static final Codec<ItemStack> GHOST_STACK_CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            Item.CODEC_WITH_BOUND_COMPONENTS
                                                    .fieldOf("id")
                                                    .forGetter(ItemStack::typeHolder),
                                            Codec.intRange(1, MAX_AMOUNT)
                                                    .optionalFieldOf("count", 1)
                                                    .forGetter(ItemStack::getCount),
                                            DataComponentPatch.CODEC
                                                    .optionalFieldOf("components", DataComponentPatch.EMPTY)
                                                    .forGetter(ItemStack::getComponentsPatch))
                                    .apply(inst, ItemStack::new));
    public static final Codec<ItemStack> OPTIONAL_GHOST_STACK_CODEC =
            ExtraCodecs.optionalEmptyMap(GHOST_STACK_CODEC)
                    .xmap(
                            stack -> stack.orElse(ItemStack.EMPTY),
                            stack -> stack.isEmpty() ? Optional.empty() : Optional.of(stack));

    public PatternData {
        if (inputs == null
                || inputs.size() > MAX_INPUTS
                || outputs == null
                || outputs.size() > MAX_OUTPUTS
                || steps == null
                || steps.size() > MAX_INPUTS
                || resourceInputs == null
                || resourceInputs.size() > MAX_RESOURCE_INPUTS
                || resourceOutputs == null
                || resourceOutputs.size() > MAX_RESOURCE_OUTPUTS) {
            throw new IllegalArgumentException(
                    "Pattern exceeds 81 inputs, 27 outputs, 81 steps, 18 fluid/gas inputs or 9 fluid/gas outputs");
        }
        inputs = copySamples(inputs, !isProcessing);
        outputs = copySamples(outputs, false);
        List<PatternStep> aligned = new ArrayList<>(inputs.size());
        for (int i = 0; i < inputs.size(); i++) {
            aligned.add(
                    isProcessing && !inputs.get(i).isEmpty() && i < steps.size()
                            ? Objects.requireNonNull(steps.get(i))
                            : PatternStep.DEFAULT);
        }
        steps = List.copyOf(aligned);
        resourceInputs = isProcessing ? copyResources(resourceInputs) : List.of();
        resourceOutputs = isProcessing ? copyResources(resourceOutputs) : List.of();
    }

    private static List<ItemStack> copySamples(List<ItemStack> samples, boolean single) {
        List<ItemStack> copies = new ArrayList<>(samples.size());
        for (ItemStack stack : samples) {
            if (stack == null || stack.isEmpty()) {
                copies.add(ItemStack.EMPTY);
            } else {
                if (stack.getCount() > MAX_AMOUNT) {
                    throw new IllegalArgumentException("Pattern amount exceeds 9999");
                }
                copies.add(single ? stack.copyWithCount(1) : stack.copy());
            }
        }
        return Collections.unmodifiableList(copies);
    }

    private static List<PatternResourceEntry> copyResources(List<PatternResourceEntry> entries) {
        List<PatternResourceEntry> copies = new ArrayList<>(entries.size());
        for (PatternResourceEntry entry : entries) {
            if (entry != null) {
                copies.add(entry);
            }
        }
        return List.copyOf(copies);
    }

    public PatternData(List<ItemStack> inputs, List<ItemStack> outputs, boolean isProcessing, List<PatternStep> steps) {
        this(inputs, outputs, isProcessing, steps, List.of(), List.of());
    }

    public PatternData(List<ItemStack> inputs, List<ItemStack> outputs, boolean isProcessing) {
        this(inputs, outputs, isProcessing, List.of(), List.of(), List.of());
    }

    public PatternData(List<ItemStack> inputs, ItemStack output, boolean isProcessing) {
        this(inputs, output != null && !output.isEmpty() ? List.of(output) : List.of(), isProcessing);
    }

    public PatternData(List<ItemStack> inputs, ItemStack output) {
        this(inputs, output, false);
    }

    public ItemStack output() {
        return outputs.isEmpty() ? ItemStack.EMPTY : outputs.getFirst();
    }

    public boolean hasItemInputs() {
        return inputs.stream().anyMatch(stack -> !stack.isEmpty());
    }

    public boolean hasItemOutputs() {
        return outputs.stream().anyMatch(stack -> !stack.isEmpty());
    }

    public boolean hasResourceInputs() {
        return isProcessing && !resourceInputs.isEmpty();
    }

    public boolean hasResourceOutputs() {
        return isProcessing && !resourceOutputs.isEmpty();
    }

    public boolean hasFluidOrGas() {
        return hasResourceInputs() || hasResourceOutputs();
    }

    public @Nullable PatternResourceEntry primaryResourceOutput() {
        return hasResourceOutputs() ? resourceOutputs.getFirst() : null;
    }

    public PatternStep step(int index) {
        return index >= 0 && index < steps.size() ? steps.get(index) : PatternStep.DEFAULT;
    }

    public boolean hasInteractions() {
        return isProcessing && steps.stream().anyMatch(step -> !step.equals(PatternStep.DEFAULT));
    }

    public boolean sameRecipe(PatternData other) {
        return other != null
                && isProcessing == other.isProcessing
                && ItemStack.listMatches(inputs, other.inputs)
                && ItemStack.listMatches(outputs, other.outputs)
                && steps.equals(other.steps)
                && resourceInputs.equals(other.resourceInputs)
                && resourceOutputs.equals(other.resourceOutputs);
    }

    // Independently decoded item components must compare by recipe values too.
    @Override
    public boolean equals(Object other) {
        return other instanceof PatternData pattern && sameRecipe(pattern);
    }

    @Override
    public int hashCode() {
        int hash = Boolean.hashCode(isProcessing);
        for (List<ItemStack> samples : List.of(inputs, outputs)) {
            int samplesHash = 1;
            for (ItemStack stack : samples) {
                samplesHash =
                        31 * samplesHash
                                + (stack.isEmpty()
                                        ? 0
                                        : 31 * ItemStack.hashItemAndComponents(stack) + stack.getCount());
            }
            hash = 31 * hash + samplesHash;
        }
        hash = 31 * hash + steps.hashCode();
        hash = 31 * hash + resourceInputs.hashCode();
        return 31 * hash + resourceOutputs.hashCode();
    }

    public static final Codec<PatternData> CODEC =
            RecordCodecBuilder.create(
                    inst ->
                            inst.group(
                                            OPTIONAL_GHOST_STACK_CODEC
                                                    .listOf(0, MAX_INPUTS)
                                                    .fieldOf("inputs")
                                                    .forGetter(PatternData::inputs),
                                            OPTIONAL_GHOST_STACK_CODEC
                                                    .listOf(0, MAX_OUTPUTS)
                                                    .optionalFieldOf("outputs")
                                                    .forGetter(p -> Optional.of(p.outputs())),
                                            OPTIONAL_GHOST_STACK_CODEC
                                                    .optionalFieldOf("output")
                                                    .forGetter(p -> Optional.empty()),
                                            Codec.BOOL
                                                    .optionalFieldOf("is_processing", false)
                                                    .forGetter(PatternData::isProcessing),
                                            PatternStep.CODEC
                                                    .listOf(0, MAX_INPUTS)
                                                    .optionalFieldOf("steps", List.of())
                                                    .forGetter(
                                                            p ->
                                                                    p.steps().stream()
                                                                                    .allMatch(
                                                                                            PatternStep.DEFAULT::equals)
                                                                            ? List.of()
                                                                            : p.steps()),
                                            PatternResourceEntry.CODEC
                                                    .listOf(0, MAX_RESOURCE_INPUTS)
                                                    .optionalFieldOf("resource_inputs", List.of())
                                                    .forGetter(PatternData::resourceInputs),
                                            PatternResourceEntry.CODEC
                                                    .listOf(0, MAX_RESOURCE_OUTPUTS)
                                                    .optionalFieldOf("resource_outputs", List.of())
                                                    .forGetter(PatternData::resourceOutputs))
                                    .apply(
                                            inst,
                                            (inputs,
                                                    outputs,
                                                    legacy,
                                                    processing,
                                                    steps,
                                                    resourceInputs,
                                                    resourceOutputs) ->
                                                    new PatternData(
                                                            inputs,
                                                            outputs.filter(list -> !list.isEmpty())
                                                                    .orElseGet(
                                                                            () ->
                                                                                    legacy.filter(
                                                                                                    stack ->
                                                                                                            !stack
                                                                                                                    .isEmpty())
                                                                                            .map(List::of)
                                                                                            .orElseGet(List::of)),
                                                            processing,
                                                            steps,
                                                            resourceInputs,
                                                            resourceOutputs)));

    public static final StreamCodec<RegistryFriendlyByteBuf, PatternData> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, data) -> {
                        writeSamples(buffer, data.inputs());
                        writeSamples(buffer, data.outputs());
                        buffer.writeBoolean(data.isProcessing());
                        boolean custom = data.steps().stream().anyMatch(step -> !step.equals(PatternStep.DEFAULT));
                        buffer.writeVarInt(custom ? data.steps().size() : 0);
                        if (custom) {
                            for (PatternStep step : data.steps()) {
                                PatternStep.STREAM_CODEC.encode(buffer, step);
                            }
                        }
                        writeResources(buffer, data.resourceInputs());
                        writeResources(buffer, data.resourceOutputs());
                    },
                    buffer -> {
                        List<ItemStack> inputs = readSamples(buffer, MAX_INPUTS);
                        List<ItemStack> outputs = readSamples(buffer, MAX_OUTPUTS);
                        boolean processing = buffer.readBoolean();
                        int size = boundedSize(buffer, MAX_INPUTS);
                        List<PatternStep> steps = new ArrayList<>(size);
                        for (int i = 0; i < size; i++) {
                            steps.add(PatternStep.STREAM_CODEC.decode(buffer));
                        }
                        List<PatternResourceEntry> resInputs =
                                buffer.readableBytes() > 0 ? readResources(buffer, MAX_RESOURCE_INPUTS) : List.of();
                        List<PatternResourceEntry> resOutputs =
                                buffer.readableBytes() > 0 ? readResources(buffer, MAX_RESOURCE_OUTPUTS) : List.of();
                        return new PatternData(inputs, outputs, processing, steps, resInputs, resOutputs);
                    });

    private static void writeResources(RegistryFriendlyByteBuf buffer, List<PatternResourceEntry> entries) {
        buffer.writeVarInt(entries.size());
        for (PatternResourceEntry entry : entries) {
            PatternResourceEntry.STREAM_CODEC.encode(buffer, entry);
        }
    }

    private static List<PatternResourceEntry> readResources(RegistryFriendlyByteBuf buffer, int maximum) {
        int size = boundedSize(buffer, maximum);
        List<PatternResourceEntry> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(PatternResourceEntry.STREAM_CODEC.decode(buffer));
        }
        return list;
    }

    public static void writeSamples(RegistryFriendlyByteBuf buffer, List<ItemStack> samples) {
        buffer.writeVarInt(samples.size());
        for (ItemStack sample : samples) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, sample);
        }
    }

    public static List<ItemStack> readSamples(RegistryFriendlyByteBuf buffer, int maximum) {
        int size = boundedSize(buffer, maximum);
        List<ItemStack> result = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            result.add(readSample(buffer));
        }
        return result;
    }

    public static ItemStack readSample(RegistryFriendlyByteBuf buffer) {
        int start = buffer.readerIndex();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_AMOUNT) {
            throw new IllegalArgumentException("Ghost amount outside 0..9999");
        }
        buffer.readerIndex(start);
        return ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
    }

    public static int boundedSize(RegistryFriendlyByteBuf buffer, int maximum) {
        int size = buffer.readVarInt();
        if (size < 0 || size > maximum) {
            throw new IllegalArgumentException("Pattern list size outside 0.." + maximum);
        }
        return size;
    }

    public boolean isValid() {
        return hasItemOutputs() || (isProcessing && hasResourceOutputs());
    }
}
