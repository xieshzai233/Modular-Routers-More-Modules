package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import io.github.xieshzai233.routerlogistics.integration.FluidDistribution;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class FluidDistributionTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void partialInsertionLeavesTheRemainderInEscrow() {
        var target = new Sink(19, false);
        var fluid = new FluidStack(Fluids.WATER, 100);
        var result = FluidDistribution.distribute(fluid, List.of(new FluidDistribution.Target(target, 1)),
                80, 0, Allocation.FluidStrategy.ROUND_ROBIN);
        assertEquals(19, result.moved());
        assertEquals(81, result.remaining().getAmount());
        assertEquals(100, fluid.getAmount());
        assertEquals(19, target.amount);
        assertFalse(result.mustLock());
    }

    @Test void aFailureAfterInsertionStopsRemainingTargetsAndMarksTheUncertainTarget() {
        var uncertain = new Sink(23, true);
        var untouched = new Sink(20, false);
        var result = FluidDistribution.distribute(new FluidStack(Fluids.WATER, 100),
                List.of(new FluidDistribution.Target(uncertain, 1), new FluidDistribution.Target(untouched, 1)),
                100, 0, Allocation.FluidStrategy.WEIGHTED);
        assertTrue(result.mustLock());
        assertEquals(0, result.uncertainTarget());
        assertEquals(23, uncertain.amount);
        assertEquals(0, untouched.amount);
        assertEquals(0, result.moved());
    }

    private static final class Sink implements IFluidHandler {
        final int actualLimit;
        final boolean throwAfterFill;
        int amount;

        Sink(int actualLimit, boolean throwAfterFill) {
            this.actualLimit = actualLimit;
            this.throwAfterFill = throwAfterFill;
        }

        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return new FluidStack(Fluids.WATER, amount); }
        @Override public int getTankCapacity(int tank) { return 100; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 && stack.getFluid() == Fluids.WATER; }
        @Override public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)) return 0;
            if (action.simulate()) return Math.min(100 - amount, resource.getAmount());
            int inserted = Math.min(Math.min(actualLimit, 100 - amount), resource.getAmount());
            amount += inserted;
            if (throwAfterFill) throw new IllegalStateException("Interrupted after accepting fluid");
            return inserted;
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
    }
}
