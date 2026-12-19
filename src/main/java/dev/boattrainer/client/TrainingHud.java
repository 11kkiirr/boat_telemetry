package dev.boattrainer.client;

import dev.boattrainer.core.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class TrainingHud implements HudElement {
    private final BoatTelemetryClient mod;
    public TrainingHud(BoatTelemetryClient mod) { this.mod = mod; }
    @Override public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        var client = Minecraft.getInstance();
        if (!mod.settings().hud || client.player == null || client.gui.screen() != null) return;
        var font = client.font;
        if (mod.draft != null) {
            g.fill(8, 8, 238, 43, 0xD9101926);
            g.fill(8, 8, 10, 43, 0xFFFFC76A);
            g.text(font, "TRACK EDITOR  /  " + mod.draft.sectors.size() + " sector gates", 16, 15, 0xFFFFC76A);
            g.text(font, "K: place start / sector   B: editor", 16, 29, 0xFFD6E0ED);
        }
        if (mod.race.track() == null) return;
        int x = mod.settings().hudRight ? Math.max(8, g.guiWidth() - 214) : 8;
        int y = mod.draft == null ? 12 : 51;
        g.fill(x, y, x + 202, y + 109, 0xCC101926);
        g.fill(x, y, x + 2, y + 109, 0xFF51D9ED);
        g.text(font, font.plainSubstrByWidth(mod.race.track().name(), 184), x + 10, y + 8, 0xFFEDF4FF);
        String state = mod.race.state() == RaceEngine.State.RUNNING ? "LAP " + (mod.race.completed() + 1)
                + "   S" + (mod.race.nextSector() + 1) + "/" + mod.race.track().sectorCount() : "ARMED / CROSS START";
        g.text(font, state, x + 10, y + 24, 0xFF8DA5BD);
        g.text(font, Formats.time(mod.race.elapsed()), x + 10, y + 39, 0xFFFFFFFF);
        var match = mod.race.match();
        String value = match == null ? "--.---" : Formats.delta(match.delta()) + " s";
        g.text(font, value, x + 110, y + 39, match == null ? 0xFF8DA5BD : match.delta() <= 0 ? 0xFF44E6BC : 0xFFFF8B8B);
        g.text(font, "BEST  " + (mod.race.best() == null ? "--:--.---" : Formats.time(mod.race.best().duration())), x + 10, y + 55, 0xFFB9CADC);
        g.text(font, Formats.number(mod.settings().speed(mod.speed)) + " " + mod.settings().unit(), x + 10, y + 71, 0xFF51D9ED);
        g.text(font, "B dashboard  R retry", x + 10, y + 90, 0xFF8DA5BD);
        if (match != null) {
            g.fill(x + 10, y + 83, x + 192, y + 85, 0xFF273549);
            g.fill(x + 10, y + 83, x + 10 + (int) (182 * match.progress()), y + 85, 0xFF51D9ED);
        }
        int ny = y + 115;
        for (var timed : mod.notices) {
            if (timed.until() < System.nanoTime()) continue;
            var notice = timed.notice();
            int color = notice.delta() != null && notice.delta() > 0 ? 0xFFFF8B8B : notice.record() ? 0xFF44E6BC : 0xFFD6E0ED;
            g.fill(x, ny, x + 202, ny + 27, 0xD9101926);
            g.text(font, font.plainSubstrByWidth(notice.text(), 186), x + 8, ny + 4, color);
            if (notice.delta() != null) g.text(font, Formats.delta(notice.delta()) + " s", x + 8, ny + 16, color);
            ny += 30;
        }
    }
}
