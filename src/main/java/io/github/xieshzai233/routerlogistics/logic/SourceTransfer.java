package io.github.xieshzai233.routerlogistics.logic;

/** A bounded, debit-first move between two known Source jars on the server thread. */
public final class SourceTransfer {
    private SourceTransfer() {}

    public record Move(int amount, int senderAfter, int receiverAfter) {}

    public static Move plan(int sender, int senderCapacity, int receiver, int receiverCapacity, int limit) {
        if (senderCapacity <= 0 || receiverCapacity <= 0 || sender <= 0 || sender > senderCapacity
                || receiver < 0 || receiver >= receiverCapacity || limit <= 0) return null;
        int amount = Math.min(limit, Math.min(sender, receiverCapacity - receiver));
        return new Move(amount, sender - amount, receiver + amount);
    }

    public interface Port {
        /** False if the original jar disappeared, was replaced, or changed since it was read. */
        boolean at(int amount);
        void set(int amount);
    }

    public enum Result { NO_MOVE, MOVED, UNCERTAIN }

    public static Result execute(Port sender, int senderBefore, Port receiver, int receiverBefore, Move move) {
        if (move == null || !sender.at(senderBefore) || !receiver.at(receiverBefore)) return Result.NO_MOVE;
        try {
            sender.set(move.senderAfter());
            if (!sender.at(move.senderAfter())) return Result.UNCERTAIN;
            if (!receiver.at(receiverBefore)) {
                // No credit was attempted. Only undo the debit on the still-identifiable original jar.
                sender.set(senderBefore);
                return sender.at(senderBefore) ? Result.NO_MOVE : Result.UNCERTAIN;
            }
            receiver.set(move.receiverAfter());
            // The callbacks might have moved or spent the credit. Never refund an ambiguous write.
            return receiver.at(move.receiverAfter()) ? Result.MOVED : Result.UNCERTAIN;
        } catch (RuntimeException failed) {
            return Result.UNCERTAIN;
        }
    }
}
