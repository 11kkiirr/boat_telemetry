package dev.boattrainer.core;

/** A finite vertical plane. The normal points in the permitted driving direction. */
public record Gate(Vec center, double yaw, double width, double height) {
    public Gate {
        if (center == null || !Double.isFinite(yaw) || !Double.isFinite(width) || !Double.isFinite(height)
                || width < 1 || width > 128 || height < 1 || height > 64)
            throw new IllegalArgumentException("Invalid gate geometry");
    }
    public double nx() { return -Math.sin(Math.toRadians(yaw)); }
    public double nz() { return Math.cos(Math.toRadians(yaw)); }
    public double side(Vec p) { return (p.x() - center.x()) * nx() + (p.z() - center.z()) * nz(); }

    /** Returns the exact crossing fraction in [0, 1], or NaN when no forward crossing occurred. */
    public double crossing(Vec from, Vec to) {
        return crossing(from, to, false);
    }
    /** Reverse crossings include leaving the plane backwards after touching it on a forward tick. */
    public double reverseCrossing(Vec from, Vec to) {
        return crossing(from, to, true);
    }
    private double crossing(Vec from, Vec to, boolean reverse) {
        double a = side(from), b = side(to);
        if (!(reverse ? a >= 0 && b < 0 : a < 0 && b >= 0)) return Double.NaN;
        double t = -a / (b - a);
        Vec hit = from.lerp(to, t);
        double lateral = (hit.x() - center.x()) * nz() - (hit.z() - center.z()) * nx();
        return Math.abs(lateral) <= width / 2 && Math.abs(hit.y() - center.y()) <= height / 2
                ? t : Double.NaN;
    }
    public Vec edge(double offset) {
        return new Vec(center.x() + nz() * offset, center.y(), center.z() - nx() * offset);
    }
}
