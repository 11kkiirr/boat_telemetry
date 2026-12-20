package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import dev.boattrainer.core.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Only an attempt that crossed the start owns the race panel. */
public final class TrainingHud implements HudElement {
    private final BoatTelemetryClient mod;
    public TrainingHud(BoatTelemetryClient mod) { this.mod = mod; }
    @Override public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        var client = Minecraft.getInstance();
        if (!mod.settings().hud || client.player == null || client.gui.screen() != null) return;
        var font = client.font;
        if (mod.draft != null) {
            String title = tr("hud.editor", mod.draft.sectors.size());
            String keys = tr("hud.editor_keys");
            g.fill(8, 8, 24 + Math.max(font.width(title), font.width(keys)), 37, 0xCB0B1420);
            g.text(font, title, 16, 14, 0xFFFFC76A);
            g.text(font, keys, 16, 26, 0xFFA5B8CB);
            return;
        }
        if (!mod.race.startedAttempt()) return;
        int width = 184, height = 30;
        int x = (g.guiWidth() - width) / 2, y = g.guiHeight() - 54 - height;
        var flash = mod.checkpointFlash();
        Double delta = flash != null ? flash.notice().delta() : mod.race.state() == RaceEngine.State.RUNNING
                ? mod.race.match() == null ? null : mod.race.match().delta() : mod.race.finishDelta();
        int color = delta == null ? 0xFF93A8BC : delta < 0 ? 0xFF63E6B4 : delta > 0 ? 0xFFFF9D8C : 0xFFE0EAF3;
        g.fill(x + 1, y, x + width - 1, y + height, 0xCE0B1420);
        g.fill(x, y + 1, x + width, y + height - 1, 0xCE0B1420);
        g.fill(x + 9, y + height - 2, x + width - 9, y + height - 1, flash == null ? 0x80437889 : color);
        String value = delta == null ? "--.---" : Formats.delta(delta) + " " + tr("unit.seconds");
        if (flash != null) {
            g.pose().pushMatrix();
            g.pose().translate(x + width / 2f, y + 8);
            g.pose().scale(1.45f);
            g.centeredText(font, value, 0, 0, color);
            g.pose().popMatrix();
        } else {
            g.text(font, Formats.time(mod.race.elapsed()), x + 13, y + 11, 0xFFF0F5FA);
            g.fill(x + 91, y + 9, x + 92, y + 22, 0xFF2A3C4F);
            g.text(font, value, x + 104, y + 11, color);
        }
    }
}
