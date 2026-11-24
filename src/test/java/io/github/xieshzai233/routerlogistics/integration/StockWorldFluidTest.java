package io.github.xieshzai233.routerlogistics.integration;

import static org.junit.jupiter.api.Assertions.*;

import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
import me.desht.modularrouters.logic.compiled.CompiledDistributorModule.DistributionStrategy;
import me.desht.modularrouters.logic.settings.TransferDirection;
import org.junit.jupiter.api.Test;

class StockWorldFluidTest {
    @Test void legacyDirectionSurvivesButOldStrategyValuesAreNotReinterpreted() {
        assertEquals(TransferDirection.TO_ROUTER, StockRouting.legacy(true).direction());
        assertEquals(TransferDirection.FROM_ROUTER, StockRouting.legacy(false).direction());
        assertEquals(DistributionStrategy.ROUND_ROBIN, StockRouting.legacy(true).strategy());
        assertEquals(DistributionStrategy.ROUND_ROBIN, StockRouting.legacy(false).strategy());
    }

    @Test void worldOperationsRequireAWholeBucketOfAllowance() {
        assertFalse(WorldFluidTransfer.wholeBucketFits(999));
        assertTrue(WorldFluidTransfer.wholeBucketFits(1000));
        assertTrue(WorldFluidTransfer.wholeBucketFits(1001));
    }

    @Test void rejectedPlacementRefundsButUnconfirmedPlacementIsNeverReplayed() {
        var rejected = TransferSettlement.move(1000L, n -> n, (a, b) -> true,
                n -> n, n -> 0, n -> n, (n, size) -> size);
        assertEquals(1000, rejected.refunded());
        assertEquals(0, rejected.delivered());
        assertEquals(0, rejected.quotaCharge());
        var unknown = TransferSettlement.move(1000L, n -> n, (a, b) -> true, n -> n,
                n -> { throw new IllegalStateException("outcome unknown"); },
                n -> fail("unconfirmed world placement cannot be refunded"), (n, size) -> size);
        assertEquals(1000, unknown.quotaCharge());
        assertEquals(0, unknown.delivered());
    }
}
