package dev.boattrainer.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Pure timing state machine. Frames carry a monotonic, pause-adjusted time in seconds. */
public final class RaceEngine {
    public static final String BACKWARDS_MESSAGE = "Lap invalidated: gate crossed backwards";
    public enum State { IDLE, ARMED, RUNNING }
    public enum NoticeKind { MESSAGE, SECTOR, LAP }
    public record Notice(String text, Double delta, boolean record, NoticeKind kind) {
        public Notice(String text, Double delta, boolean record) { this(text, delta, record, NoticeKind.MESSAGE); }
    }
    private record Crossing(int gate, double fraction, boolean reverse) { }
    private State state = State.IDLE;
    private Track track;
    private Sample previous;
    private double started, elapsed;
    private int nextSector;
    private final List<Double> splits = new ArrayList<>();
    private final List<Sample> samples = new ArrayList<>();
    private Lap best, last;
    private Lap lapReference;
    private boolean startedAttempt;
    private Double finishDelta;
    private int lapCount;
    private final ReferenceMatcher matcher = new ReferenceMatcher();
    private ReferenceMatcher.Match match;
    private final Consumer<Lap> onLap;
    private final Consumer<Notice> onNotice;

    public RaceEngine(Consumer<Lap> onLap, Consumer<Notice> onNotice) {
        this.onLap = onLap;
        this.onNotice = onNotice;
    }

    /** Restore the selected layout's durable record and history. The reference is frozen at each start. */
    public void selectTrack(Track selected, Lap record, Lap latest, int recordedLaps) {
        if (recordedLaps < 0 || selected == null && (record != null || latest != null || recordedLaps != 0))
            throw new IllegalArgumentException("Invalid record history");
        for (Lap lap : new Lap[] {record, latest}) if (lap != null && (selected == null
                || !lap.trackId().equals(selected.id()) || lap.revision() != selected.revision()
                || lap.splits().size() != selected.sectorCount()))
            throw new IllegalArgumentException("Record does not match track revision");
        track = selected;
        best = record;
        last = latest;
        lapCount = recordedLaps;
        state = selected == null ? State.IDLE : State.ARMED;
        resetRun();
    }
    private void resetRun() {
        startedAttempt = false;
        finishDelta = null;
        lapReference = null;
        previous = null;
        elapsed = 0;
        nextSector = 0;
        samples.clear();
        splits.clear();
        matcher.reset();
        match = null;
    }
    public void abort(String reason) {
        if (state == State.RUNNING) onNotice.accept(new Notice(reason, null, false));
        state = track == null ? State.IDLE : State.ARMED;
        resetRun();
    }

    public void frame(Sample frame) {
        if (track == null) return;
        if (previous == null) { previous = frame; return; }
        double dt = frame.time() - previous.time();
        if (dt <= 0) return;
        // Large corrections or long capture gaps cannot be distinguished from teleports.
        if (dt > 1.5 || previous.position().distance(frame.position()) > Math.max(24, (frame.speed() + previous.speed()) * dt * 2 + 4)) {
            abort("Lap invalidated: teleport or capture gap");
            previous = frame;
            return;
        }
        List<Crossing> crossings = new ArrayList<>();
        addCrossing(crossings, -1, track.start(), frame);
        for (int i = 0; i < track.sectors().size(); i++) addCrossing(crossings, i, track.sectors().get(i), frame);
        if (!track.circuit()) addCrossing(crossings, track.sectors().size(), track.finish(), frame);
        crossings.sort(Comparator.comparingDouble(Crossing::fraction));
        for (Crossing crossing : crossings) {
            if (crossing.reverse()) {
                if (state == State.RUNNING) {
                    invalidate(BACKWARDS_MESSAGE);
                    break; // Do not restart at another gate later in the same frame.
                }
                continue;
            }
            double time = previous.time() + dt * crossing.fraction();
            Sample hit = previous.interpolate(frame, crossing.fraction(), time);
            if (state == State.ARMED) {
                if (crossing.gate() == -1) begin(time, hit);
                continue;
            }
            if (state != State.RUNNING) continue;
            boolean finish = track.circuit() ? crossing.gate() == -1 : crossing.gate() == track.sectors().size();
            if (finish) {
                if (nextSector != track.sectors().size()) {
                    invalidate("Lap invalidated: missing sector gate");
                } else if (time - started < 0.25) {
                    invalidate("Lap invalidated: course is too short");
                } else {
                    complete(time, hit);
                }
                if (track.circuit()) begin(time, hit);
            } else if (crossing.gate() == nextSector) {
                double split = time - started;
                splits.add(split);
                double sectorTime = split - (nextSector == 0 ? 0 : splits.get(nextSector - 1));
                double reference = lapReference == null ? Double.NaN : lapReference.sectorTime(nextSector);
                onNotice.accept(new Notice("Sector " + (nextSector + 1),
                        Double.isFinite(reference) ? sectorTime - reference : null,
                        Double.isFinite(reference) && sectorTime < reference, NoticeKind.SECTOR));
                nextSector++;
                matcher.reset();
            } else if (crossing.gate() >= 0) {
                invalidate("Lap invalidated: wrong sector order");
            }
        }
        if (state == State.RUNNING) {
            elapsed = frame.time() - started;
            if (samples.size() >= 36_000 || elapsed > 1800) {
                invalidate("Lap invalidated: 30 minute recording limit");
            } else {
                addSample(frame.at(elapsed));
                match = matcher.match(lapReference, frame.position(), nextSector, elapsed);
            }
        }
        previous = frame;
    }

