package io.github.c_like_900.simpleresourcenetwork.network;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/** Exact-resource payment shared by the network and transaction-only self-tests. */
public final class AtomicResourcePayment {
    private static final int MAX_PAYMENT_REQUIREMENTS = 128;

    public record Requirement<T extends Resource>(T resource, int amount) {}

    /** A handler view together with the extraction policy of the node exposing it. */
    public record Source<T extends Resource>(ResourceHandler<T> handler, Predicate<T> permitsExtraction) {
        public Source {
            Objects.requireNonNull(handler);
            Objects.requireNonNull(permitsExtraction);
        }
    }

    private AtomicResourcePayment() {}

    /**
     * All requirements are extracted in a single root transaction. Simulation, a shortage, or an exception while
     * accessing a handler rolls everything back. Handler root-commit callbacks are intentionally outside the extraction
     * catch: a broken callback must never be reported as an ordinary unpaid purchase.
     */
    public static <T extends Resource> boolean consume(
            List<Requirement<T>> requirements, List<Source<T>> sources, boolean simulate) {
        if (requirements == null
                || sources == null
                || requirements.size() > MAX_PAYMENT_REQUIREMENTS
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return false;
        }
        Map<T, Integer> totals = new LinkedHashMap<>();
        try {
            for (Requirement<T> requirement : requirements) {
                if (requirement == null
                        || requirement.resource() == null
                        || requirement.resource().isEmpty()
                        || requirement.amount() <= 0) {
                    return false;
                }
                totals.merge(requirement.resource(), requirement.amount(), Math::addExact);
            }
        } catch (ArithmeticException invalidTotal) {
            return false;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            try {
                for (Map.Entry<T, Integer> requirement : totals.entrySet()) {
                    if (extract(sources, requirement.getKey(), requirement.getValue(), transaction)
                            != requirement.getValue()) {
                        return false;
                    }
                }
            } catch (RuntimeException unavailableHandler) {
                return false;
            }
            if (!simulate) {
                transaction.commit();
            }
            return true;
        }
    }

    /** Counts extractable units without committing any change; saturates at an int. */
    public static <T extends Resource> int count(List<Source<T>> sources, T resource) {
        if (sources == null
                || resource == null
                || resource.isEmpty()
                || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return 0;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                return extract(sources, resource, Integer.MAX_VALUE, transaction);
            } catch (RuntimeException unavailableHandler) {
                return 0;
            }
        }
    }

    /**
     * Counts all matching resource variants, retaining their component identity during tentative extraction. Suitable
     * for monitor totals above an int.
     */
    public static <T extends Resource> long countMatching(List<Source<T>> sources, Predicate<T> matches) {
        if (sources == null || matches == null || Transaction.getLifecycle() != Transaction.Lifecycle.NONE) {
            return 0;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            try {
                long total = 0;
                for (Source<T> source : sources) {
                    ResourceHandler<T> handler = source.handler();
                    for (int slot = 0, size = handler.size(); slot < size; slot++) {
                        T resource = handler.getResource(slot);
                        if (resource == null
                                || resource.isEmpty()
                                || !matches.test(resource)
                                || !source.permitsExtraction().test(resource)) {
                            continue;
                        }
                        // Drain this view inside the transaction: later aliases see
                        // its already-decreased backing amount, never a second copy.
                        while (resource.equals(handler.getResource(slot))) {
                            long before = handler.getAmountAsLong(slot);
                            if (before <= 0) {
                                break;
                            }
                            int requested = (int) Math.min(before, Integer.MAX_VALUE);
                            int extracted = handler.extract(slot, resource, requested, transaction);
                            if (extracted == 0) {
                                break;
                            }
                            if (extracted < 0 || extracted > requested || handler.getAmountAsLong(slot) >= before) {
                                throw new IllegalStateException(
                                        "Resource handler did not apply a valid tentative extraction");
                            }
                            total = total > Long.MAX_VALUE - extracted ? Long.MAX_VALUE : total + extracted;
                        }
                    }
                }
                return total;
            } catch (RuntimeException unavailableHandler) {
                return 0;
            }
        }
    }

    private static <T extends Resource> int extract(
            List<Source<T>> sources, T resource, int wanted, Transaction transaction) {
        int remaining = wanted;
        Set<ResourceHandler<T>> visitedHandlers = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Source<T> source : sources) {
            // Test the filter before deduplication: another bus exposing this same
            // handler may legitimately permit a resource denied by the first bus.
            if (!source.permitsExtraction().test(resource) || !visitedHandlers.add(source.handler())) {
                continue;
            }
            ResourceHandler<T> handler = source.handler();
            for (int slot = 0, size = handler.size(); slot < size && remaining > 0; slot++) {
                if (!resource.equals(handler.getResource(slot))) {
                    continue;
                }
                int extracted = handler.extract(slot, resource, remaining, transaction);
                if (extracted < 0 || extracted > remaining) {
                    throw new IllegalStateException("Resource handler returned an invalid extraction amount");
                }
                remaining -= extracted;
            }
            if (remaining == 0) {
                break;
            }
        }
        return wanted - remaining;
    }
}
