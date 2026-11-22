package io.github.xieshzai233.routerlogistics.logic;

import java.util.Objects;

/** Server-side control confined to add-on actions, not arbitrary router slots. */
public final class ControlSequence {
    private ControlSequence() {}

    public enum Branch { ON_MATCH, ON_NO_MATCH }
    public enum Status { UNAVAILABLE, WAITING, READY, COOLDOWN }

    public record Timings(long delayTicks, long cooldownTicks) {
        public Timings {
            if (delayTicks < 0 || cooldownTicks < 0) throw new IllegalArgumentException("Negative duration");
        }
    }

    /** Persist remaining ticks and revision; time while unloaded must not advance this state. */
    public record State(long revision, Branch pending, long remainingTicks) {
        public State {
            if (remainingTicks < 0) throw new IllegalArgumentException("Negative remaining time");
        }
    }

    public record Evaluation(State state, Status status, Branch readyBranch) {}

    public static Evaluation evaluate(State previous, long revision, Timings timings, long elapsedLoadedTicks,
                                      InventoryCondition.Outcome observed) {
        Objects.requireNonNull(timings);
        Objects.requireNonNull(observed);
        if (elapsedLoadedTicks < 0) throw new IllegalArgumentException("Negative elapsed time");
        State before = previous == null || previous.revision() != revision
                ? new State(revision, null, 0) : previous;
        long left = Math.max(0, before.remainingTicks() - elapsedLoadedTicks);
        if (before.pending() == null && left > 0) {
            return new Evaluation(new State(revision, null, left), Status.COOLDOWN, null);
        }
        if (observed == InventoryCondition.Outcome.UNAVAILABLE) {
            // Fail closed and discard a stale branch when its source is no longer readable.
            return new Evaluation(new State(revision, null, 0), Status.UNAVAILABLE, null);
        }
        Branch branch = observed == InventoryCondition.Outcome.MATCH ? Branch.ON_MATCH : Branch.ON_NO_MATCH;
        if (before.pending() != branch) left = timings.delayTicks();
        State pending = new State(revision, branch, left);
        return new Evaluation(pending, left == 0 ? Status.READY : Status.WAITING, left == 0 ? branch : null);
    }

    /** Record only after the add-on action successfully executes on the server. */
    public static State complete(Evaluation evaluation, Timings timings) {
        if (evaluation.status() != Status.READY) throw new IllegalStateException("No branch ready");
        return new State(evaluation.state().revision(), null, timings.cooldownTicks());
    }
}
