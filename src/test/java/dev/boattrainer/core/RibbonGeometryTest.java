package dev.boattrainer.core;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RibbonGeometryTest {
    @Test void straightRibbonHasConstantWidthSharedEdgesAndLift() {
        var strips = RibbonGeometry.build(Fixtures.lap(Fixtures.sprint(), 4), 0.85);
        assertFalse(strips.isEmpty());
        for (int i = 0; i < strips.size(); i++) {
            var strip = strips.get(i);
            assertEquals(0.85, strip.leftA().horizontalDistance(strip.rightA()), 1e-9);
            assertEquals(0.08, strip.leftA().y(), 1e-9);
            assertEquals(RibbonGeometry.bendColor(0), strip.color());
            if (i > 0) {
                assertEquals(strips.get(i - 1).leftB(), strip.leftA());
                assertEquals(strips.get(i - 1).rightB(), strip.rightA());
            }
        }
    }
    @Test void geometricCornerChangesColorEvenWhenSteeringRateIsZero() {
        var t = Fixtures.sprint();
        var points = List.of(Fixtures.frame(0, 0, 0), Fixtures.frame(1, 0, 3), Fixtures.frame(2, 3, 3), Fixtures.frame(3, 6, 3));
        Lap lap = new Lap(java.util.UUID.randomUUID().toString(), t.id(), 1, 1, 3, List.of(3.0), points);
        var strips = RibbonGeometry.build(lap, 0.85);
        assertNotEquals(RibbonGeometry.bendColor(0), strips.getFirst().color());
        assertEquals(RibbonGeometry.bendColor(0), strips.getLast().color());
    }
    @Test void stationaryRecordingDoesNotCreateDegenerateQuads() {
        var t = Fixtures.sprint();
        Lap lap = new Lap(java.util.UUID.randomUUID().toString(), t.id(), 1, 1, 1, List.of(1.0),
                List.of(Fixtures.frame(0, 0, 0), Fixtures.frame(1, 0, 0)));
        assertTrue(RibbonGeometry.build(lap, 0.85).isEmpty());
    }
}
