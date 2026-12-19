package dev.boattrainer.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class Fixtures {
    static Gate gate(double z) { return new Gate(new Vec(0, 0, z), 0, 4, 4); }
    static Track sprint() {
        return new Track(UUID.randomUUID().toString(), "Test sprint", "test-world", "minecraft:overworld", 1,
                gate(0), List.of(gate(5)), gate(10));
    }
    static Sample frame(double time, double x, double z) {
        return new Sample(time, new Vec(x, 0, z), 10, 0, 0, 0, false, false, true, false, false);
    }
    static Lap lap(Track track, double duration) {
        List<Sample> samples = new ArrayList<>();
        for (int i = 0; i <= 40; i++) samples.add(new Sample(duration * i / 40, new Vec(0, 0, i / 4.0),
                10 / duration, 0, 0, i >= 10 && i <= 25 ? 30 : 0, false, true, true, false, i >= 20 && i <= 22));
        return new Lap(UUID.randomUUID().toString(), track.id(), track.revision(), System.currentTimeMillis(), duration,
                List.of(duration / 2, duration), samples);
    }
}
