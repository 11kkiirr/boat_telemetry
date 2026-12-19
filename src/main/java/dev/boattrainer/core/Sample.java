package dev.boattrainer.core;

public record Sample(double time, Vec position, double speed, double yaw, double drift,
                     double yawRate, boolean left, boolean right, boolean forward,
                     boolean backward, boolean collision) {
    public Sample at(double newTime) {
        return new Sample(newTime, position, speed, yaw, drift, yawRate, left, right, forward, backward, collision);
    }
    public Sample interpolate(Sample other, double fraction, double newTime) {
        return new Sample(newTime, position.lerp(other.position, fraction),
                speed + (other.speed - speed) * fraction, yaw, drift, yawRate,
                left, right, forward, backward, collision || other.collision);
    }
}
