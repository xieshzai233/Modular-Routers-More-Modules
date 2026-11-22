package io.github.xieshzai233.routerlogistics.integration;

import java.util.function.Predicate;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.world.item.ItemStack;

/** Plans against a copy of the installed tank. Only the returned item may replace the slot. */
final class TankChemicalTransfer {
    private TankChemicalTransfer() {}

    record Result(ItemStack replacement, long moved, RuntimeException fault) {
        static Result idle() { return new Result(null, 0, null); }
    }

    static Result move(ItemStack installed, IChemicalHandler remote, boolean pulling, long limit,
                       Predicate<ChemicalStack> filter) {
        if (remote == null || limit <= 0) return Result.idle();
        var staged = installed.copy();
        var tank = ChemicalTankSlot.onCopy(staged);
        if (tank == null) return Result.idle();
        var source = pulling ? remote : tank;
        var sink = pulling ? tank : remote;
        int count = TransferProbe.read("chemical module tank count", source::getChemicalTanks, 0);
        for (int index = 0; index < count; index++) {
            int slot = index;
            var candidate = TransferProbe.read("chemical module transfer simulation", () -> {
                var offer = source.extractChemical(slot, limit, Action.SIMULATE);
                if (offer.isEmpty() || offer.isRadioactive() || offer.getAmount() > limit || !filter.test(offer)) return null;
                long accepted = accepted(sink, offer, Action.SIMULATE);
                return accepted == 0 ? null : offer.copyWithAmount(accepted);
            }, null);
            if (candidate == null) continue;
            return pulling ? pull(installed, staged, tank, remote, slot, candidate)
                    : push(installed, staged, tank, remote, slot, candidate);
        }
        return Result.idle();
    }

    private static Result pull(ItemStack original, ItemStack staged, IChemicalHandler tank, IChemicalHandler remote,
                               int slot, ChemicalStack offered) {
        long prepared = TransferProbe.read("stage chemical insertion", () -> accepted(tank, offered, Action.EXECUTE), 0L);
        if (prepared <= 0) return Result.idle();
        try {
            var taken = remote.extractChemical(slot, prepared, Action.EXECUTE);
            if (taken.isEmpty()) return Result.idle();
            if (taken.isRadioactive() || !matches(offered, taken, prepared)) {
                restore(remote, slot, taken);
                throw new IllegalStateException("Unexpected chemical returned by source");
            }
            if (taken.getAmount() == prepared) return new Result(staged, prepared, null);
            var partial = original.copy();
            var partialTank = ChemicalTankSlot.onCopy(partial);
            long stored = partialTank == null ? 0 : TransferProbe.read("stage partial chemical insertion",
                    () -> accepted(partialTank, taken, Action.EXECUTE), 0L);
            long returned = taken.getAmount() - stored;
            if (returned > 0) {
                try {
                    restore(remote, slot, taken.copyWithAmount(returned));
                } catch (RuntimeException fault) {
                    return new Result(stored == 0 ? null : partial, stored, fault);
                }
            }
            return new Result(stored == 0 ? null : partial, stored, null);
        } catch (RuntimeException fault) {
            return new Result(null, 0, fault);
        }
    }

    private static Result push(ItemStack original, ItemStack staged, IChemicalHandler tank, IChemicalHandler remote,
                               int slot, ChemicalStack offered) {
        var debit = TransferProbe.read("stage chemical extraction", () -> tank.extractChemical(slot, offered.getAmount(),
                Action.EXECUTE), null);
        if (!matches(offered, debit, offered.getAmount()) || debit.isRadioactive() || debit.isEmpty()) return Result.idle();
        long inserted;
        try {
            inserted = accepted(remote, debit, Action.EXECUTE);
        } catch (RuntimeException fault) {
            // The handler may already have committed the entire offer. Do not make it available again.
            return new Result(staged, 0, fault);
        }
        if (inserted == 0) return Result.idle();
        if (inserted == debit.getAmount()) return new Result(staged, inserted, null);
        var partial = original.copy();
        var partialTank = ChemicalTankSlot.onCopy(partial);
        var charged = partialTank == null ? null : TransferProbe.read("stage partial chemical debit",
                () -> partialTank.extractChemical(slot, inserted, Action.EXECUTE), null);
        if (matches(offered, charged, inserted) && charged.getAmount() == inserted) {
            return new Result(partial, inserted, null);
        }
        // Restore only to the staged tank; never send the difference to the remote target a second time.
        var remainder = debit.copyWithAmount(debit.getAmount() - inserted);
        long restored = TransferProbe.read("stage chemical remainder return", () -> accepted(tank, remainder, Action.EXECUTE), 0L);
        return new Result(staged, inserted, restored == remainder.getAmount() ? null
                : new IllegalStateException("Tank could not restore rejected chemical: " + (remainder.getAmount() - restored)));
    }

    static long accepted(IChemicalHandler sink, ChemicalStack offer, Action action) {
        var remainder = sink.insertChemical(offer.copy(), action);
        if (!matches(offer, remainder, offer.getAmount())) throw new IllegalStateException("Invalid chemical remainder");
        return offer.getAmount() - remainder.getAmount();
    }

    private static boolean matches(ChemicalStack expected, ChemicalStack actual, long max) {
        return actual != null && (actual.isEmpty() || ChemicalStack.isSameChemical(expected, actual)
                && actual.getAmount() > 0 && actual.getAmount() <= max);
    }

    private static void restore(IChemicalHandler source, int slot, ChemicalStack stack) {
        // Never reinsert a radioactive stack or bypass the originating face's restrictions.
        if (stack.isRadioactive()) throw new IllegalStateException("Unexpected radioactive extraction");
        var remainder = source.insertChemical(slot, stack.copy(), Action.EXECUTE);
        if (remainder == null || !remainder.isEmpty()) throw new IllegalStateException("Source refused chemical rollback");
    }
}
