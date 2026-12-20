package dev.boattrainer.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static dev.boattrainer.core.Fixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class RaceEngineTest {
    private final List<Lap> laps = new ArrayList<>();
    private final List<RaceEngine.Notice> notices = new ArrayList<>();
    private final RaceEngine race = new RaceEngine(laps::add, notices::add);

    private void sprintRun(double start, double scale) {
        race.frame(frame(start, 0, -1));
        race.frame(frame(start + scale, 0, 1));
        race.frame(frame(start + 2 * scale, 0, 6));
        race.frame(frame(start + 3 * scale, 0, 11));
    }
    @Test void timesSectorsAndFinishWithSubTickPrecision() {
        race.newSession(sprint());
        sprintRun(0, 1);
        assertEquals(1, laps.size());
        Lap lap = laps.getFirst();
        assertEquals(2.3, lap.duration(), 1e-9);
        assertEquals(1.3, lap.sectorTime(0), 1e-9);
        assertEquals(1, lap.sectorTime(1), 1e-9);
        assertEquals(0, lap.samples().getFirst().time());
        assertEquals(0, lap.samples().getFirst().position().z(), 1e-9);
        assertEquals(10, lap.samples().getLast().position().z(), 1e-9);
        assertEquals(lap.duration(), lap.samples().getLast().time(), 1e-9);
        assertEquals(RaceEngine.State.ARMED, race.state());
    }
    @Test void processesSeveralOrderedGatesDuringOneTick() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1));
        race.frame(frame(1, 0, 11));
        assertEquals(1, laps.size());
        assertEquals(10.0 / 12, laps.getFirst().duration(), 1e-9);
        assertEquals(2, laps.getFirst().samples().size());
    }
    @Test void sessionBestSurvivesAbortAndImprovesOnFasterLap() {
        race.newSession(sprint());
        sprintRun(0, 1);
        Lap original = race.best();
        race.abort("Retry");
        assertSame(original, race.best());
        sprintRun(10, 0.5);
        assertEquals(2, laps.size());
        assertEquals(1.15, race.best().duration(), 1e-9);
        assertEquals(1.15, race.optimal(), 1e-9);
        assertTrue(notices.getLast().delta() < 0);
    }
    @Test void slowerLapDoesNotReplaceSessionBest() {
        race.newSession(sprint());
        sprintRun(0, 0.5);
        Lap original = race.best();
        race.abort("Retry");
        sprintRun(10, 1);
        assertSame(original, race.best());
        assertTrue(notices.getLast().delta() > 0);
    }
    @Test void newSessionClearsTimingRecords() {
        Track track = sprint();
        race.newSession(track);
        sprintRun(0, 1);
        race.newSession(track);
        assertNull(race.best());
        assertNull(race.last());
        assertEquals(0, race.completed());
        assertTrue(Double.isNaN(race.optimal()));
        assertEquals(1, laps.size());
    }
    @Test void skippedSectorInvalidatesLap() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1));
        race.frame(frame(1, 0, 1));
        race.frame(frame(2, 6, 6));
        race.frame(frame(3, 0, 11));
        assertTrue(laps.isEmpty());
        assertEquals(RaceEngine.State.ARMED, race.state());
        assertTrue(notices.getLast().text().contains("missing sector"));
    }
    @Test void outOfOrderSectorsInvalidateLap() {
        Track track = sprint();
        race.newSession(new Track(track.id(), track.name(), track.world(), track.dimension(), 1,
                gate(0), List.of(new Gate(new Vec(20, 0, 3), 0, 4, 4), gate(5)), gate(10)));
        sprintRun(0, 1);
        assertTrue(laps.isEmpty());
        assertTrue(notices.stream().anyMatch(n -> n.text().contains("wrong sector order")));
    }
    @Test void teleportAndLongCaptureGapInvalidateActiveLap() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1));
        race.frame(frame(1, 0, 1));
        race.frame(frame(1.05, 0, 100));
        assertEquals(RaceEngine.State.ARMED, race.state());
        assertTrue(laps.isEmpty());
        assertTrue(notices.getLast().text().contains("teleport"));
        race.abort("Retry");
        race.frame(frame(4, 0, -1));
        race.frame(frame(5, 0, 1));
        race.frame(frame(10, 0, 6));
        assertEquals(RaceEngine.State.ARMED, race.state());
        assertTrue(laps.isEmpty());
    }
    @Test void circuitContinuesAtExactFinishCrossing() {
        Track track = new Track(UUID.randomUUID().toString(), "Circuit", "test-world", "minecraft:overworld", 1,
                gate(0), List.of(gate(10)), null);
        race.newSession(track);
        race.frame(frame(0, 0, -1));
        race.frame(frame(1, 0, 1));
        race.frame(frame(2, 0, 11));
        race.frame(frame(3, 10, 11));
        race.frame(frame(4, 10, -1));
        race.frame(frame(5, 0, -1));
        race.frame(frame(6, 0, 1));
        assertEquals(1, laps.size());
        assertEquals(5, laps.getFirst().duration(), 1e-9);
        assertEquals(RaceEngine.State.RUNNING, race.state());
        assertEquals(0.5, race.elapsed(), 1e-9);
        race.frame(frame(7, 0, 11));
        race.frame(frame(8, 10, 11));
        race.frame(frame(9, 10, -1));
        race.frame(frame(10, 0, -1));
        race.frame(frame(11, 0, 1));
        assertEquals(2, laps.size());
        assertEquals(5, laps.getLast().duration(), 1e-9);
    }
    @Test void invalidLapDoesNotUpdateSectorBests() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1));
        race.frame(frame(0.5, 0, 1));
        race.frame(frame(1, 0, 6));
        race.abort("Aborted");
        assertEquals(Double.POSITIVE_INFINITY, race.bestSector(0));
    }
    @Test void disarmedEngineCannotRecord() {
        sprintRun(0, 1);
        assertTrue(laps.isEmpty());
        assertEquals(RaceEngine.State.IDLE, race.state());
    }
    @Test void optimalCombinesBestSectorsFromDifferentCompletedLaps() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1));
        race.frame(frame(0.5, 0, 1));
        race.frame(frame(1, 0, 6));
        race.frame(frame(2, 0, 11));
        race.abort("Retry");
        race.frame(frame(10, 0, -1));
        race.frame(frame(10.5, 0, 1));
        race.frame(frame(11.5, 0, 6));
        race.frame(frame(12, 0, 11));
        assertEquals(2, laps.size());
        assertEquals(1.55, race.best().duration(), 1e-9);
        assertEquals(1.25, race.optimal(), 1e-9);
    }
    @Test void sectorsCompareWithBestLapRatherThanIndependentSectorRecord() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1)); race.frame(frame(0.5, 0, 0));
        race.frame(frame(1.5, 0, 5)); race.frame(frame(2.5, 0, 10));
        Lap bestLap = race.best();
        race.abort("Retry");
        race.frame(frame(10, 0, -1)); race.frame(frame(10.5, 0, 0));
        race.frame(frame(11, 0, 5)); race.frame(frame(12.5, 0, 9)); race.frame(frame(13, 0, 10));
        assertSame(bestLap, race.best());
        assertEquals(0.5, race.bestSector(0), 1e-9);
        assertEquals(1, race.referenceSector(0), 1e-9);
        race.abort("Retry");
        race.frame(frame(20, 0, -1)); race.frame(frame(20.5, 0, 0)); race.frame(frame(21.25, 0, 5));
        assertEquals(RaceEngine.NoticeKind.SECTOR, notices.getLast().kind());
        assertEquals(-0.25, notices.getLast().delta(), 1e-9);
        assertTrue(notices.getLast().record());
    }
    @Test void presentationRemainsHiddenUntilStartAndHidesOnAbort() {
        race.newSession(sprint());
        assertFalse(race.startedAttempt());
        race.frame(frame(0, 0, -1));
        assertFalse(race.startedAttempt());
        race.frame(frame(0.5, 0, 0));
        assertTrue(race.startedAttempt());
        race.frame(frame(1.5, 0, 5)); race.frame(frame(2.5, 0, 10));
        assertTrue(race.startedAttempt());
        assertNull(race.finishDelta());
        race.abort("Retry");
        assertFalse(race.startedAttempt());
    }
    @Test void firstLapHasNoSectorImprovementAgainstMissingReference() {
        race.newSession(sprint()); sprintRun(0, 1);
        var sectors = notices.stream().filter(n -> n.kind() == RaceEngine.NoticeKind.SECTOR).toList();
        assertEquals(2, sectors.size());
        assertTrue(sectors.stream().allMatch(n -> n.delta() == null && !n.record()));
    }
    private void assertReverseAbort() {
        assertEquals(RaceEngine.State.ARMED, race.state());
        assertFalse(race.startedAttempt());
        assertEquals(0, race.elapsed());
        assertTrue(race.currentSplits().isEmpty());
        assertNull(race.match());
        assertEquals("Lap invalidated: gate crossed backwards", notices.getLast().text());
        assertEquals(RaceEngine.NoticeKind.MESSAGE, notices.getLast().kind());
    }
    @Test void reversingThroughPassedSectorDiscardsAttemptAndKeepsRecords() {
        race.newSession(sprint()); sprintRun(0, 1);
        Lap saved = race.best(); double optimal = race.optimal();
        race.abort("Retry");
        race.frame(frame(10, 0, -1)); race.frame(frame(11, 0, 1)); race.frame(frame(12, 0, 6));
        race.frame(frame(13, 0, 4));
        assertReverseAbort();
        assertSame(saved, race.best()); assertSame(saved, race.last());
        assertEquals(optimal, race.optimal());
        assertEquals(1, race.completed()); assertEquals(1, laps.size());
        race.abort("Retry"); sprintRun(20, 0.5);
        assertEquals(2, laps.size());
    }
    @Test void reverseFinishInvalidatesBeforeExpectedSectors() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1)); race.frame(frame(1, 0, 1));
        race.frame(frame(2, 8, 11)); race.frame(frame(3, 0, 11)); race.frame(frame(4, 0, 9));
        assertReverseAbort(); assertTrue(laps.isEmpty());
    }
    @Test void reverseUnvisitedSectorAlsoInvalidates() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1)); race.frame(frame(1, 0, 1));
        race.frame(frame(2, 8, 7)); race.frame(frame(3, 0, 7)); race.frame(frame(4, 0, 4));
        assertReverseAbort(); assertTrue(laps.isEmpty());
    }
    @Test void reverseCircuitFinishDiscardsRatherThanStartingAnotherLap() {
        Track track = sprint();
        race.newSession(new Track(track.id(), track.name(), track.world(), track.dimension(), 1,
                gate(0), List.of(gate(5)), null));
        race.frame(frame(0, 0, -1)); race.frame(frame(1, 0, 1)); race.frame(frame(2, 0, -1));
        assertReverseAbort(); assertTrue(laps.isEmpty());
    }
    @Test void reverseStartNeverStartsAnArmedAttempt() {
        race.newSession(sprint());
        race.frame(frame(0, 0, 1)); race.frame(frame(1, 0, -1));
        assertEquals(RaceEngine.State.ARMED, race.state()); assertFalse(race.startedAttempt());
        assertTrue(notices.isEmpty()); assertTrue(laps.isEmpty());
        race.frame(frame(2, 0, 1));
        assertEquals(RaceEngine.State.RUNNING, race.state());
    }
    @Test void turningBackImmediatelyOnSectorPlaneInvalidates() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1)); race.frame(frame(1, 0, 1)); race.frame(frame(2, 0, 5));
        race.frame(frame(3, 0, 4));
        assertReverseAbort(); assertTrue(laps.isEmpty());
    }
    @Test void reverseOutsideGateBoundsDoesNotInvalidate() {
        race.newSession(sprint());
        race.frame(frame(0, 0, -1)); race.frame(frame(1, 0, 1)); race.frame(frame(2, 0, 6));
        race.frame(frame(3, 8, 6)); race.frame(frame(4, 8, 4));
        assertEquals(RaceEngine.State.RUNNING, race.state());
        race.frame(frame(5, 8, 6)); race.frame(frame(6, 0, 6)); race.frame(frame(7, 0, 11));
        assertEquals(1, laps.size());
    }
    @Test void reverseAbortStopsLaterForwardCrossingsInSameFrame() {
        Track track = sprint();
        race.newSession(new Track(track.id(), track.name(), track.world(), track.dimension(), 1,
                new Gate(new Vec(0, 0, 0), 180, 4, 4), List.of(gate(5)), gate(10)));
        race.frame(frame(0, 0, 2)); race.frame(frame(1, 0, -1));
        race.frame(frame(2, 8, -1)); race.frame(frame(3, 8, 6)); race.frame(frame(4, 0, 6));
        race.frame(frame(5, 0, -1));
        assertReverseAbort(); assertTrue(laps.isEmpty());
    }
}
