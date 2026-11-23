package io.github.xieshzai233.routerlogistics.integration;

import java.util.function.Predicate;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;

/**
 * Direct handler-to-handler transfer, in the spirit of Mekanistic Routers (MIT, Matyrobbrt):
 * never stage a copy of the tank, so a partial insert is reported by the handler itself and
 * no ambiguous item state can be left behind.
 */
final class ChemicalTransfer {
    private ChemicalTransfer() {}

    record Result(ChemicalStack moved, RuntimeException fault) {
        static Result idle() { return new Result(ChemicalStack.EMPTY, null); }
        boolean success() { return !moved.isEmpty(); }
    }

    static Result move(IChemicalHandler source, IChemicalHandler dest, long max, Predicate<ChemicalStack> filter) {
        if (source == null || dest == null || max <= 0) return Result.idle();
        try {
            var drainable = source.extractChemical(max, Action.SIMULATE);
            if (drainable.isEmpty() || drainable.getAmount() > max
                    || drainable.isRadioactive() || !filter.test(drainable)) {
                return Result.idle();
            }
            long fillable = drainable.getAmount() - dest.insertChemical(drainable.copy(), Action.SIMULATE).getAmount();
            if (fillable <= 0) return Result.idle();
            var offered = drainable.copyWithAmount(Math.min(fillable, drainable.getAmount()));
            var drained = source.extractChemical(offered, Action.EXECUTE);
            if (drained.isEmpty()) return Result.idle();
            if (drained.getAmount() > offered.getAmount() || !ChemicalStack.isSameChemical(drained, offered)) {
                restore(source, drained);
                return new Result(ChemicalStack.EMPTY, new IllegalStateException("Source returned an unexpected chemical"));
            }
            var remainder = dest.insertChemical(drained.copy(), Action.EXECUTE);
            long accepted = drained.getAmount() - remainder.getAmount();
            if (accepted < 0 || remainder.getAmount() > drained.getAmount()) {
                restore(source, drained);
                return new Result(ChemicalStack.EMPTY, new IllegalStateException("Target reported an invalid remainder"));
            }
            if (!remainder.isEmpty()) {
                var unreturned = restore(source, remainder);
                if (!unreturned.isEmpty()) {
                    return new Result(drained.copyWithAmount(accepted),
                            new IllegalStateException("Target rejected part of the batch and the source refused the return"));
                }
            }
            return new Result(accepted == 0 ? ChemicalStack.EMPTY : drained.copyWithAmount(accepted), null);
        } catch (RuntimeException fault) {
            return new Result(ChemicalStack.EMPTY, fault);
        }
    }

    /** A non-mutating look at the first tank slot that can supply a matching chemical. */
    static ChemicalStack sample(IChemicalHandler tank, long max, Predicate<ChemicalStack> filter) {
        if (tank == null) return ChemicalStack.EMPTY;
        try {
            for (int slot = 0; slot < tank.getChemicalTanks(); slot++) {
                var candidate = tank.extractChemical(slot, max, Action.SIMULATE);
                if (!candidate.isEmpty() && candidate.getAmount() <= max
                        && !candidate.isRadioactive() && filter.test(candidate)) {
                    return candidate;
                }
            }
        } catch (RuntimeException ignored) {
            return ChemicalStack.EMPTY;
        }
        return ChemicalStack.EMPTY;
    }

    /** Returns as much as the source accepts; the remainder is reported back to the caller. */
    private static ChemicalStack restore(IChemicalHandler source, ChemicalStack stack) {
        if (stack.isEmpty() || stack.isRadioactive()) return stack;
        var remainder = source.insertChemical(stack.copy(), Action.EXECUTE);
        return remainder == null ? stack : remainder;
    }
}
