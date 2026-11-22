package io.github.xieshzai233.routerlogistics.logic;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import me.desht.modularrouters.logic.compiled.CompiledSenderModule1;
import me.desht.modularrouters.logic.compiled.CompiledSenderModule2;
import me.desht.modularrouters.logic.compiled.CompiledSenderModule3;
import org.junit.jupiter.api.Test;

class ChemicalRoutingRegressionTest {
    @Test void onlyMk1ScansDespiteTheInheritanceHierarchy() {
        assertTrue(ChemicalMode.usesLineScan(CompiledSenderModule1.class));
        assertFalse(ChemicalMode.usesLineScan(CompiledSenderModule2.class));
        assertFalse(ChemicalMode.usesLineScan(CompiledSenderModule3.class));
    }

    @Test void oldProbeFaultsAreRecognizedWithoutClearingExecutionFaults() {
        assertTrue(ChemicalBuffer.isLegacyProbeFault("Source extraction simulation failed"));
        assertTrue(ChemicalBuffer.isLegacyProbeFault("Invalid simulated insertion remainder"));
        assertFalse(ChemicalBuffer.isLegacyProbeFault("Destination insertion outcome unknown; do not retry"));
        assertFalse(ChemicalBuffer.isLegacyProbeFault("Unreadable chemical data: contents"));
    }
}
