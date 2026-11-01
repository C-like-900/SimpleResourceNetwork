package io.github.c_like_900.simpleresourcenetwork.network;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.List;

/** Executable regression checks using the real NeoForge transaction implementation. */
public final class AtomicResourcePaymentTest {
    private static final TestResource EMPTY = new TestResource("", "");
    private static final TestResource IRON = new TestResource("iron", "plain");
    private static final TestResource CUSTOM_IRON = new TestResource("iron", "custom_components");
    private static final TestResource GOLD = new TestResource("gold", "plain");
    private static int assertions;

    public static void main(String[] args) {
        successfulMultiResourcePayment();
        partialFailureRollsBackAllInventories();
        simulationNeverCommits();
        duplicateRequirementsAreAggregated();
        handlerAliasesCannotInflateAvailability();
        sidedViewsMayExposeDifferentSlots();
        deniedViewDoesNotHideAnotherPermittedView();
        componentsArePartOfResourceIdentity();
        handlerExceptionRollsBackEarlierExtractions();
        availabilityIsTransactionalAndSaturates();
        monitorCountIncludesVariantsAndLongTotals();
        malformedCostsAndNestedTransactionsAreRejected();
        invalidHandlerResultRollsBack();
        System.out.println("AtomicResourcePayment: " + assertions + " assertions passed");
    }

    private static void successfulMultiResourcePayment() {
        Inventory iron = new Inventory(IRON, 10);
        Inventory gold = new Inventory(GOLD, 8);
        check(
                AtomicResourcePayment.consume(
                        List.of(cost(IRON, 7), cost(GOLD, 3)),
                        List.of(source(iron.view(0)), source(gold.view(0))),
                        false),
                "full cost is affordable");
        equal(3, iron.amount(0), "iron is consumed once");
        equal(5, gold.amount(0), "gold is consumed once");
        equal(1, iron.commits, "one root commit per participating inventory");
        equal(1, gold.commits, "second inventory also commits");
    }

    private static void partialFailureRollsBackAllInventories() {
        Inventory iron = new Inventory(IRON, 10);
        Inventory gold = new Inventory(GOLD, 2);
        check(
                !AtomicResourcePayment.consume(
                        List.of(cost(IRON, 7), cost(GOLD, 3)),
                        List.of(source(iron.view(0)), source(gold.view(0))),
                        false),
                "shortage rejects purchase");
        equal(10, iron.amount(0), "earlier ingredient is restored");
        equal(2, gold.amount(0), "partially extracted missing ingredient is restored");
        equal(0, iron.commits + gold.commits, "no commit callbacks on shortage");
    }

    private static void simulationNeverCommits() {
        Inventory inventory = new Inventory(new TestResource[] {IRON, GOLD}, new int[] {7, 5});
        var sources = List.of(source(inventory.view(0, 1)));
        check(
                AtomicResourcePayment.consume(List.of(cost(IRON, 7), cost(GOLD, 5)), sources, true),
                "affordable simulation succeeds");
        equal(7, inventory.amount(0), "simulation restores an emptied resource slot");
        check(inventory.resources[0].equals(IRON), "simulation restores resource identity as well as count");
        equal(5, inventory.amount(1), "simulation restores second resource");
        check(!AtomicResourcePayment.consume(List.of(cost(IRON, 9)), sources, true), "unaffordable simulation fails");
        equal(7, inventory.amount(0), "failed simulation restores partial extraction");
        equal(0, inventory.commits, "simulation emits no irreversible callbacks");
    }

