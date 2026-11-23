package io.github.xieshzai233.routerlogistics.logic;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/** Settles a non-transactional transfer. An untrusted write is never retried or refunded blindly. */
public final class TransferSettlement {
    private TransferSettlement() {}

    public enum Stage { DRAIN_UNKNOWN, DELIVERY_UNKNOWN, REFUND_UNKNOWN, REFUND_REFUSED }

    public record Pending<S>(Stage stage, S sample, long amount) {}
    /** extracted == 0 on an unconfirmed drain; the requested amount is recorded in pending instead. */
    public record Result<S>(long extracted, long delivered, long refunded, Pending<S> pending, RuntimeException fault,
                            S request, S observedDrain) {
        public Result(long extracted, long delivered, long refunded, Pending<S> pending, RuntimeException fault) {
            this(extracted, delivered, refunded, pending, fault, null, null);
        }
        /** Maximum amount the destination may have received, separate from confirmed success. */
        public long quotaCharge() {
            return delivered + (pending != null && pending.stage() == Stage.DELIVERY_UNKNOWN ? pending.amount() : 0);
        }
    }

    public static <S> Result<S> move(S request, ToLongFunction<S> amount, BiPredicate<S, S> sameKind,
                                     Function<S, S> drain, ToLongFunction<S> deliver,
                                     ToLongFunction<S> refund,
                                     java.util.function.BiFunction<S, Long, S> slice) {
        long wanted = amount.applyAsLong(request);
        S extracted = null;
        long taken;
        try {
            extracted = Objects.requireNonNull(drain.apply(slice.apply(request, wanted)), "Null drain result");
            taken = amount.applyAsLong(extracted);
            if (taken == 0) return new Result<>(0, 0, 0, null, null);
            if (taken < 0 || taken > wanted || !sameKind.test(extracted, request)) {
                throw new IllegalStateException("Unexpected drain result");
            }
        } catch (RuntimeException fault) {
            return new Result<>(0, 0, 0, new Pending<>(Stage.DRAIN_UNKNOWN, request, wanted), fault, request, extracted);
        }
        long delivered;
        try {
            delivered = checked(deliver.applyAsLong(slice.apply(extracted, taken)), taken);
        } catch (RuntimeException fault) {
            return new Result<>(taken, 0, 0, new Pending<>(Stage.DELIVERY_UNKNOWN, extracted, taken), fault, request, extracted);
        }
        long remaining = taken - delivered;
        if (remaining == 0) return new Result<>(taken, delivered, 0, null, null);
        S rejected = slice.apply(extracted, remaining);
        long refunded;
        try {
            refunded = checked(refund.applyAsLong(slice.apply(rejected, remaining)), remaining);
        } catch (RuntimeException fault) {
            return new Result<>(taken, delivered, 0, new Pending<>(Stage.REFUND_UNKNOWN, rejected, remaining), fault, request, extracted);
        }
        if (refunded < remaining) {
            return new Result<>(taken, delivered, refunded,
                    new Pending<>(Stage.REFUND_REFUSED, slice.apply(rejected, remaining - refunded), remaining - refunded),
                    new IllegalStateException("Source refused the transfer remainder"), request, extracted);
        }
        return new Result<>(taken, delivered, refunded, null, null);
    }

    public static long checked(long reported, long offered) {
        if (reported < 0 || reported > offered) throw new IllegalStateException("Invalid capability write count: " + reported);
        return reported;
    }
}