    private void invalidate(String message) {
        startedAttempt = false;
        state = State.ARMED;
        samples.clear();
        splits.clear();
        nextSector = 0;
        elapsed = 0;
        match = null;
        onNotice.accept(new Notice(message, null, false));
    }
    private void addCrossing(List<Crossing> crossings, int index, Gate gate, Sample frame) {
        double fraction = gate.crossing(previous.position(), frame.position());
        if (Double.isFinite(fraction)) crossings.add(new Crossing(index, fraction, false));
        double reverse = gate.reverseCrossing(previous.position(), frame.position());
        if (Double.isFinite(reverse)) crossings.add(new Crossing(index, reverse, true));
    }
    private void begin(double time, Sample hit) {
        startedAttempt = true;
        finishDelta = null;
        lapReference = best;
        state = State.RUNNING;
        started = time;
        elapsed = 0;
        nextSector = 0;
        splits.clear();
        samples.clear();
        samples.add(hit.at(0));
        matcher.reset();
        match = null;
    }
    private void addSample(Sample sample) {
        if (samples.isEmpty() || sample.time() > samples.getLast().time() + 1e-9) samples.add(sample);
    }
    private void complete(double time, Sample hit) {
        double duration = time - started;
        splits.add(duration);
        addSample(hit.at(duration));
        Lap lap = new Lap(UUID.randomUUID().toString(), track.id(), track.revision(), System.currentTimeMillis(),
                duration, splits, samples);
        Double delta = lapReference == null ? null : duration - lapReference.duration();
        finishDelta = delta;
        boolean record = best == null || duration < best.duration();
        int finalSector = track.sectorCount() - 1;
        double finalTime = lap.sectorTime(finalSector);
        double referenceSector = lapReference == null ? Double.NaN : lapReference.sectorTime(finalSector);
        onNotice.accept(new Notice("Sector " + (finalSector + 1),
                Double.isFinite(referenceSector) ? finalTime - referenceSector : null,
                Double.isFinite(referenceSector) && finalTime < referenceSector, NoticeKind.SECTOR));
        if (record) best = lap;
        last = lap;
        lapCount++;
        onLap.accept(lap);
        onNotice.accept(new Notice(record ? "All-time record: " + Formats.time(duration) : "Lap: " + Formats.time(duration), delta, record, NoticeKind.LAP));
        state = State.ARMED;
        elapsed = duration;
        match = null;
    }

    public State state() { return state; }
    public boolean startedAttempt() { return startedAttempt; }
    public Double finishDelta() { return finishDelta; }
    public double referenceSector(int index) { return best == null ? Double.NaN : best.sectorTime(index); }
    public Track track() { return track; }
    public Lap best() { return best; }
    public Lap last() { return last; }
    public double elapsed() { return elapsed; }
    public int nextSector() { return nextSector; }
    public int lapCount() { return lapCount; }
    public List<Double> currentSplits() { return List.copyOf(splits); }
    public ReferenceMatcher.Match match() { return match; }
}
