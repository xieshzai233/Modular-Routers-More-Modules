package io.github.xieshzai233.routerlogistics.logic;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;

/** Transfer rules independent of router registration, menus, and world lookups. */
final class ChemicalTransfer {
    private ChemicalTransfer() {}

    // A fault locks the whole buffer until reconciled. recovered is a *known* extraction,
    // never an estimate of how much an external handler may have accepted before throwing.
    record Fault(String message, ChemicalStack recovered, RuntimeException cause) {}

    record Result(ChemicalStack buffer, long transferred, Fault fault) {}

    record Distribution(Result transfer, int nextTarget) {}

    static Result pull(ChemicalStack buffer, long capacity, IChemicalHandler source, long budget,
                       Predicate<ChemicalStack> filter) {
        long limit = Math.min(budget, space(buffer, capacity));
        if (limit <= 0 || source == null || buffer.isRadioactive()) {
            return unchanged(buffer);
        }
        int tanks;
        try {
            tanks = source.getChemicalTanks();
        } catch (RuntimeException e) {
            return fault(buffer, "Source tank lookup failed", ChemicalStack.EMPTY, e);
        }
        for (int tank = 0; tank < tanks; tank++) {
            ChemicalStack offered;
            try {
                offered = source.extractChemical(tank, limit, Action.SIMULATE);
            } catch (RuntimeException e) {
                return fault(buffer, "Source extraction simulation failed", ChemicalStack.EMPTY, e);
            }
            if (!allowed(offered, filter) || !sameOrEmpty(buffer, offered) || offered.getAmount() > limit) {
                continue;
            }
            ChemicalStack extracted;
            try {
                extracted = source.extractChemical(tank, offered.getAmount(), Action.EXECUTE);
            } catch (RuntimeException e) {
                return fault(buffer, "Source extraction outcome unknown", ChemicalStack.EMPTY, e);
            }
            if (extracted == null) {
                return fault(buffer, "Source returned null after extraction", ChemicalStack.EMPTY, null);
            }
            if (extracted.isEmpty()) {
                continue;
            }
            if (!ChemicalStack.isSameChemical(offered, extracted)
                    || extracted.isRadioactive() || extracted.getAmount() > offered.getAmount()) {
                return fault(buffer, "Source extracted a different chemical or too much", extracted, null);
            }
            long amount = buffer.getAmount() + extracted.getAmount();
            return new Result(extracted.copyWithAmount(amount), extracted.getAmount(), null);
        }
        return unchanged(buffer);
    }

    static Result push(ChemicalStack buffer, IChemicalHandler destination, long budget,
                       Predicate<ChemicalStack> filter) {
        if (budget <= 0 || destination == null || !allowed(buffer, filter)) {
            return unchanged(buffer);
        }
        return pushAllowed(buffer, destination, budget);
    }

    private static Result pushAllowed(ChemicalStack buffer, IChemicalHandler destination, long budget) {
        if (destination == null || buffer.isEmpty() || budget <= 0) {
            return unchanged(buffer);
        }
        ChemicalStack offer = buffer.copyWithAmount(Math.min(budget, buffer.getAmount()));
        ChemicalStack simulated;
        try {
            simulated = destination.insertChemical(offer.copy(), Action.SIMULATE);
        } catch (RuntimeException e) {
            return fault(buffer, "Destination simulation failed", ChemicalStack.EMPTY, e);
        }
        if (!validRemainder(offer, simulated)) {
            return fault(buffer, "Invalid simulated insertion remainder", ChemicalStack.EMPTY, null);
        }
        long accepted = offer.getAmount() - simulated.getAmount();
        if (accepted == 0) {
            return unchanged(buffer);
        }
        ChemicalStack executionOffer = offer.copyWithAmount(accepted);
        ChemicalStack remainder;
        try {
            remainder = destination.insertChemical(executionOffer.copy(), Action.EXECUTE);
        } catch (RuntimeException e) {
            return fault(buffer, "Destination insertion outcome unknown; do not retry", ChemicalStack.EMPTY, e);
        }
        if (!validRemainder(executionOffer, remainder)) {
            return fault(buffer, "Invalid execution remainder; do not retry", ChemicalStack.EMPTY, null);
        }
        // Anything rejected at execution is still held by the router, not discarded.
        return consume(buffer, accepted - remainder.getAmount());
    }

