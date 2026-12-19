package dev.boattrainer.core;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TelemetryTest {
    @Test void reportsDistanceSpeedTurnsAndCollisionEvents() {
        Lap lap = Fixtures.lap(Fixtures.sprint(), 4);
        assertEquals(10, lap.distance(), 1e-9);
        assertEquals(2.5, lap.averageSpeed(), 1e-9);
        assertEquals(2.5, lap.maxSpeed(), 1e-9);
        assertEquals(2.5, lap.cornerSpeed(), 1e-9);
        assertEquals(1, lap.collisionEvents());
        var corners = LapAnalysis.corners(lap);
        assertEquals(1, corners.size());
        assertEquals(1, corners.getFirst().start(), 1e-9);
        assertEquals(2.5, corners.getFirst().end(), 1e-9);
        assertEquals(2.5, corners.getFirst().minimumSpeed(), 1e-9);
    }
    @Test void replayInterpolatesBetweenSamples() {
        Lap lap = Fixtures.lap(Fixtures.sprint(), 4);
        assertEquals(5.125, lap.atTime(2.05).position().z(), 1e-9);
        assertEquals(0, lap.atTime(0).position().z());
        assertEquals(10, lap.atTime(4).position().z());
    }
    @Test void positionDeltaDoesNotUseElapsedTimeAsProgress() {
        Lap best = Fixtures.lap(Fixtures.sprint(), 4);
        var match = new ReferenceMatcher().match(best, new Vec(0, 0, 2.5), 0, 1.4);
        assertNotNull(match);
        assertEquals(0.4, match.delta(), 1e-9);
        assertEquals(0.25, match.progress(), 1e-9);
    }
    @Test void deltaMatchingHonorsCurrentSectorAndOffLineDistance() {
        Lap best = Fixtures.lap(Fixtures.sprint(), 4);
        ReferenceMatcher matcher = new ReferenceMatcher();
        assertNull(matcher.match(best, new Vec(100, 0, 5), 0, 1));
        var match = matcher.match(best, new Vec(0, 0, 7.5), 1, 3.2);
        assertNotNull(match);
        assertEquals(0.2, match.delta(), 1e-9);
    }
    @Test void rejectsTracksWithoutLapValidationGatesOrWithDuplicateGates() {
        Track t = Fixtures.sprint();
        assertThrows(IllegalArgumentException.class, () -> new Track(t.id(), t.name(), t.world(), t.dimension(), 1, t.start(), List.of(), null));
        assertThrows(IllegalArgumentException.class, () -> new Track(t.id(), t.name(), t.world(), t.dimension(), 1, t.start(), List.of(t.start()), t.finish()));
    }
    @Test void rejectsInvalidLapSamplesAndSplitOrder() {
        Lap lap = Fixtures.lap(Fixtures.sprint(), 4);
        assertThrows(IllegalArgumentException.class, () -> new Lap(lap.id(), lap.trackId(), 1, 0, 4, List.of(3.0, 2.0, 4.0), lap.samples()));
        assertThrows(IllegalArgumentException.class, () -> new Lap(lap.id(), lap.trackId(), 1, 0, 4, lap.splits(), lap.samples().subList(1, lap.samples().size())));
    }
    @Test void consistencyUsesLatestTenLaps() {
        Track track = Fixtures.sprint();
        assertTrue(Double.isNaN(LapAnalysis.consistency(List.of(Fixtures.lap(track, 4)))));
        assertEquals(1, LapAnalysis.consistency(List.of(Fixtures.lap(track, 4), Fixtures.lap(track, 6))), 1e-9);
    }
    @Test void timeAndDeltaFormattingDoNotDependOnSystemLocale() {
        assertEquals("1:02.345", Formats.time(62.345));
        assertEquals("-0.250", Formats.delta(-0.25));
        assertEquals("--:--.---", Formats.time(Double.NaN));
    }
    @Test void liveDeltaDoesNotJumpToTheOppositeLaneOfAHairpin() {
        var t = Fixtures.sprint();
        var samples = new java.util.ArrayList<Sample>();
        for (int i = 0; i <= 20; i++) samples.add(Fixtures.frame(i * 0.1, i * 0.5, 0));
        samples.add(Fixtures.frame(2.1, 10, 2));
        for (int i = 1; i <= 20; i++) samples.add(Fixtures.frame(2.1 + i * 0.1, 10 - i * 0.5, 2));
        Lap reference = new Lap(java.util.UUID.randomUUID().toString(), t.id(), 1, 1, 4.1, List.of(4.1), samples);
        ReferenceMatcher matcher = new ReferenceMatcher();
        matcher.match(reference, new Vec(0, 0, 0), 0, 0);
        var match = matcher.match(reference, new Vec(5, 0, 1.7), 0, 1.1);
        assertNotNull(match);
        assertEquals(0.1, match.delta(), 1e-9);
    }
}
