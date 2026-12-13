package io.github.xieshzai233.routerlogistics.integration;

import java.util.HashSet;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** Per compiled sender. A change of destination starts with a fresh stock check. */
public final class RefillCycles<K> {
    private final Set<K> active = new HashSet<>();
    private Object destination;

    public int transfer(Object target, K item, StockLimits limits, int stock, int batch, IntUnaryOperator send) {
        if (!target.equals(destination)) {
            active.clear();
            destination = target;
        }
        int allowed = limits.allowance(stock, batch, active.contains(item));
        if (allowed == 0) {
            active.remove(item);
            return 0;
        }
        int sent = send.applyAsInt(allowed);
        if (sent >= limits.high() - stock) active.remove(item);
        else active.add(item);
        return sent;
    }
}