    private static void duplicateRequirementsAreAggregated() {
        Inventory inventory = new Inventory(IRON, 5);
        var sources = List.of(source(inventory.view(0)));
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 3), cost(IRON, 3)), sources, false),
                "duplicate lines cannot over-allocate");
        equal(5, inventory.amount(0), "duplicate-line shortage rolls back");
        check(
                AtomicResourcePayment.consume(List.of(cost(IRON, 2), cost(IRON, 3)), sources, false),
                "duplicate lines sum to exact cost");
        equal(0, inventory.amount(0), "summed cost is consumed exactly once");
    }

    private static void handlerAliasesCannotInflateAvailability() {
        Inventory inventory = new Inventory(IRON, 5);
        var view = inventory.view(0);
        var sameObject = List.of(source(view), source(view));
        equal(5, AtomicResourcePayment.count(sameObject, IRON), "same handler object is counted once");
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 6)), sameObject, false),
                "same handler cannot fund twice");
        equal(5, inventory.amount(0), "duplicate-object shortage restores inventory");
        var distinctViews = List.of(source(inventory.view(0)), source(inventory.view(0)));
        equal(
                5,
                AtomicResourcePayment.count(distinctViews, IRON),
                "distinct bus views see actual tentative backing count");
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 6)), distinctViews, false),
                "distinct aliases cannot fund nonexistent units");
        equal(5, inventory.amount(0), "alias shortage restores all tentative changes");
        equal(0, inventory.commits, "alias simulations and failures do not commit");
    }

    private static void sidedViewsMayExposeDifferentSlots() {
        Inventory inventory = new Inventory(new TestResource[] {IRON, IRON}, new int[] {2, 4});
        var sources = List.of(source(inventory.view(0)), source(inventory.view(1)));
        equal(6, AtomicResourcePayment.count(sources, IRON), "different sides expose their own available slots");
        check(
                AtomicResourcePayment.consume(List.of(cost(IRON, 6)), sources, false),
                "cost may span multiple sides of one inventory");
        equal(0, inventory.amount(0) + inventory.amount(1), "all requested units are consumed");
        equal(1, inventory.commits, "shared journal commits once across sided views");
    }

    private static void deniedViewDoesNotHideAnotherPermittedView() {
        Inventory inventory = new Inventory(IRON, 5);
        var handler = inventory.view(0);
        var deny = new AtomicResourcePayment.Source<TestResource>(handler, resource -> false);
        var allow = source(handler);
        check(
                AtomicResourcePayment.consume(List.of(cost(IRON, 4)), List.of(deny, allow), false),
                "allowing bus works after denying bus");
        equal(1, inventory.amount(0), "per-view policy does not duplicate extraction");
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 1)), List.of(deny), false),
                "denying bus cannot pay cost");
        equal(1, inventory.amount(0), "denied access does not mutate inventory");
    }

    private static void componentsArePartOfResourceIdentity() {
        Inventory inventory = new Inventory(CUSTOM_IRON, 5);
        var sources = List.of(source(inventory.view(0)));
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 1)), sources, false),
                "plain resource cannot consume customized variant");
        equal(5, inventory.amount(0), "custom components remain intact");
        check(
                AtomicResourcePayment.consume(List.of(cost(CUSTOM_IRON, 2)), sources, false),
                "exact custom variant can be purchased");
        equal(3, inventory.amount(0), "custom count is exact");
        check(inventory.resources[0].equals(CUSTOM_IRON), "remaining components are preserved");
    }

    private static void handlerExceptionRollsBackEarlierExtractions() {
        Inventory iron = new Inventory(IRON, 5);
        Inventory gold = new Inventory(GOLD, 5);
        ResourceHandler<TestResource> throwing =
                new DelegatingView(gold.view(0)) {
                    @Override
                    public int extract(int index, TestResource resource, int amount, TransactionContext transaction) {
                        super.extract(index, resource, amount, transaction);
                        throw new IllegalStateException("simulated third-party extraction failure");
                    }
                };
        check(
                !AtomicResourcePayment.consume(
                        List.of(cost(IRON, 2), cost(GOLD, 2)), List.of(source(iron.view(0)), source(throwing)), false),
                "provider exception rejects purchase");
        equal(5, iron.amount(0), "exception restores earlier handler");
        equal(5, gold.amount(0), "exception restores throwing handler's tentative mutation");
        equal(0, iron.commits + gold.commits, "exception invokes no commit callbacks");
    }

    private static void availabilityIsTransactionalAndSaturates() {
        Inventory first = new Inventory(IRON, 1_500_000_000);
        Inventory second = new Inventory(IRON, 1_500_000_000);
        equal(
                Integer.MAX_VALUE,
                AtomicResourcePayment.count(List.of(source(first.view(0)), source(second.view(0))), IRON),
                "availability saturates without overflow");
        equal(1_500_000_000, first.amount(0), "count restores first inventory");
        equal(1_500_000_000, second.amount(0), "count restores second inventory");
        equal(0, first.commits + second.commits, "availability is read-only at transaction boundary");
    }

    private static void malformedCostsAndNestedTransactionsAreRejected() {
        Inventory inventory = new Inventory(IRON, 5);
        var sources = List.of(source(inventory.view(0)));
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, Integer.MAX_VALUE), cost(IRON, 1)), sources, false),
                "overflowed duplicate cost is rejected");
        check(!AtomicResourcePayment.consume(List.of(cost(IRON, 0)), sources, false), "zero cost line is rejected");
        check(!AtomicResourcePayment.consume(List.of(cost(EMPTY, 1)), sources, false), "empty resource is rejected");
        try (Transaction ignored = Transaction.openRoot()) {
            check(
                    !AtomicResourcePayment.consume(List.of(cost(IRON, 1)), sources, false),
                    "payment does not open an accidental nested root");
            equal(
                    0,
                    AtomicResourcePayment.count(sources, IRON),
                    "availability is not started during another transaction");
        }
        equal(5, inventory.amount(0), "all invalid requests leave resources intact");
        check(
                AtomicResourcePayment.consume(List.of(), sources, false),
                "explicitly free configured purchase is supported");
    }

    private static void monitorCountIncludesVariantsAndLongTotals() {
        Inventory first =
                new Inventory(
                        new TestResource[] {IRON, CUSTOM_IRON, GOLD}, new int[] {1_500_000_000, 1_500_000_000, 10});
        Inventory second = new Inventory(IRON, 1_500_000_000);
        var handler = first.view(0, 1, 2);
        var sources = List.of(source(handler), source(handler), source(first.view(0, 1, 2)), source(second.view(0)));
        check(
                AtomicResourcePayment.countMatching(sources, resource -> resource.id().equals("iron"))
                        == 4_500_000_000L,
                "monitor count sums components and aliases above int maximum without overflow");
        equal(1_500_000_000, first.amount(0), "monitor count restores plain variant");
        equal(1_500_000_000, first.amount(1), "monitor count restores custom variant");
        equal(10, first.amount(2), "unselected item remains untouched");
        equal(1_500_000_000, second.amount(0), "monitor count restores another inventory");
        equal(0, first.commits + second.commits, "monitor reads emit no commit callbacks");
        var blocked =
                new AtomicResourcePayment.Source<TestResource>(handler, resource -> !resource.equals(CUSTOM_IRON));
        check(
                AtomicResourcePayment.countMatching(List.of(blocked), resource -> resource.id().equals("iron"))
                        == 1_500_000_000L,
                "monitor counts respect extraction filters for each component variant");
        equal(1_500_000_000, first.amount(0), "filtered monitor read also rolls back");
    }

    private static void invalidHandlerResultRollsBack() {
        Inventory inventory = new Inventory(IRON, 5);
        ResourceHandler<TestResource> invalid =
                new DelegatingView(inventory.view(0)) {
                    @Override
                    public int extract(int index, TestResource resource, int amount, TransactionContext transaction) {
                        super.extract(index, resource, amount, transaction);
                        return amount + 1;
                    }
                };
        check(
                !AtomicResourcePayment.consume(List.of(cost(IRON, 2)), List.of(source(invalid)), false),
                "over-reporting provider is rejected");
        equal(5, inventory.amount(0), "invalid provider result rolls back tentative extraction");
    }

    private static AtomicResourcePayment.Requirement<TestResource> cost(TestResource resource, int amount) {
        return new AtomicResourcePayment.Requirement<>(resource, amount);
    }

    private static AtomicResourcePayment.Source<TestResource> source(ResourceHandler<TestResource> handler) {
        return new AtomicResourcePayment.Source<>(handler, resource -> true);
    }

    private static void check(boolean condition, String description) {
        assertions++;
        if (!condition) {
            throw new AssertionError(description);
        }
    }

    private static void equal(int expected, int actual, String description) {
        check(expected == actual, description + ": expected " + expected + ", got " + actual);
    }

    private record TestResource(String id, String components) implements Resource {
        @Override
        public boolean isEmpty() {
            return id.isEmpty();
        }
    }

    private record State(TestResource[] resources, int[] amounts) {}

    private static final class Inventory extends SnapshotJournal<State> {
        // Every view shares this journal, so rollback must restore both counts and resource identities.
        private TestResource[] resources;
        private int[] amounts;
        private int commits;

        private Inventory(TestResource resource, int amount) {
            this(new TestResource[] {resource}, new int[] {amount});
        }

        private Inventory(TestResource[] resources, int[] amounts) {
            this.resources = resources.clone();
            this.amounts = amounts.clone();
        }

        private int amount(int slot) {
            return amounts[slot];
        }

        @Override
        protected State createSnapshot() {
            return new State(resources.clone(), amounts.clone());
        }

        @Override
        protected void revertToSnapshot(State state) {
            resources = state.resources().clone();
            amounts = state.amounts().clone();
        }

        @Override
        protected void onRootCommit(State state) {
            commits++;
        }

        private ResourceHandler<TestResource> view(int... mapping) {
            return new ResourceHandler<>() {
                @Override
                public int size() {
                    return mapping.length;
                }

                @Override
                public TestResource getResource(int index) {
                    return resources[mapping[index]];
                }

                @Override
                public long getAmountAsLong(int index) {
                    return amounts[mapping[index]];
                }

                @Override
                public long getCapacityAsLong(int index, TestResource resource) {
                    return Integer.MAX_VALUE;
                }

                @Override
                public boolean isValid(int index, TestResource resource) {
                    return !resource.isEmpty();
                }

                @Override
                public int insert(int index, TestResource resource, int amount, TransactionContext transaction) {
                    int slot = mapping[index];
                    if (!resources[slot].isEmpty() && !resources[slot].equals(resource)) {
                        return 0;
                    }
                    int inserted = Math.min(amount, Integer.MAX_VALUE - amounts[slot]);
                    if (inserted > 0) {
                        updateSnapshots(transaction);
                        resources[slot] = resource;
                        amounts[slot] += inserted;
                    }
                    return inserted;
                }

                @Override
                public int extract(int index, TestResource resource, int amount, TransactionContext transaction) {
                    int slot = mapping[index];
                    if (!resources[slot].equals(resource)) {
                        return 0;
                    }
                    int extracted = Math.min(amount, amounts[slot]);
                    if (extracted > 0) {
                        updateSnapshots(transaction);
                        amounts[slot] -= extracted;
                        if (amounts[slot] == 0) {
                            resources[slot] = EMPTY;
                        }
                    }
                    return extracted;
                }
            };
        }
    }

    private static class DelegatingView implements ResourceHandler<TestResource> {
        private final ResourceHandler<TestResource> delegate;

        private DelegatingView(ResourceHandler<TestResource> delegate) {
            this.delegate = delegate;
        }

        @Override
        public int size() {
            return delegate.size();
        }

        @Override
        public TestResource getResource(int index) {
            return delegate.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return delegate.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, TestResource resource) {
            return delegate.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, TestResource resource) {
            return delegate.isValid(index, resource);
        }

        @Override
        public int insert(int index, TestResource resource, int amount, TransactionContext transaction) {
            return delegate.insert(index, resource, amount, transaction);
        }

        @Override
        public int extract(int index, TestResource resource, int amount, TransactionContext transaction) {
            return delegate.extract(index, resource, amount, transaction);
        }
    }
}
