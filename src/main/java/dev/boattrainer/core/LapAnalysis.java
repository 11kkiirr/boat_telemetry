package dev.boattrainer.core;

import java.util.ArrayList;
import java.util.List;

public final class LapAnalysis {
    private LapAnalysis() { }
    public record Corner(double start, double end, double entrySpeed, double minimumSpeed,
                         double exitSpeed, double averageSpeed, boolean left) { }

    /** Merge brief steering gaps, then reject turns shorter than a quarter second. */
    public static List<Corner> corners(Lap lap) {
        List<Corner> result = new ArrayList<>();
        int start = -1, lastTurning = -1;
        var samples = lap.samples();
        for (int i = 0; i <= samples.size(); i++) {
            boolean turning = i < samples.size() && Math.abs(samples.get(i).yawRate()) >= 15;
            if (turning) {
                if (start == -1) start = i;
                lastTurning = i;
            }
            boolean finish = start >= 0 && (i == samples.size() || !turning
                    && samples.get(i).time() - samples.get(lastTurning).time() > 0.25);
            if (finish) {
                Sample first = samples.get(start), last = samples.get(lastTurning);
                if (last.time() - first.time() >= 0.25) {
                    double min = Double.POSITIVE_INFINITY, speedIntegral = 0, headingChange = 0;
                    for (int j = start; j <= lastTurning; j++) {
                        Sample sample = samples.get(j);
                        min = Math.min(min, sample.speed());
                        if (j > start) {
                            double dt = sample.time() - samples.get(j - 1).time();
                            speedIntegral += (sample.speed() + samples.get(j - 1).speed()) * 0.5 * dt;
                            headingChange += sample.yawRate() * dt;
                        }
                    }
                    result.add(new Corner(first.time(), last.time(), first.speed(), min, last.speed(),
                            speedIntegral / (last.time() - first.time()), headingChange < 0));
                }
                start = lastTurning = -1;
            }
        }
        return List.copyOf(result);
    }
    public static double consistency(List<Lap> laps) {
        if (laps.size() < 2) return Double.NaN;
        var values = laps.stream().limit(10).mapToDouble(Lap::duration).toArray();
        double mean = java.util.Arrays.stream(values).average().orElse(0);
        double sum = 0;
        for (double value : values) sum += (value - mean) * (value - mean);
        return Math.sqrt(sum / values.length);
    }
}
