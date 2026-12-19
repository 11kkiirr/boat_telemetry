package dev.boattrainer.core;

public final class Settings {
    public int schemaVersion = 1;
    public boolean hud = true;
    public boolean racingLine = true;
    public boolean ghost = true;
    public boolean gateMarkers = true;
    public boolean sounds = true;
    public boolean kmh = true;
    public boolean hudRight = true;
    public double gateWidth = 16;
    public double gateHeight = 8;

    public void validate() {
        if (schemaVersion != 1) throw new IllegalArgumentException("Unsupported settings schema");
        if (!Double.isFinite(gateWidth) || gateWidth < 1 || gateWidth > 128) gateWidth = 16;
        if (!Double.isFinite(gateHeight) || gateHeight < 1 || gateHeight > 64) gateHeight = 8;
    }
    public double speed(double mps) { return kmh ? mps * 3.6 : mps; }
    public String unit() { return kmh ? "km/h" : "m/s"; }
}
