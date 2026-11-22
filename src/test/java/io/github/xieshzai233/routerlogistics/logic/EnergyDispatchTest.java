package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;

import io.github.xieshzai233.routerlogistics.integration.EnergyDispatch;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.junit.jupiter.api.Test;

class EnergyDispatchTest {
    @Test void partialAcceptanceRefundsOnlyTheUnacceptedAmount() {
        var source = new Storage(100, 100, 100, false);
        var target = new Storage(0, 100, 12, false);
        var result = EnergyDispatch.send(source, List.of(new EnergyDispatch.Target(target, 0, 80, 0, 100)), 80, 0);
        assertEquals(12, result.delivered());
        assertEquals(88, source.amount);
        assertEquals(12, target.amount);
        assertEquals(0, result.retained());
        assertEquals(-1, result.uncertainTarget());
    }

    @Test void failureAfterMutationDoesNotRefundOrContinue() {
        var source = new Storage(100, 100, 100, false);
        var uncertain = new Storage(0, 100, 30, true);
        var untouched = new Storage(0, 100, 100, false);
        var result = EnergyDispatch.send(source, List.of(new EnergyDispatch.Target(uncertain, 10, 30, 0, 100),
                new EnergyDispatch.Target(untouched, 0, 30, 0, 100)), 80, 0);
        assertEquals(0, result.uncertainTarget());
        assertNotNull(result.fault());
        assertEquals(70, source.amount);
        assertEquals(30, uncertain.amount);
        assertEquals(0, untouched.amount);
    }

    @Test void unavailableSinkSimulationDoesNotWithdrawEnergyForThatSink() {
        var source = new Storage(100, 100, 100, false);
        var unavailable = new Storage(0, 100, 100, false) {
            @Override public int receiveEnergy(int requested, boolean simulate) {
                if (!simulate) throw new AssertionError("Failed probe must not write");
                throw new IllegalStateException("Unavailable");
            }
        };
        var healthy = new Storage(0, 100, 100, false);
        var result = EnergyDispatch.send(source, List.of(new EnergyDispatch.Target(unavailable, 10, 80, 0, 100),
                new EnergyDispatch.Target(healthy, 0, 35, 0, 100)), 80, 0);
        assertEquals(35, result.delivered());
        assertEquals(65, source.amount);
        assertEquals(-1, result.uncertainTarget());
    }

    private static class Storage implements IEnergyStorage {
        int amount;
        final int capacity;
        final int actualReceive;
        final boolean throwAfterReceive;

        Storage(int amount, int capacity, int actualReceive, boolean throwAfterReceive) {
            this.amount = amount;
            this.capacity = capacity;
            this.actualReceive = actualReceive;
            this.throwAfterReceive = throwAfterReceive;
        }

        @Override public int receiveEnergy(int requested, boolean simulate) {
            int received = Math.min(capacity - amount, simulate ? requested : Math.min(requested, actualReceive));
            if (!simulate) {
                amount += received;
                if (throwAfterReceive) throw new IllegalStateException("Interrupted after mutation");
            }
            return received;
        }

        @Override public int extractEnergy(int requested, boolean simulate) {
            int extracted = Math.min(amount, requested);
            if (!simulate) amount -= extracted;
            return extracted;
        }

        @Override public int getEnergyStored() { return amount; }
        @Override public int getMaxEnergyStored() { return capacity; }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    }
}
