package dev.boattrainer.core;

import java.util.ArrayList;
import java.util.List;

/** Joined world-space strips, colored by geometric curvature rather than boat steering inputs. */
public final class RibbonGeometry {
    private RibbonGeometry() { }
    public record Strip(Vec leftA, Vec rightA, Vec rightB, Vec leftB, int color, Vec center) { }

    public static List<Strip> build(Lap lap, double width) {
        if (lap == null || !Double.isFinite(width) || width <= 0) return List.of();
        List<Vec> path = new ArrayList<>();
        for (Sample sample : lap.samples()) {
            if (path.isEmpty() || path.getLast().horizontalDistance(sample.position()) >= 0.6) path.add(sample.position());
        }
        Vec finish = lap.samples().getLast().position();
        if (!path.isEmpty() && path.getLast().horizontalDistance(finish) > 0.01) path.add(finish);
        if (path.size() < 2) return List.of();
        Vec[] left = new Vec[path.size()], right = new Vec[path.size()];
        double[] curvature = new double[path.size()];
        for (int i = 0; i < path.size(); i++) {
            Vec p = path.get(i), before = path.get(Math.max(0, i - 1)), after = path.get(Math.min(path.size() - 1, i + 1));
            double dx = after.x() - before.x(), dz = after.z() - before.z(), length = Math.hypot(dx, dz);
            if (length < 1e-6) { dx = p.x() - before.x(); dz = p.z() - before.z(); length = Math.hypot(dx, dz); }
            double nx = length < 1e-6 ? 1 : -dz / length, nz = length < 1e-6 ? 0 : dx / length;
            // A single shared edge at each sample eliminates cracks between adjacent strips.
            left[i] = new Vec(p.x() + nx * width / 2, p.y() + 0.08, p.z() + nz * width / 2);
            right[i] = new Vec(p.x() - nx * width / 2, p.y() + 0.08, p.z() - nz * width / 2);
            double a = before.horizontalDistance(p), b = p.horizontalDistance(after);
            if (a > 0.01 && b > 0.01) {
                double dot = ((p.x() - before.x()) * (after.x() - p.x()) + (p.z() - before.z()) * (after.z() - p.z())) / (a * b);
                curvature[i] = Math.acos(Math.clamp(dot, -1, 1)) / ((a + b) / 2);
            }
        }
        List<Strip> strips = new ArrayList<>();
        for (int i = 1; i < path.size(); i++) {
            double bend = Math.max(curvature[i - 1], curvature[i]);
            strips.add(new Strip(left[i - 1], right[i - 1], right[i], left[i], bendColor(bend), path.get(i - 1).lerp(path.get(i), 0.5)));
        }
        return List.copyOf(strips);
    }
    public static int bendColor(double radiansPerBlock) {
        double t = Math.clamp(radiansPerBlock / 0.14, 0, 1);
        return t < 0.5 ? blend(0xB84BDFC4, 0xD4FFD078, t * 2) : blend(0xD4FFD078, 0xE8FF796A, (t - 0.5) * 2);
    }
    private static int blend(int a, int b, double t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8)
            result |= (int) Math.round(((a >>> shift) & 255) * (1 - t) + ((b >>> shift) & 255) * t) << shift;
        return result;
    }
}
