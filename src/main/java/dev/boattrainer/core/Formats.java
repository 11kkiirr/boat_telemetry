package dev.boattrainer.core;

import java.util.Locale;

public final class Formats {
    private Formats() { }
    public static String time(double seconds) {
        if (!Double.isFinite(seconds)) return "--:--.---";
        long millis = Math.max(0, Math.round(seconds * 1000));
        return String.format(Locale.ROOT, "%d:%02d.%03d", millis / 60000, (millis / 1000) % 60, millis % 1000);
    }
    public static String delta(double seconds) {
        return Double.isFinite(seconds) ? String.format(Locale.ROOT, "%+.3f", seconds) : "--.---";
    }
    public static String number(double number) {
        return Double.isFinite(number) ? String.format(Locale.ROOT, "%.1f", number) : "--";
    }
}
