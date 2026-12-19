package dev.boattrainer.client;

import dev.boattrainer.core.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Charts {
    public static final int CYAN = 0xFF51D9ED, GREEN = 0xFF44E6BC, RED = 0xFFFF8B8B;
    private Charts() { }
    public static void line(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        int count = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (count == 0) { g.fill(x1, y1, x1 + 1, y1 + 1, color); return; }
        for (int i = 0; i <= count; i++) {
            int x = x1 + (x2 - x1) * i / count, y = y1 + (y2 - y1) * i / count;
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
    public static int speedColor(double speed, double max) {
        double t = Math.clamp(speed / Math.max(1, max), 0, 1);
        return 0xFF000000 | ((int) (255 - 187 * t) << 16) | ((int) (110 + 120 * t) << 8) | (int) (105 + 83 * t);
    }
    public static final class MapView {
        private final Track track;
        private final Lap lap, reference;
        private final List<Sample> points, referencePoints;
        private double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        private double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        private final double maxSpeed;
        public MapView(Track track, Lap lap, Lap reference) {
            this.track = track;
            this.lap = lap;
            this.reference = reference;
            points = reduced(lap);
            referencePoints = reduced(reference);
            maxSpeed = lap == null ? 1 : lap.maxSpeed();
            points.forEach(s -> include(s.position()));
            referencePoints.forEach(s -> include(s.position()));
            if (track != null) {
                includeGate(track.start());
                track.sectors().forEach(this::includeGate);
                if (!track.circuit()) includeGate(track.finish());
            }
            if (!Double.isFinite(minX)) { minX = minZ = 0; maxX = maxZ = 10; }
        }
        private void includeGate(Gate gate) { include(gate.edge(-gate.width() / 2)); include(gate.edge(gate.width() / 2)); }
        private void include(Vec point) {
            minX = Math.min(minX, point.x()); maxX = Math.max(maxX, point.x());
            minZ = Math.min(minZ, point.z()); maxZ = Math.max(maxZ, point.z());
        }
        private static List<Sample> reduced(Lap lap) {
            if (lap == null) return List.of();
            List<Sample> list = new ArrayList<>();
            int step = Math.max(1, lap.samples().size() / 1000);
            for (int i = 0; i < lap.samples().size(); i += step) list.add(lap.samples().get(i));
            if (list.getLast() != lap.samples().getLast()) list.add(lap.samples().getLast());
            return list;
        }
        public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, double playhead, Vec current) {
            g.enableScissor(x, y, x + w, y + h);
            g.fill(x, y, x + w, y + h, 0xFF0B1420);
            for (int i = 1; i < 4; i++) {
                g.horizontalLine(x, x + w - 1, y + h * i / 4, 0xFF162334);
                g.verticalLine(x + w * i / 4, y, y + h - 1, 0xFF162334);
            }
            double scale = Math.min((w - 24) / Math.max(1, maxX - minX), (h - 24) / Math.max(1, maxZ - minZ));
            double cx = (minX + maxX) / 2, cz = (minZ + maxZ) / 2;
            Projection p = new Projection(x + w / 2, y + h / 2, cx, cz, scale);
            path(g, referencePoints, p, false);
            path(g, points, p, true);
            if (track != null) {
                gate(g, track.start(), "S", p, GREEN);
                for (int i = 0; i < track.sectors().size(); i++) gate(g, track.sectors().get(i), "" + (i + 1), p, 0xFFFFC76A);
                if (!track.circuit()) gate(g, track.finish(), "F", p, GREEN);
            }
            if (lap != null) dot(g, p, lap.atTime(playhead * lap.duration()).position(), 0xFFFFFFFF);
            if (reference != null && reference != lap) dot(g, p, reference.atTime(playhead * reference.duration()).position(), CYAN);
            if (current != null) dot(g, p, current, 0xFFFFFFFF);
            g.text(Minecraft.getInstance().font, "N ^", x + 5, y + 5, 0xFF8DA5BD);
            g.disableScissor();
        }
        private void path(GuiGraphicsExtractor g, List<Sample> path, Projection p, boolean heat) {
            for (int i = 1; i < path.size(); i++) {
                Vec a = path.get(i - 1).position(), b = path.get(i).position();
                line(g, p.x(a), p.y(a), p.x(b), p.y(b), heat ? speedColor(path.get(i).speed(), maxSpeed) : CYAN);
            }
        }
        private void gate(GuiGraphicsExtractor g, Gate gate, String label, Projection p, int color) {
            Vec a = gate.edge(-gate.width() / 2), b = gate.edge(gate.width() / 2), c = gate.center();
            line(g, p.x(a), p.y(a), p.x(b), p.y(b), color);
            g.text(Minecraft.getInstance().font, label, p.x(c) + 3, p.y(c) - 8, color);
        }
        private void dot(GuiGraphicsExtractor g, Projection p, Vec pos, int color) {
            int x = p.x(pos), y = p.y(pos);
            g.fill(x - 2, y - 2, x + 3, y + 3, color);
        }
    }
    private record Projection(int centerX, int centerY, double worldX, double worldZ, double scale) {
        int x(Vec p) { return centerX + (int) Math.round((p.x() - worldX) * scale); }
        int y(Vec p) { return centerY + (int) Math.round((p.z() - worldZ) * scale); }
    }
    public static void speedGraph(GuiGraphicsExtractor g, Lap lap, Lap reference, Settings settings,
                                  int x, int y, int w, int h, double playhead, double maximum) {
        g.fill(x, y, x + w, y + h, 0xFF0B1420);
        for (int i = 1; i < 4; i++) g.horizontalLine(x, x + w - 1, y + h * i / 4, 0xFF233247);
        graphPath(g, reference, x, y, w, h, maximum, CYAN);
        graphPath(g, lap, x, y, w, h, maximum, GREEN);
        if (lap != null) for (double split : lap.splits()) {
            int sx = x + (int) ((w - 1) * split / lap.duration());
            g.verticalLine(sx, y, y + h - 1, 0xFF6A5841);
        }
        int px = x + (int) ((w - 1) * playhead);
        g.verticalLine(px, y, y + h - 1, 0xFFFFFFFF);
        g.text(Minecraft.getInstance().font, Formats.number(settings.speed(maximum)) + " " + settings.unit(), x + 4, y + 3, 0xFF8DA5BD);
    }
    private static void graphPath(GuiGraphicsExtractor g, Lap lap, int x, int y, int w, int h, double max, int color) {
        if (lap == null) return;
        int previousY = y + h - 1;
        for (int px = 0; px < w; px++) {
            double value = lap.atTime(lap.duration() * px / Math.max(1, w - 1)).speed();
            int py = y + h - 1 - (int) (Math.clamp(value / Math.max(1, max), 0, 1) * (h - 12));
            if (px > 0) line(g, x + px - 1, previousY, x + px, py, color);
            previousY = py;
        }
    }
}
