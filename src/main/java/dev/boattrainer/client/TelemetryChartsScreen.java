package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import com.mojang.blaze3d.platform.InputConstants;
import dev.boattrainer.core.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Dedicated inspection space: map zoom/pan and a large speed plot with a shared replay cursor. */
public final class TelemetryChartsScreen extends Screen {
    private final Screen parent;
    private final Track track;
    private final Lap lap, reference;
    private final Settings settings;
    private Charts.MapView map;
    private Charts.SpeedView graph;
    private int left, span, mapX, mapY, mapW, mapH, graphX, graphY, graphW, graphH;
    private boolean draggingMap;
    private boolean showSpeed;
    private double playhead;
    public TelemetryChartsScreen(Screen parent, Track track, Lap lap, Lap reference, Settings settings) {
        super(Component.literal(tr("chart.title")));
        this.parent = parent; this.track = track; this.lap = lap; this.reference = reference; this.settings = settings;
    }
    @Override protected void init() {
        release();
        map = new Charts.MapView(track, lap, reference); graph = new Charts.SpeedView(lap, reference);
        span = Math.min(1160, width - 24); left = (width - span) / 2;
        int available = Math.max(60, height - 132);
        mapX = graphX = left; mapY = graphY = 70;
        mapW = graphW = span; mapH = graphH = available;
        addRenderableWidget(new TrainingButton(tr("chart.map"), left, 43, 82, () -> showSpeed = false));
        addRenderableWidget(new TrainingButton(tr("chart.speed"), left + 88, 43, 82, () -> showSpeed = true));
        addRenderableWidget(new TrainingButton(tr("back"), left, height - 27, 72, this::onClose));
        addRenderableWidget(new TrainingButton(tr("chart.reset"), left + 78, height - 27, 88, () -> map.reset()));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xFA0A111C);
        g.text(font, font.plainSubstrByWidth(track.name(), span), left, 12, 0xFFEDF4FF);
        g.text(font, font.plainSubstrByWidth(tr("chart.help"), span), left, 28, 0xFF8DA5BD);
        if (showSpeed && inside(mouseX, mouseY, graphX, graphY, graphW, graphH))
            playhead = Math.clamp((mouseX - graphX) / (double) Math.max(1, graphW - 1), 0, 1);
        if (showSpeed) graph.draw(g, settings, graphX, graphY, graphW, graphH, playhead);
        else map.draw(g, mapX, mapY, mapW, mapH, playhead, null);
        Sample sample = lap.atTime(playhead * lap.duration());
        String info = Formats.time(sample.time()) + "    " + Formats.number(settings.speed(sample.speed())) + " " + Texts.unit(settings)
                + tr("chart.drift", Formats.number(sample.drift()));
        g.text(font, font.plainSubstrByWidth(info, span), left, height - 44, 0xFFEDF4FF);
        if (showSpeed) {
            g.text(font, "0%", graphX + 2, graphY + graphH + 3, 0xFF8DA5BD);
            g.text(font, "100%", graphX + graphW - 25, graphY + graphH + 3, 0xFF8DA5BD);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }
    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (showSpeed || !inside(x, y, mapX, mapY, mapW, mapH)) return false;
        map.zoom(vertical, x - mapX, y - mapY, mapW, mapH);
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        draggingMap = !showSpeed && event.button() == InputConstants.MOUSE_BUTTON_LEFT && inside(event.x(), event.y(), mapX, mapY, mapW, mapH);
        return draggingMap || super.mouseClicked(event, doubleClick);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingMap) { map.pan(dx, dy); return true; }
        return super.mouseDragged(event, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) { draggingMap = false; return super.mouseReleased(event); }
    private void release() { if (map != null) map.close(); if (graph != null) graph.close(); }
    @Override public void removed() { release(); super.removed(); }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }
    @Override public boolean isPauseScreen() { return true; }
}
