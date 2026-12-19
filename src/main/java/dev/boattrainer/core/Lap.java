package dev.boattrainer.core;

import java.util.List;
import java.util.UUID;

public record Lap(String id, String trackId, int revision, long recordedAt, double duration,
                  List<Double> splits, List<Sample> samples) {
    public Lap {
        UUID.fromString(id);
        UUID.fromString(trackId);
        splits = List.copyOf(splits);
        samples = List.copyOf(samples);
        if (!Double.isFinite(duration) || duration <= 0 || revision < 1 || splits.isEmpty() || samples.size() < 2)
            throw new IllegalArgumentException("Invalid lap");
        double last = 0;
        for (double split : splits) {
            if (!Double.isFinite(split) || split <= last || split > duration + 0.000001)
                throw new IllegalArgumentException("Invalid split order");
            last = split;
        }
        if (Math.abs(last - duration) > 0.000001) throw new IllegalArgumentException("Missing finish split");
        last = -1;
        for (Sample sample : samples) {
            if (sample == null || sample.position() == null || !Double.isFinite(sample.time())
                    || sample.time() < last || sample.time() < 0 || sample.time() > duration + 0.000001
                    || !Double.isFinite(sample.speed()) || sample.speed() < 0
                    || !Double.isFinite(sample.yaw()) || !Double.isFinite(sample.drift()) || !Double.isFinite(sample.yawRate()))
                throw new IllegalArgumentException("Invalid telemetry sample");
            last = sample.time();
        }
        if (samples.getFirst().time() != 0 || Math.abs(last - duration) > 0.000001)
            throw new IllegalArgumentException("Telemetry must cover the entire lap");
    }
    public double sectorTime(int index) { return splits.get(index) - (index == 0 ? 0 : splits.get(index - 1)); }
    public double distance() {
        double sum = 0;
        for (int i = 1; i < samples.size(); i++) sum += samples.get(i - 1).position().horizontalDistance(samples.get(i).position());
        return sum;
    }
    public double averageSpeed() { return distance() / duration; }
    public double maxSpeed() { return samples.stream().mapToDouble(Sample::speed).max().orElse(0); }
    /** Time weighted speed in turns; a turn means absolute heading rate of at least 15 degrees/s. */
    public double cornerSpeed() {
        double weighted = 0, time = 0;
        for (int i = 1; i < samples.size(); i++) {
            Sample s = samples.get(i);
            if (Math.abs(s.yawRate()) >= 15) {
                double dt = s.time() - samples.get(i - 1).time();
                weighted += s.speed() * dt;
                time += dt;
            }
        }
        return time == 0 ? Double.NaN : weighted / time;
    }
    public int collisionEvents() {
        int count = 0;
        boolean previous = false;
        for (Sample s : samples) {
            if (s.collision() && !previous) count++;
            previous = s.collision();
        }
        return count;
    }
    public Sample atTime(double time) {
        int low = 0, high = samples.size() - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (samples.get(mid).time() < time) low = mid + 1; else high = mid;
        }
        if (low == 0) return samples.getFirst();
        Sample a = samples.get(low - 1), b = samples.get(low);
        return a.interpolate(b, Math.clamp((time - a.time()) / Math.max(1e-9, b.time() - a.time()), 0, 1), time);
    }
}
