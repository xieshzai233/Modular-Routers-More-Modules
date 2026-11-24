package io.github.xieshzai233.routerlogistics.logic;

import java.util.function.IntUnaryOperator;

/** Pure FE accounting shared by the charging loop and regression tests. */
public final class PlayerPowerTransfer {
    private PlayerPowerTransfer() {}

    public static int batchLimit(int base, int speedUpgrades) {
        int multiplier = 1 + Math.clamp(speedUpgrades, 0, 9) / 3;
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.max(0, base) * multiplier);
    }

    // MR limits each direct buffer operation to the base rate; the boost is a bounded batch of those calls.
    public static int inBufferBatches(int requested, int base, IntUnaryOperator operation) {
        if (requested <= 0 || base <= 0) return 0;
        int moved = 0;
        while (moved < requested) {
            int offer = Math.min(base, requested - moved);
            int n = (int) TransferSettlement.checked(operation.applyAsInt(offer), offer);
            moved += n;
            if (n < offer) break;
        }
        return moved;
    }

    public static TransferSettlement.Result<Integer> settle(int request, IntUnaryOperator debit,
                                                            IntUnaryOperator charge, IntUnaryOperator refund) {
        return TransferSettlement.move(request, Integer::longValue, (a, b) -> true,
                amount -> debit.applyAsInt(amount), amount -> charge.applyAsInt(amount),
                amount -> refund.applyAsInt(amount), (value, amount) -> amount.intValue());
    }

    /** Conservative budget use includes ambiguous debits and known losses; refunds restore the unspent budget. */
    public static int used(int requested, TransferSettlement.Result<Integer> result) {
        if (result.pending() != null && result.pending().stage() == TransferSettlement.Stage.DRAIN_UNKNOWN) return requested;
        return (int) (result.extracted() - result.refunded());
    }

    /** All installed player chargers on one router share a bounded allowance per server tick. */
    public static final class Budget {
        private long tick = Long.MIN_VALUE;
        private int used;

        public int available(long now, int limit) {
            if (tick != now) { tick = now; used = 0; }
            return Math.max(0, limit - used);
        }

        public int reserve(long now, int limit, int requested) {
            int granted = Math.min(available(now, limit), requested);
            used += granted;
            return granted;
        }

        public void release(int unused) { used -= unused; }
    }
}
