package dev.boattrainer.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GateTest {
    @Test void interpolatesHighSpeedCrossing() {
        Gate gate = Fixtures.gate(0);
        assertEquals(0.25, gate.crossing(new Vec(0, 0, -10), new Vec(0, 0, 30)), 1e-9);
    }
    @Test void rejectsReverseAndParallelTravel() {
        Gate gate = Fixtures.gate(0);
        assertTrue(Double.isNaN(gate.crossing(new Vec(0, 0, 1), new Vec(0, 0, -1))));
        assertTrue(Double.isNaN(gate.crossing(new Vec(-1, 0, 1), new Vec(1, 0, 1))));
    }
    @Test void respectsFiniteWidthAndHeightAtCrossing() {
        Gate gate = Fixtures.gate(0);
        assertTrue(Double.isNaN(gate.crossing(new Vec(3, 0, -1), new Vec(3, 0, 1))));
        assertTrue(Double.isNaN(gate.crossing(new Vec(0, 3, -1), new Vec(0, 3, 1))));
        assertEquals(0.5, gate.crossing(new Vec(2, 2, -1), new Vec(2, 2, 1)));
    }
    @Test void rotatedGateUsesMinecraftYaw() {
        Gate gate = new Gate(new Vec(0, 0, 0), -90, 4, 4);
        assertEquals(0.5, gate.crossing(new Vec(-2, 0, 0), new Vec(2, 0, 0)), 1e-9);
        assertTrue(Double.isNaN(gate.crossing(new Vec(2, 0, 0), new Vec(-2, 0, 0))));
    }
    @Test void touchingPlaneDoesNotTriggerTwice() {
        Gate gate = Fixtures.gate(0);
        assertEquals(1, gate.crossing(new Vec(0, 0, -1), new Vec(0, 0, 0)));
        assertTrue(Double.isNaN(gate.crossing(new Vec(0, 0, 0), new Vec(0, 0, 1))));
    }
    @Test void invalidGeometryIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Gate(new Vec(0, 0, 0), Double.NaN, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new Gate(new Vec(0, 0, 0), 0, -1, 4));
    }
    @Test void reverseCrossingUsesFinitePlaneAndExactFraction() {
        Gate gate = Fixtures.gate(0);
        assertEquals(0.25, gate.reverseCrossing(new Vec(0, 0, 1), new Vec(0, 0, -3)), 1e-9);
        assertTrue(Double.isNaN(gate.reverseCrossing(new Vec(3, 0, 1), new Vec(3, 0, -1))));
        assertTrue(Double.isNaN(gate.reverseCrossing(new Vec(0, 3, 1), new Vec(0, 3, -1))));
        assertTrue(Double.isNaN(gate.reverseCrossing(new Vec(0, 0, -1), new Vec(0, 0, 1))));
        Gate rotated = new Gate(new Vec(0, 0, 0), -90, 4, 4);
        assertEquals(0.5, rotated.reverseCrossing(new Vec(1, 0, 0), new Vec(-1, 0, 0)), 1e-9);
    }
    @Test void leavingPlaneBackwardsIsDetectedOnlyOnce() {
        Gate gate = Fixtures.gate(0);
        assertEquals(0, gate.reverseCrossing(new Vec(0, 0, 0), new Vec(0, 0, -1)));
        assertTrue(Double.isNaN(gate.reverseCrossing(new Vec(0, 0, 1), new Vec(0, 0, 0))));
        assertTrue(Double.isNaN(gate.reverseCrossing(new Vec(0, 0, -1), new Vec(0, 0, -2))));
    }
}