    enum Strategy { ROUND_ROBIN, RANDOM, NEAREST_FIRST, FURTHEST_FIRST }

    enum Direction { INTO_ROUTER, OUT_OF_ROUTER }

    /** Targets retain the base module's distance order; a null entry is currently unavailable. */
    static Distribution distribute(ChemicalStack buffer, List<IChemicalHandler> targets,
                                   int cursor, long capacity, long budget, Predicate<ChemicalStack> filter,
                                   Direction direction, Strategy strategy, java.util.function.IntUnaryOperator random) {
        Objects.requireNonNull(direction);
        Objects.requireNonNull(strategy);
        int size = targets.size();
        if (size == 0) {
            return new Distribution(unchanged(buffer), 0);
        }
        int next = Math.floorMod(cursor, size);
        if (budget <= 0 || (direction == Direction.INTO_ROUTER
                ? space(buffer, capacity) == 0 || buffer.isRadioactive() : !allowed(buffer, filter))) {
            return new Distribution(unchanged(buffer), next);
        }
        int index = switch (strategy) {
            case ROUND_ROBIN -> next;
            case RANDOM -> random.applyAsInt(size);
            case NEAREST_FIRST -> 0;
            case FURTHEST_FIRST -> size - 1;
        };
        int attempts = strategy == Strategy.RANDOM ? 1 : size;
        for (int i = 0; i < attempts; i++) {
            IChemicalHandler handler = targets.get(index);
            Result step = direction == Direction.INTO_ROUTER
                    ? pull(buffer, capacity, handler, budget, filter)
                    : pushAllowed(buffer, handler, budget);
            // Ordinary distributor routing is single-target; balancing is a different policy.
            if (step.fault() != null || step.transferred() > 0) {
                return new Distribution(step, strategy == Strategy.ROUND_ROBIN && step.fault() == null
                        ? (index + 1) % size : next);
            }
            if (strategy == Strategy.FURTHEST_FIRST) {
                index--;
            } else {
                index = (index + 1) % size;
            }
        }
        return new Distribution(unchanged(buffer), next);
    }

    static Result voidMatching(ChemicalStack buffer, long budget, Predicate<ChemicalStack> filter) {
        return budget > 0 && allowed(buffer, filter)
                ? consume(buffer, Math.min(budget, buffer.getAmount()))
                : unchanged(buffer);
    }

    private static boolean allowed(ChemicalStack stack, Predicate<ChemicalStack> filter) {
        return stack != null && !stack.isEmpty() && !stack.isRadioactive()
                && Objects.requireNonNull(filter).test(stack.copy());
    }

    private static boolean sameOrEmpty(ChemicalStack buffer, ChemicalStack other) {
        return buffer.isEmpty() || ChemicalStack.isSameChemical(buffer, other);
    }

    private static long space(ChemicalStack buffer, long capacity) {
        return capacity > buffer.getAmount() ? capacity - buffer.getAmount() : 0;
    }

    private static boolean validRemainder(ChemicalStack offered, ChemicalStack remainder) {
        return remainder != null && (remainder.isEmpty()
                || (ChemicalStack.isSameChemical(offered, remainder) && remainder.getAmount() <= offered.getAmount()));
    }

    private static Result consume(ChemicalStack buffer, long amount) {
        return new Result(buffer.copyWithAmount(buffer.getAmount() - amount), amount, null);
    }

    private static Result unchanged(ChemicalStack buffer) {
        return new Result(buffer.copy(), 0, null);
    }

    private static Result fault(ChemicalStack buffer, String message, ChemicalStack recovered, RuntimeException cause) {
        return new Result(buffer.copy(), 0, new Fault(message, recovered.copy(), cause));
    }
}
