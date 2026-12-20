package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import dev.boattrainer.core.*;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Antialiased, cached chart surfaces with cheap independent cursor/marker overlays. */
public final class Charts {
    public static final int CYAN = 0xFF51D9ED, GREEN = 0xFF44E6BC, RED = 0xFFFF8B8B;
    private Charts() { }
    public static int rasterBuilds() { return ChartTexture.BUILDS.get(); }
    public static int speedColor(double speed, double max) {
        double t = Math.clamp(speed / Math.max(1, max), 0, 1);
        return 0xFF000000 | ((int) (255 - 187 * t) << 16) | ((int) (110 + 120 * t) << 8) | (int) (105 + 83 * t);
    }
    private static void background(Graphics2D g, int w, int h) {
        g.setColor(new Color(0xFF0B1420, true)); g.fillRect(0, 0, w, h);
        g.setColor(new Color(0xFF1B2A3B, true)); g.setStroke(new BasicStroke(0.6f));
        for (int i = 1; i < 4; i++) { g.draw(new Line2D.Double(0, h * i / 4.0, w, h * i / 4.0)); g.draw(new Line2D.Double(w * i / 4.0, 0, w * i / 4.0, h)); }
    }
    public static final class MapView implements AutoCloseable {
        private final Track track;
        private final Lap lap, reference;
        private final List<Sample> points, referencePoints;
        private final ChartTexture texture = new ChartTexture();
        private double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        private double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        private final double maxSpeed;
        private double zoom = 1, panX, panY;
        private long revision;
        public MapView(Track track, Lap lap, Lap reference) {
            this.track = track; this.lap = lap; this.reference = reference;
            points = reduced(lap); referencePoints = reduced(reference);
            maxSpeed = lap == null ? 1 : lap.maxSpeed();
            points.forEach(s -> include(s.position())); referencePoints.forEach(s -> include(s.position()));
            if (track != null) {
                includeGate(track.start()); track.sectors().forEach(this::includeGate);
                if (!track.circuit()) includeGate(track.finish());
            }
            if (!Double.isFinite(minX)) { minX = minZ = 0; maxX = maxZ = 10; }
        }
        private void includeGate(Gate gate) { include(gate.edge(-gate.width() / 2)); include(gate.edge(gate.width() / 2)); }
        private void include(Vec p) { minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x()); minZ = Math.min(minZ, p.z()); maxZ = Math.max(maxZ, p.z()); }
        private static List<Sample> reduced(Lap lap) {
            if (lap == null) return List.of();
            List<Sample> list = new ArrayList<>();
            int step = Math.max(1, (int) Math.ceil(lap.samples().size() / 1600.0));
            for (int i = 0; i < lap.samples().size(); i += step) list.add(lap.samples().get(i));
            if (list.getLast() != lap.samples().getLast()) list.add(lap.samples().getLast());
            return List.copyOf(list);
        }
        private Projection projection(int w, int h) {
            double scale = Math.min((w - 24) / Math.max(1, maxX - minX), (h - 20) / Math.max(1, maxZ - minZ)) * zoom;
            return new Projection(w / 2.0 + panX, h / 2.0 + panY, (minX + maxX) / 2, (minZ + maxZ) / 2, scale);
        }
        public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, double playhead, Vec current) {
            Projection p = projection(w, h);
            texture.draw(g, x, y, w, h, revision, raster -> paint(raster, p, w, h));
            g.enableScissor(x, y, x + w, y + h);
            if (track != null) {
                label(g, p, track.start(), tr("map.start"), x, y, GREEN);
                for (int i = 0; i < track.sectors().size(); i++) label(g, p, track.sectors().get(i), "" + (i + 1), x, y, 0xFFFFC76A);
                if (!track.circuit()) label(g, p, track.finish(), tr("map.finish"), x, y, GREEN);
            }
            if (lap != null) dot(g, p, lap.atTime(playhead * lap.duration()).position(), x, y, 0xFFFFFFFF);
            if (reference != null && reference != lap) dot(g, p, reference.atTime(playhead * reference.duration()).position(), x, y, CYAN);
            if (current != null) dot(g, p, current, x, y, 0xFFFFFFFF);
            g.text(Minecraft.getInstance().font, tr("map.north"), x + 6, y + 6, 0xFF8DA5BD);
            g.disableScissor();
        }
        private void paint(Graphics2D g, Projection p, int w, int h) {
            background(g, w, h);
            path(g, referencePoints, p, false); path(g, points, p, true);
            if (track != null) {
                gate(g, track.start(), p, GREEN);
                for (Gate gate : track.sectors()) gate(g, gate, p, 0xFFFFC76A);
                if (!track.circuit()) gate(g, track.finish(), p, GREEN);
            }
        }
        private void path(Graphics2D g, List<Sample> path, Projection p, boolean heat) {
            g.setStroke(new BasicStroke(heat ? 1.7f : 1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (!heat) {
                Path2D.Double curve = new Path2D.Double();
                for (int i = 0; i < path.size(); i++) {
                    Vec point = path.get(i).position();
                    if (i == 0) curve.moveTo(p.x(point), p.y(point)); else curve.lineTo(p.x(point), p.y(point));
                }
                g.setColor(new Color(CYAN, true)); g.draw(curve);
            } else for (int i = 1; i < path.size(); i++) {
                Vec a = path.get(i - 1).position(), b = path.get(i).position();
                g.setColor(new Color(speedColor(path.get(i).speed(), maxSpeed), true));
                g.draw(new Line2D.Double(p.x(a), p.y(a), p.x(b), p.y(b)));
            }
        }
        private static void gate(Graphics2D g, Gate gate, Projection p, int color) {
            Vec a = gate.edge(-gate.width() / 2), b = gate.edge(gate.width() / 2);
            g.setStroke(new BasicStroke(1.4f)); g.setColor(new Color(color, true));
            g.draw(new Line2D.Double(p.x(a), p.y(a), p.x(b), p.y(b)));
        }
        private static void label(GuiGraphicsExtractor g, Projection p, Gate gate, String label, int x, int y, int color) {
            g.text(Minecraft.getInstance().font, label, x + (int) p.x(gate.center()) + 4, y + (int) p.y(gate.center()) - 10, color);
        }
        private static void dot(GuiGraphicsExtractor g, Projection p, Vec pos, int x, int y, int color) {
            int px = x + (int) Math.round(p.x(pos)), py = y + (int) Math.round(p.y(pos));
            g.fill(px - 2, py - 2, px + 3, py + 3, 0xFF0B1420); g.fill(px - 1, py - 1, px + 2, py + 2, color);
        }
        public void zoom(double amount, double cursorX, double cursorY, int w, int h) {
            double previous = zoom;
            zoom = Math.clamp(zoom * Math.pow(1.2, amount), 1, 16);
            double ratio = zoom / previous;
            panX = cursorX - w / 2.0 - (cursorX - w / 2.0 - panX) * ratio;
            panY = cursorY - h / 2.0 - (cursorY - h / 2.0 - panY) * ratio;
            if (zoom == 1) panX = panY = 0;
            revision++;
        }
        public void pan(double dx, double dy) { panX += dx; panY += dy; revision++; }
        public void reset() { zoom = 1; panX = panY = 0; revision++; }
        @Override public void close() { texture.close(); }
    }
    private record Projection(double centerX, double centerY, double worldX, double worldZ, double scale) {
        double x(Vec p) { return centerX + (p.x() - worldX) * scale; }
        double y(Vec p) { return centerY + (p.z() - worldZ) * scale; }
    }
    public static final class SpeedView implements AutoCloseable {
        private final Lap lap, reference;
        private final ChartTexture texture = new ChartTexture();
        private final double maximum;
        public SpeedView(Lap lap, Lap reference) {
            this.lap = lap; this.reference = reference;
            maximum = Math.max(lap == null ? 0 : lap.maxSpeed(), reference == null ? 0 : reference.maxSpeed()) * 1.08;
        }
        public void draw(GuiGraphicsExtractor g, Settings settings, int x, int y, int w, int h, double playhead) {
            texture.draw(g, x, y, w, h, 0, raster -> {
                background(raster, w, h);
                graph(raster, reference, w, h, CYAN); graph(raster, lap, w, h, GREEN);
                raster.setColor(new Color(0xFF776345, true)); raster.setStroke(new BasicStroke(0.65f));
                if (lap != null) for (double split : lap.splits()) {
                    double sx = (w - 1) * split / lap.duration(); raster.draw(new Line2D.Double(sx, 0, sx, h));
                }
            });
            int px = x + (int) ((w - 1) * playhead);
            g.verticalLine(px, y, y + h - 1, 0xD9FFFFFF);
            g.text(Minecraft.getInstance().font, Formats.number(settings.speed(maximum)) + " " + Texts.unit(settings), x + 5, y + 4, 0xFF8DA5BD);
        }
        private void graph(Graphics2D g, Lap data, int w, int h, int color) {
            if (data == null) return;
            Path2D.Double curve = new Path2D.Double();
            int count = Math.min(2000, Math.max(w * 2, 120));
            for (int i = 0; i <= count; i++) {
                double speed = data.atTime(data.duration() * i / count).speed();
                double x = (w - 1.0) * i / count, y = h - 2 - Math.clamp(speed / Math.max(1, maximum), 0, 1) * (h - 14);
                if (i == 0) curve.moveTo(x, y); else curve.lineTo(x, y);
            }
            g.setStroke(new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(color, true)); g.draw(curve);
        }
        @Override public void close() { texture.close(); }
    }
}
