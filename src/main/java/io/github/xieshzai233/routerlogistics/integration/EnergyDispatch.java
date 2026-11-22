package io.github.xieshzai233.routerlogistics.integration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import io.github.xieshzai233.routerlogistics.logic.Allocation;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Supplies energy from the router's existing FE storage, without replacing normal energy modules. */
public final class EnergyDispatch {
    private EnergyDispatch() {}

    public record Target(IEnergyStorage sink, int priority, int quota, int minimum, int demandLevel) {
        public Target {
            if (quota < 0 || minimum < 0 || minimum > quota || demandLevel < 0) {
                throw new IllegalArgumentException("Invalid FE target configuration");
            }
        }
    }

    public record Result(int delivered, int nextTarget, int retained, int uncertainTarget, RuntimeException fault) {}

    /** The caller must persist retained energy and stop on ambiguous outcomes before the next pass. */
    public static Result send(IEnergyStorage source, List<Target> targets, int limit, int cursor) {
        if (targets.isEmpty() || limit <= 0) return new Result(0, cursor, 0, -1, null);
        int size = targets.size();
        int start = Math.floorMod(cursor, size);
        int budget = TransferProbe.read("energy extraction simulation",
                () -> requireValid(source.extractEnergy(limit, true), limit), 0);
        if (budget == 0) return new Result(0, start, 0, -1, null);
        List<Allocation.EnergyTarget> limits = new ArrayList<>(size);
        List<Integer> order = new ArrayList<>(size);
        for (int offset = 0; offset < size; offset++) {
            int index = (int) (((long) start + offset) % size);
            order.add(index);
        }
        for (Target target : targets) {
            IEnergyStorage sink = target.sink();
            if (sink == null || sink == source) {
                limits.add(new Allocation.EnergyTarget(target.priority(), target.quota(), target.minimum(), 0, 0));
                continue;
            }
            int demand = TransferProbe.read("energy demand read",
                    () -> Math.max(0, Math.min(target.demandLevel(), sink.getMaxEnergyStored()) - Math.max(0, sink.getEnergyStored())), 0);
            int offer = Math.min(budget, Math.min(demand, target.quota()));
            int acceptance = offer == 0 ? 0 : TransferProbe.read("energy receive simulation",
                    () -> requireValid(sink.receiveEnergy(offer, true), offer), 0);
            limits.add(new Allocation.EnergyTarget(target.priority(), target.quota(), target.minimum(), demand, acceptance));
        }
        int[] plan = Allocation.energy(limits, budget, start);
        order.sort(Comparator.comparingInt((Integer index) -> targets.get(index).priority()).reversed());
        int delivered = 0;
        int next = start;
        for (int index : order) {
            int planned = plan[index];
            if (planned == 0) continue;
            int extracted;
            try {
                extracted = requireValid(source.extractEnergy(planned, false), planned);
            } catch (RuntimeException fault) {
                return new Result(delivered, next, 0, index, fault);
            }
            if (extracted == 0) continue;
            int accepted;
            try {
                accepted = requireValid(targets.get(index).sink().receiveEnergy(extracted, false), extracted);
            } catch (RuntimeException fault) {
                return new Result(delivered, next, 0, index, fault);
            }
            delivered += accepted;
            if (accepted > 0) next = (index + 1) % size;
            int refund = extracted - accepted;
            if (refund > 0) {
                try {
                    int returned = requireValid(source.receiveEnergy(refund, false), refund);
                    if (returned != refund) return new Result(delivered, next, refund - returned, -1, null);
                } catch (RuntimeException fault) {
                    return new Result(delivered, next, 0, index, fault);
                }
            }
        }
        return new Result(delivered, next, 0, -1, null);
    }

    private static int requireValid(int actual, int offer) {
        if (actual < 0 || actual > offer) throw new IllegalStateException("Invalid FE transfer amount");
        return actual;
    }
}
