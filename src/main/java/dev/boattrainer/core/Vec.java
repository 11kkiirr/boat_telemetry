package dev.boattrainer.core;

public record Vec(double x, double y, double z) {
    public Vec {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
            throw new IllegalArgumentException("Position must be finite");
    }
    public Vec lerp(Vec other, double t) {
        return new Vec(x + (other.x - x) * t, y + (other.y - y) * t, z + (other.z - z) * t);
    }
    public double distance(Vec other) {
        return Math.sqrt(Math.pow(x - other.x, 2) + Math.pow(y - other.y, 2) + Math.pow(z - other.z, 2));
    }
    public double horizontalDistance(Vec other) { return Math.hypot(x - other.x, z - other.z); }
}
