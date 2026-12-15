package io.github.c_like_900.simpleresourcenetwork.processing;

import io.github.c_like_900.simpleresourcenetwork.item.PatternData;
import io.github.c_like_900.simpleresourcenetwork.item.PatternStep;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;

/** Persistent one-cycle barrier: later inputs and new cycles cannot overtake an unfinished interaction. */
public final class ProcessingSequence {
    public interface Buffer {
        ItemStack take(ItemStack sample, int amount);

        void restore(ItemStack stack);

        default boolean deliverResources(PatternData pattern, List<ProcessingEndpoint> endpoints) {
            return true;
        }
    }

    private int index;
    private int delivered;
    private int pendingOutput;
    private boolean resourcesDelivered;
    private boolean active;
    private boolean failed;
    private long resumeAt;

    public boolean isActive() {
        return active;
    }

    public boolean awaitingOutput() {
        return active && !failed && pendingOutput > 0;
    }

    public boolean hasFailed() {
        return failed;
    }

    public void halt() {
        failed = true;
    }

    public int inputIndex() {
        return index;
    }

    public void reset() {
        index = 0;
        delivered = 0;
        pendingOutput = 0;
        resourcesDelivered = false;
        active = false;
        failed = false;
        resumeAt = 0;
    }

    private static int expectedPrimaryOutputAmount(PatternData pattern) {
        if (pattern.hasItemOutputs()) {
            return Math.max(1, pattern.output().getCount());
        }
        var res = pattern.primaryResourceOutput();
        return res != null ? (int) Math.clamp(res.amount(), 1L, Integer.MAX_VALUE) : 1;
    }

    public int remainingPrimaryOutput() {
        return awaitingOutput() ? pendingOutput : 0;
    }

    public int receive(int amount) {
        if (awaitingOutput() && amount > 0) {
            int accepted = Math.min(pendingOutput, amount);
            pendingOutput -= accepted;
            if (pendingOutput == 0) {
                long pulseEnd = resumeAt;
                reset();
                resumeAt = pulseEnd;
            }
            return accepted;
        }
        return 0;
    }

    public boolean advance(PatternData pattern, List<ProcessingEndpoint> endpoints, int transferLimit, Buffer buffer) {
        if (failed || awaitingOutput() || endpoints.isEmpty()) {
            return false;
        }
        if (endpoints.getFirst().level().getGameTime() < resumeAt) {
            return false;
        }
        active = true;
        while (index < pattern.inputs().size() && pattern.inputs().get(index).isEmpty()) {
            index++;
        }
        if (index >= pattern.inputs().size()) {
            if (!resourcesDelivered && pattern.hasResourceInputs()) {
                if (!buffer.deliverResources(pattern, endpoints)) {
                    return false;
                }
                resourcesDelivered = true;
            }
            pendingOutput = expectedPrimaryOutputAmount(pattern);
            return true;
        }
        ItemStack sample = pattern.inputs().get(index);
        PatternStep step = pattern.step(index);
        int amount =
                Math.min(
                        sample.getCount() - delivered,
                        step.mode() == PatternStep.Mode.INSERT
                                ? Math.max(1, Math.min(transferLimit, sample.getMaxStackSize()))
                                : 1);
        ItemStack offered = buffer.take(sample, amount);
        if (offered.isEmpty()) {
            return false;
        }
        ProcessingInteractions.Outcome result = null;
        ProcessingEndpoint used = null;
        for (int endpointIndex = 0; endpointIndex < Math.min(64, endpoints.size()); endpointIndex++) {
            var endpoint = endpoints.get(endpointIndex);
            int targetIndex = endpoint.orderIndex() >= 0 ? endpoint.orderIndex() : endpointIndex;
            if (step.target() >= 0 && step.target() != targetIndex) {
                continue;
            }
            if (!endpoint.level().isLoaded(endpoint.targetPos())) {
                continue;
            }
            try {
                if (step.mode() != PatternStep.Mode.INSERT
                        && step.target() < 0
                        && !ProcessingInteractions.canAcceptClick(endpoint, offered)) {
                    continue;
                }
                result =
                        step.mode() == PatternStep.Mode.INSERT
                                ? ProcessingInteractions.insert(endpoint, offered)
                                : ProcessingInteractions.click(endpoint, offered, step);
                if (result.failed() || result.delivered() > 0) {
                    used = endpoint;
                    break;
                }
            } catch (RuntimeException unavailable) {
                result = new ProcessingInteractions.Outcome(0, List.of(offered), true);
                break;
            }
        }
        if (result == null || (result.delivered() == 0 && !result.failed())) {
            buffer.restore(offered);
            return false;
        }
        for (ItemStack returned : result.returned()) {
            buffer.restore(returned);
        }
        delivered += result.delivered();
        failed = result.failed();
        if (failed) {
            return false;
        }
        if (delivered >= sample.getCount()) {
            if (!failed && step.redstoneAfter() && used != null) {
                ProcessingInteractions.pulse(used);
                if (used.level().isLoaded(used.providerPos())
                        && used.level().getBlockEntity(used.providerPos()) instanceof ProcessingEmitter emitter) {
                    // Leave a complete low tick between pulses, including when a cycle finishes synchronously.
                    resumeAt = used.level().getGameTime() + emitter.processingPulseDuration() + 1L;
                }
            }
            index++;
            delivered = 0;
            while (index < pattern.inputs().size() && pattern.inputs().get(index).isEmpty()) {
                index++;
            }
            if (index >= pattern.inputs().size()) {
                if (!resourcesDelivered && pattern.hasResourceInputs()) {
                    if (buffer.deliverResources(pattern, endpoints)) {
                        resourcesDelivered = true;
                        pendingOutput = expectedPrimaryOutputAmount(pattern);
                    }
                } else {
                    pendingOutput = expectedPrimaryOutputAmount(pattern);
                }
            }
        }
        return result.delivered() > 0;
    }

    public void save(ValueOutput output) {
        output.putInt("ProcessingInput", index);
        output.putInt("ProcessingDelivered", delivered);
        output.putInt("ProcessingPendingOutput", pendingOutput);
        output.putBoolean("ProcessingResourcesDelivered", resourcesDelivered);
        output.putBoolean("ProcessingActive", active);
        output.putBoolean("ProcessingFailed", failed);
        output.putLong("ProcessingResumeAt", resumeAt);
    }

    public void load(ValueInput input) {
        index = Math.clamp(input.getIntOr("ProcessingInput", 0), 0, 81);
        delivered = Math.clamp(input.getIntOr("ProcessingDelivered", 0), 0, 9999);
        pendingOutput = Math.max(0, input.getIntOr("ProcessingPendingOutput", 0));
        resourcesDelivered = input.getBooleanOr("ProcessingResourcesDelivered", false);
        active = input.getBooleanOr("ProcessingActive", false);
        failed = input.getBooleanOr("ProcessingFailed", false);
        resumeAt = Math.max(0, input.getLongOr("ProcessingResumeAt", 0));
    }
}
