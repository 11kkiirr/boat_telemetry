package dev.boattrainer.core;

/** Sector-bounded, locally continuous spatial matching avoids jumps across nearby hairpins. */
public final class ReferenceMatcher {
    private int cursor;
    private int lastSector = -1;
    private Lap reference;
    private Vec lastPosition;

    public void reset() { cursor = 0; lastSector = -1; reference = null; lastPosition = null; }

    public Match match(Lap best, Vec position, int sector, double elapsed) {
        if (best == null || sector >= best.splits().size()) return null;
        double start = sector == 0 ? 0 : best.splits().get(sector - 1);
        double end = best.splits().get(sector);
        var samples = best.samples();
        if (reference != best || lastSector != sector) {
            cursor = 0;
            while (cursor + 1 < samples.size() && samples.get(cursor + 1).time() < start) cursor++;
            reference = best;
            lastSector = sector;
            lastPosition = null;
        }
        double moveX = lastPosition == null ? 0 : position.x() - lastPosition.x();
        double moveZ = lastPosition == null ? 0 : position.z() - lastPosition.z();
        double moveLength = Math.hypot(moveX, moveZ);
        double nearest = Double.POSITIVE_INFINITY, matchedTime = 0;
        int chosen = cursor;
        for (int i = Math.max(0, cursor - 4); i < Math.min(samples.size() - 1, cursor + 121); i++) {
            Sample a = samples.get(i), b = samples.get(i + 1);
            if (b.time() < start || a.time() > end) continue;
            double dx = b.position().x() - a.position().x(), dz = b.position().z() - a.position().z();
            double lengthSq = dx * dx + dz * dz;
            // Opposite lanes at a hairpin may be closer than the reference racing line.
            if (moveLength > 0.1 && lengthSq > 0.01 && (dx * moveX + dz * moveZ) / Math.sqrt(lengthSq) / moveLength < -0.25)
                continue;
            double t = lengthSq < 1e-9 ? 0 : Math.clamp(((position.x() - a.position().x()) * dx
                    + (position.z() - a.position().z()) * dz) / lengthSq, 0, 1);
            Vec point = a.position().lerp(b.position(), t);
            double distance = position.distance(point);
            if (distance < nearest) {
                nearest = distance;
                matchedTime = Math.clamp(a.time() + (b.time() - a.time()) * t, start, end);
                chosen = i;
            }
        }
        lastPosition = position;
        if (nearest > 12) return null;
        cursor = Math.max(cursor, chosen);
        return new Match(elapsed - matchedTime, matchedTime / best.duration(), nearest);
    }

    public record Match(double delta, double progress, double lineDistance) { }
}
