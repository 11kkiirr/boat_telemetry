package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import dev.boattrainer.core.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class TrainingScreen extends Screen {
    private static final int TEXT = 0xFFEDF4FF, MUTED = 0xFF8DA5BD, ACCENT = Charts.CYAN;
    private static final String[] TABS = {"tab.training", "tab.tracks", "tab.analysis", "tab.settings", "tab.guide"};
    private final BoatTelemetryClient mod;
    private final Map<String, Integer> paragraphHeights = new HashMap<>();
    private int tab;
    private int scroll;
    private int left, span, top = 68;
    private int lapIndex;
    private double playhead;
    private boolean playing;
    private long playNanos;
    private Charts.MapView map;
    private Charts.MapView previewMap;
    private Track previewTrack;
    private Charts.SpeedView speedView;
    private Lap viewed, reference, cachedGuide;
    private String average = "--", maximum = "--", corner = "--", distance = "--";
    private Lap metricsLap;
    private boolean metricsKmh;
    private EditBox name;
    private int cornerIndex;
    private List<LapAnalysis.Corner> corners = List.of();
    private String consistency = "--";

    public TrainingScreen(BoatTelemetryClient mod) { super(Component.literal("Boat Telemetry")); this.mod = mod; }
    @Override protected void init() {
        paragraphHeights.clear();
        span = Math.min(940, width - 24);
        left = (width - span) / 2;
        rebuild();
    }
    private int y(int offset) { return top + offset - scroll; }
    private void rebuild() {
        clearWidgets();
        name = null;
        if (tab == 0) trainingWidgets();
        if (tab == 1) trackWidgets();
        if (tab == 2) analysisWidgets();
        if (tab == 3) settingsWidgets();
    }
    private Button button(String label, int x, int offset, int w, Runnable action) {
        return addRenderableWidget(new TrainingButton(label, x, y(offset), w, action));
    }
    private void changeTab(int next) { closeCharts(); tab = next; scroll = 0; playing = false; rebuild(); }
    private void chooseTrack(int direction) {
        var tracks = mod.tracks();
        if (tracks.isEmpty()) return;
        int index = mod.selected == null ? -1 : tracks.indexOf(mod.selected);
        closeCharts();
        mod.select(tracks.get(Math.floorMod(index + direction, tracks.size())));
        lapIndex = 0;
        viewed = reference = null;
        cachedGuide = null;
        cornerIndex = 0;
        rebuild();
    }
    private void selectionWidgets() {
        button("<", left, 0, 24, () -> chooseTrack(-1));
        button(">", left + span - 24, 0, 24, () -> chooseTrack(1));
    }
    private void trainingWidgets() {
        selectionWidgets();
        int w = (span - 12) / 3;
        button(tr("storage.reload"), left, 26, w, mod::reloadStorage);
        button(tr("lap.abort"), left + w + 6, 26, w, () -> mod.race.abort("Lap aborted; cross start to retry"));
        button(tr("lap.analyze"), left + (w + 6) * 2, 26, w, () -> changeTab(2));
    }
    private void trackWidgets() {
        var draft = mod.draft;
        if (draft == null) {
            selectionWidgets();
            int w = (span - 6) / 2;
            button(tr("track.new"), left, 49, w, () -> {
                if (minecraft.player == null) { mod.status = "Enter a world to create a track"; return; }
                if (!mod.storageReady()) { mod.status = "Loading courses and records"; return; }
                mod.draft = new TrackDraft(mod.dimension());
                mod.race.abort("Track editor opened");
                rebuild();
            });
            button(tr("track.edit"), left + w + 6, 49, w, () -> {
                if (mod.selected == null) { mod.status = "Select a saved track first"; return; }
                mod.draft = TrackDraft.edit(mod.selected);
                mod.race.abort("Track editor opened");
                rebuild();
            });
            return;
        }
        updatePreview();
        name = addRenderableWidget(new EditBox(font, left, y(25), span, 20, Component.literal(tr("track.name"))));
        name.setMaxLength(48);
        name.setValue(draft.name);
        name.setResponder(value -> draft.name = value);
        int w = (span - 12) / 3;
        button(draft.sprint ? tr("track.sprint") : tr("track.circuit"), left, 53, w, () -> { draft.sprint = !draft.sprint; rebuild(); });
        button(tr("gate.width", Formats.number(mod.settings().gateWidth)), left + w + 6, 53, w, () -> {
            mod.settings().gateWidth = cycle(mod.settings().gateWidth, new double[] {4, 8, 16, 24, 32, 48, 64, 128});
            mod.saveSettings(); rebuild();
        });
        button(tr("gate.height", Formats.number(mod.settings().gateHeight)), left + (w + 6) * 2, 53, w, () -> {
            mod.settings().gateHeight = cycle(mod.settings().gateHeight, new double[] {4, 8, 16, 32, 64});
            mod.saveSettings(); rebuild();
        });
        button(tr("gate.set_start"), left, 81, w, () -> capture(() -> draft.start = mod.captureGate()));
        button(tr("gate.add_sector"), left + w + 6, 81, w, () -> { mod.markDraft(); rebuild(); });
        button(tr("gate.set_finish"), left + (w + 6) * 2, 81, w, () -> capture(() -> { draft.finish = mod.captureGate(); draft.sprint = true; }));
        button("<", left, 112, 24, () -> { draft.selectedGate = Math.max(0, draft.selectedGate - 1); rebuild(); });
        button(">", left + span - 24, 112, 24, () -> { draft.selectedGate = Math.min(draft.sectors.size() + 1, draft.selectedGate + 1); rebuild(); });
        int half = (span - 6) / 2;
        button(tr("gate.replace"), left, 140, half, () -> capture(() -> {
            Gate gate = mod.captureGate();
            if (draft.selectedGate == 0) draft.start = gate;
            else if (draft.selectedGate <= draft.sectors.size()) draft.sectors.set(draft.selectedGate - 1, gate);
            else { draft.finish = gate; draft.sprint = true; }
        }));
        button(tr("gate.remove"), left + half + 6, 140, half, () -> {
            if (draft.selectedGate == 0) draft.start = null;
            else if (draft.selectedGate <= draft.sectors.size()) draft.sectors.remove(draft.selectedGate - 1);
            else draft.finish = null;
            draft.selectedGate = Math.min(draft.selectedGate, draft.sectors.size() + 1);
            rebuild();
        });
        button(tr("track.save"), left, 173, w, () -> {
            try {
                Track track = draft.build();
                if (!mod.storageReady() || !mod.storageHealthy()) { mod.status = "Storage needs attention; see the game log"; return; }
                mod.store.saveTrack(track);
                mod.draft = null;
                mod.select(track);
                scroll = 0;
                changeTab(0);
            } catch (IllegalArgumentException e) { mod.status = e.getMessage(); }
        });
        button(tr("track.drive"), left + w + 6, 173, w, this::onClose);
        button(tr("track.discard"), left + (w + 6) * 2, 173, w, () -> { mod.draft = null; scroll = 0; rebuild(); });
    }
    private static double cycle(double value, double[] values) {
        for (int i = 0; i < values.length; i++) if (values[i] > value) return values[i];
        return values[0];
    }
    private void capture(Runnable action) {
        try { action.run(); mod.status = "Gate placed; direction follows your view, not the boat's heading"; }
        catch (IllegalArgumentException e) { mod.status = e.getMessage(); }
        rebuild();
    }
    private void analysisWidgets() {
        selectionWidgets();
        int w = (span - 18) / 4;
        button(tr("lap.older"), left, 26, w, () -> { lapIndex++; refreshAnalysis(); });
        button(tr("lap.newer"), left + w + 6, 26, w, () -> { lapIndex--; refreshAnalysis(); });
        button(tr("lap.export"), left + (w + 6) * 2, 26, w, () -> {
            if (viewed != null) mod.message("CSV export queued: " + mod.store.exportCsv(viewed));
        });
        button(tr("chart.expand"), left + (w + 6) * 3, 26, w, () -> {
            if (viewed != null) minecraft.gui.setScreen(new TelemetryChartsScreen(this, mod.selected, viewed, reference, mod.settings()));
        });
        int details = analysisDetails();
        button(playing ? tr("replay.pause") : tr("replay.play"), left, details + 132, (span - 6) / 2, () -> { playing = !playing; playNanos = System.nanoTime(); rebuild(); });
        button(tr("replay.reset"), left + (span + 6) / 2, details + 132, (span - 6) / 2, () -> { playhead = 0; playing = false; rebuild(); });
        button(tr("turn.previous"), left, details + 160, (span - 6) / 2, () -> selectCorner(-1));
        button(tr("turn.next"), left + (span + 6) / 2, details + 160, (span - 6) / 2, () -> selectCorner(1));
        refreshAnalysis();
    }
    private void refreshAnalysis() {
        List<Lap> laps = mod.laps();
        lapIndex = Math.clamp(lapIndex, 0, Math.max(0, laps.size() - 1));
        Lap next = laps.isEmpty() ? null : laps.get(lapIndex), nextReference = mod.bestLap();
        if (map == null || viewed != next || reference != nextReference) {
            if (map != null) map.close();
            if (speedView != null) speedView.close();
            map = new Charts.MapView(mod.selected, next, nextReference);
            speedView = new Charts.SpeedView(next, nextReference);
        }
        viewed = next;
        reference = nextReference;
        if (viewed != null && (metricsLap != viewed || metricsKmh != mod.settings().kmh)) {
            average = speed(viewed.averageSpeed()); maximum = speed(viewed.maxSpeed());
            corner = speed(viewed.cornerSpeed()); distance = Formats.number(viewed.distance()) + " " + tr("unit.meters");
            corners = LapAnalysis.corners(viewed);
            cornerIndex = Math.clamp(cornerIndex, 0, Math.max(0, corners.size() - 1));
            consistency = Formats.number(LapAnalysis.consistency(laps)) + " " + tr("unit.seconds");
            metricsLap = viewed;
            metricsKmh = mod.settings().kmh;
        }
    }
    private void selectCorner(int direction) {
        if (viewed == null || corners.isEmpty()) return;
        cornerIndex = Math.floorMod(cornerIndex + direction, corners.size());
        playhead = corners.get(cornerIndex).start() / viewed.duration();
        playing = false;
        rebuild();
    }
    private void settingsWidgets() {
        var s = mod.settings();
        toggle(tr("settings.hud"), 0, s.hud, () -> s.hud = !s.hud);
        toggle(tr("settings.line"), 29, s.racingLine, () -> s.racingLine = !s.racingLine);
        toggle(tr("settings.ghost"), 58, s.ghost, () -> s.ghost = !s.ghost);
        toggle(tr("settings.gates"), 87, s.gateMarkers, () -> s.gateMarkers = !s.gateMarkers);
        toggle(tr("settings.sound"), 116, s.sounds, () -> s.sounds = !s.sounds);
        button(tr("settings.speed", Texts.unit(s)), left, 145, span, () -> { s.kmh = !s.kmh; mod.saveSettings(); rebuild(); });
        button(tr("storage.open"), left, 174, span, () -> {
            if (mod.storageReady()) com.mojang.blaze3d.Blaze3D.openUri(mod.dataDirectory().toUri());
        });
    }
    private void toggle(String label, int offset, boolean value, Runnable action) {
        button(tr("settings.toggle", label, value ? tr("enabled") : tr("disabled")), left, offset, span, () -> { action.run(); mod.saveSettings(); rebuild(); });
    }
    private String speed(double mps) { return Formats.number(mod.settings().speed(mps)) + " " + Texts.unit(mod.settings()); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xF50A111C);
        g.fill(left, 13, left + 3, 33, ACCENT);
        g.text(font, tr("title"), left + 11, 14, TEXT);
        g.text(font, tr("subtitle"), left + 11, 27, MUTED);
        int tabWidth = span / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int x = left + tabWidth * i;
            g.fill(x, 43, x + tabWidth - 3, 62, i == tab ? 0xFF20394D : 0xFF121F2F);
            String label = tr(TABS[i]);
            float scale = Math.min(1f, (tabWidth - 9f) / Math.max(1, font.width(label)));
            g.pose().pushMatrix();
            g.pose().translate(x + (tabWidth - 3) / 2f, 49 + (1 - scale) * font.lineHeight / 2);
            g.pose().scale(scale);
            g.centeredText(font, label, 0, 0, i == tab ? ACCENT : MUTED);
            g.pose().popMatrix();
        }
        g.enableScissor(left, top - 1, left + span, height - 34);
        if (tab == 0) drawTraining(g);
        if (tab == 1) drawTracks(g);
        if (tab == 2) drawAnalysis(g, mouseX, mouseY);
        if (tab == 3) drawSettings(g);
        if (tab == 4) drawGuide(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.disableScissor();
        int closeWidth = font.width(tr("close"));
        g.fill(left, height - 30, left + span, height - 29, 0xFF233247);
        g.text(font, font.plainSubstrByWidth(Texts.diagnostic(mod.status), span - closeWidth - 8), left, height - 23, mod.storageHealthy() ? MUTED : Charts.RED);
        g.text(font, tr("close"), left + span - closeWidth, height - 23, ACCENT);
        if (maxScroll() > 0) {
            int area = height - top - 34;
            int thumb = Math.max(16, area * area / contentHeight());
            int sy = top + (int) ((area - thumb) * (double) scroll / maxScroll());
            g.fill(left + span + 4, top, left + span + 6, height - 34, 0xFF1A2B3D);
            g.fill(left + span + 4, sy, left + span + 6, sy + thumb, 0xFF51D9ED);
        }
    }
    private void text(GuiGraphicsExtractor g, String value, int offset, int color) { g.text(font, font.plainSubstrByWidth(value, span - 4), left + 2, y(offset), color); }
    private void row(GuiGraphicsExtractor g, String label, String value, int x, int offset, int w, int color) {
        g.text(font, font.plainSubstrByWidth(label, w), x, y(offset), MUTED);
        g.text(font, font.plainSubstrByWidth(value, w), x, y(offset + 12), color);
    }
    private void drawSelection(GuiGraphicsExtractor g) {
        String track = mod.selected == null ? tr("track.none") : mod.selected.name();
        g.centeredText(font, font.plainSubstrByWidth(track, span - 66), left + span / 2, y(6), TEXT);
        if (tab == 0 || tab == 2) return;
        text(g, mod.selected == null ? tr("track.create_first") : (mod.selected.circuit() ? tr("track.type_circuit") : tr("track.type_sprint"))
                + tr("track.summary", mod.selected.sectorCount(), mod.selected.revision())
                + (mod.matches(mod.selected) ? "" : tr("track.other_world")), 29, MUTED);
    }
    private void drawTraining(GuiGraphicsExtractor g) {
        drawSelection(g);
        int half = (span - 12) / 2;
        var race = mod.race;
        valueLine(g, race.state() == RaceEngine.State.RUNNING ? tr("race.progress", race.lapCount() + 1, race.nextSector() + 1) : tr("race.armed"), Formats.time(race.elapsed()), 58, half, TEXT);
        valueLine(g, tr("race.best"), race.best() == null ? "--:--.---" : Formats.time(race.best().duration()), 72, half, Charts.GREEN);
        valueLine(g, tr("race.delta"), race.match() == null ? "--.---" : Formats.delta(race.match().delta()) + " " + tr("unit.seconds"), 86, half,
                race.match() != null && race.match().delta() > 0 ? Charts.RED : Charts.GREEN);
        valueLine(g, tr("race.speed"), speed(mod.speed), 100, half, TEXT);
        valueLine(g, tr("race.laps"), "" + race.lapCount(), 114, half, TEXT);
        Lap guide = mod.guideLap();
        if (map == null || cachedGuide != guide) {
            if (map != null) map.close();
            map = new Charts.MapView(mod.selected, null, guide); cachedGuide = guide;
        }
        Vec current = minecraft.player == null ? null : new Vec(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
        map.draw(g, left + half + 12, y(58), half, trainingMapHeight(), 0, current);
        int sectors = Math.max(160, trainingMapHeight() + 78);
        text(g, tr("race.sectors"), sectors, ACCENT);
        if (race.track() == null) { text(g, tr("race.select"), sectors + 19, MUTED); return; }
        for (int i = 0; i < race.track().sectorCount(); i++) {
            String latest = race.last() == null ? "--:--.---" : Formats.time(race.last().sectorTime(i));
            text(g, tr("race.sector", i + 1, Formats.time(race.referenceSector(i)), latest), sectors + 19 + i * 15, TEXT);
        }
    }
    private int trainingMapHeight() { return Math.clamp(height - top - 34 - 58, 80, 160); }
    private int analysisMapHeight() { return Math.clamp(height - top - 34 - 70, 60, 170); }
    private int analysisDetails() { return 85 + analysisMapHeight(); }
    private void valueLine(GuiGraphicsExtractor g, String label, String value, int offset, int w, int color) {
        g.text(font, label, left + 2, y(offset), MUTED);
        g.text(font, value, left + w - font.width(value), y(offset), color);
    }
    private void drawTracks(GuiGraphicsExtractor g) {
        var draft = mod.draft;
        if (draft == null) {
            drawSelection(g);
            text(g, tr("editor.heading"), 91, ACCENT);
            paragraph(g, tr("editor.intro"), 111, TEXT);
            int types = 127 + paragraphHeight("editor.intro");
            paragraph(g, tr("editor.types"), types, MUTED);
            paragraph(g, tr("editor.revision_help"), types + paragraphHeight("editor.types") + 16, MUTED);
            return;
        }
        text(g, tr("editor.revision", draft.revision), 4, ACCENT);
        String gateName = draft.selectedGate == 0 ? tr("gate.start") : draft.selectedGate <= draft.sectors.size()
                ? tr("gate.sector", draft.selectedGate) : tr("gate.finish");
        g.centeredText(font, gateName, left + span / 2, y(118), TEXT);
        text(g, tr("editor.start", draft.start == null ? tr("gate.missing") : coordinates(draft.start), draft.sectors.size()), 209, TEXT);
        text(g, tr("editor.finish", draft.sprint ? draft.finish == null ? tr("gate.missing") : coordinates(draft.finish) : tr("gate.shared")), 225, TEXT);
        paragraph(g, tr("editor.placement_help"), 249, MUTED);
        if (previewMap != null) previewMap.draw(g, left, y(draftPreviewOffset()), span, 150, 0, null);
        else text(g, tr("editor.preview"), draftPreviewOffset() + 7, MUTED);
    }
    private void updatePreview() {
        try {
            Track track = mod.draft.build();
            if (previewMap == null || !track.equals(previewTrack)) {
                if (previewMap != null) previewMap.close();
                previewTrack = track;
                previewMap = new Charts.MapView(track, null, null);
            }
        } catch (IllegalArgumentException e) {
            if (previewMap != null) previewMap.close();
            previewMap = null; previewTrack = null;
        }
    }
    private static String coordinates(Gate gate) {
        return Math.round(gate.center().x()) + ", " + Math.round(gate.center().y()) + ", " + Math.round(gate.center().z());
    }
    private void drawAnalysis(GuiGraphicsExtractor g, int mx, int my) {
        drawSelection(g);
        if (viewed == null) { text(g, tr("analysis.empty"), 82, MUTED); return; }
        int half = (span - 12) / 2;
        String date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(viewed.recordedAt()));
        text(g, tr("analysis.lap", lapIndex + 1, mod.laps().size(), date, Formats.time(viewed.duration())), 53, TEXT);
        int details = analysisDetails(), mapHeight = analysisMapHeight();
        row(g, tr("analysis.average"), average, left + 2, details, half, TEXT);
        row(g, tr("analysis.maximum"), maximum, left + half + 12, details, half, TEXT);
        row(g, tr("analysis.corner"), corner, left + 2, details + 31, half, TEXT);
        row(g, tr("analysis.distance"), distance + " / " + viewed.collisionEvents(), left + half + 12, details + 31, half, TEXT);
        map.draw(g, left, y(70), half, mapHeight, playhead, null);
        g.text(font, tr("analysis.speed"), left + half + 12, y(70), ACCENT);
        speedView.draw(g, mod.settings(), left + half + 12, y(86), half, mapHeight - 16, playhead);
        if (mx >= left + half + 12 && mx < left + span && my >= y(86) && my < y(70 + mapHeight) && my >= top && my < height - 34) {
            double fraction = Math.clamp((mx - left - half - 12) / (double) Math.max(1, half - 1), 0, 1);
            if (!playing) playhead = fraction;
        }
        Sample sample = viewed.atTime(playhead * viewed.duration());
        text(g, tr("analysis.playhead", Formats.time(sample.time()), speed(sample.speed())), details + 65, TEXT);
        text(g, tr("analysis.drift", Formats.number(sample.drift()), Formats.number(sample.yawRate())), details + 81, MUTED);
        text(g, tr("analysis.inputs", (sample.forward() ? "W " : "") + (sample.backward() ? "S " : "") + (sample.left() ? "A " : "") + (sample.right() ? "D " : ""), sample.collision() ? tr("yes") : tr("no")), details + 97, MUTED);
        text(g, tr("analysis.legend"), details + 115, ACCENT);
        if (!corners.isEmpty()) {
            var turn = corners.get(cornerIndex);
            text(g, tr("analysis.turn", cornerIndex + 1, corners.size(), turn.left() ? tr("turn.left") : tr("turn.right"), Formats.time(turn.start()), Formats.time(turn.end())), details + 194, ACCENT);
            text(g, tr("analysis.turn_speed", speed(turn.entrySpeed()), speed(turn.minimumSpeed()), speed(turn.exitSpeed())), details + 210, TEXT);
        } else text(g, tr("turn.none"), details + 194, MUTED);
        text(g, tr("analysis.sectors"), details + 240, ACCENT);
        for (int i = 0; i < viewed.splits().size(); i++) {
            double delta = reference == null || reference.splits().size() <= i ? Double.NaN : viewed.sectorTime(i) - reference.sectorTime(i);
            text(g, tr("map.start_sector", i + 1) + "   " + Formats.time(viewed.sectorTime(i)) + "   " + Formats.delta(delta) + " " + tr("unit.seconds"), details + 260 + i * 15,
                    delta > 0 ? Charts.RED : Charts.GREEN);
        }
        int footer = details + 280 + viewed.splits().size() * 15;
        text(g, tr("analysis.consistency", consistency), footer, TEXT);
        text(g, tr("analysis.delta", reference == null ? "--" : Formats.delta(viewed.duration() - reference.duration()) + " " + tr("unit.seconds")), footer + 16, TEXT);
        paragraph(g, tr("analysis.help"), footer + 42, MUTED);
    }
    private void drawSettings(GuiGraphicsExtractor g) {
        text(g, tr("settings.position"), 205, MUTED);
        paragraph(g, tr("settings.recording"), 240, MUTED);
        int storage = 258 + paragraphHeight("settings.recording");
        text(g, tr("settings.storage"), storage, ACCENT);
        String path = mod.dataDirectory() == null ? "--" : mod.dataDirectory().toString();
        paragraph(g, path, storage + 19, MUTED);
        paragraph(g, tr("settings.history"), storage + 35 + pathHeight(), MUTED);
    }
    private static final String[] GUIDE_SECTIONS = {"create", "train", "pace", "analyze", "share", "keys"};
    private void drawGuide(GuiGraphicsExtractor g) {
        int offset = 2;
        for (String section : GUIDE_SECTIONS) {
            text(g, tr("guide." + section), offset, ACCENT);
            paragraph(g, tr("guide." + section + "_help"), offset + 21, TEXT);
            offset += 43 + paragraphHeight("guide." + section + "_help");
        }
        paragraph(g, tr("guide.limits"), offset, MUTED);
    }
    public void libraryChanged() {
        closeCharts(); viewed = reference = cachedGuide = metricsLap = null;
        lapIndex = 0; playhead = 0; playing = false; scroll = 0;
        rebuild();
    }
    private int pathHeight() {
        String path = mod.dataDirectory() == null ? "--" : mod.dataDirectory().toString();
        return font.split(Component.literal(path), Math.max(1, span - 8)).size() * font.lineHeight;
    }
    private int paragraphHeight(String key) {
        return paragraphHeights.computeIfAbsent(key, k ->
                font.split(Component.literal(tr(k)), Math.max(1, span - 8)).size() * font.lineHeight);
    }
    private int draftPreviewOffset() { return Math.max(330, 267 + paragraphHeight("editor.placement_help")); }
    private int guideHeight() {
        int size = 2;
        for (String section : GUIDE_SECTIONS) size += 43 + paragraphHeight("guide." + section + "_help");
        return size + paragraphHeight("guide.limits") + 18;
    }
    private void paragraph(GuiGraphicsExtractor g, String value, int offset, int color) {
        g.textWithWordWrap(font, Component.literal(value), left + 2, y(offset), span - 8, color);
    }
    private int contentHeight() {
        return switch (tab) {
            case 0 -> Math.max(160, trainingMapHeight() + 78) + 40 + (mod.race.track() == null ? 1 : mod.race.track().sectorCount()) * 15;
            case 1 -> mod.draft == null ? 161 + paragraphHeight("editor.intro") + paragraphHeight("editor.types") + paragraphHeight("editor.revision_help") : draftPreviewOffset() + 160;
            case 2 -> viewed == null ? 120 : analysisDetails() + 410 + viewed.splits().size() * 15;
            case 3 -> 315 + paragraphHeight("settings.recording") + pathHeight() + paragraphHeight("settings.history");
            default -> guideHeight();
        };
    }
    private int maxScroll() { return Math.max(0, contentHeight() - (height - top - 34)); }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.clamp(scroll - (int) (vertical * 25), 0, maxScroll());
        rebuild();
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputButton.LEFT && event.y() >= 43 && event.y() < 63 && event.x() >= left && event.x() < left + span) {
            changeTab(Math.clamp((int) ((event.x() - left) / (span / TABS.length)), 0, TABS.length - 1));
            return true;
        }
        if (event.y() >= height - 30 && event.x() > left + span - font.width(tr("close")) - 8) { onClose(); return true; }
        if (event.y() < top || event.y() >= height - 34) return false;
        return super.mouseClicked(event, doubleClick);
    }
    // InputConstants names keep the SDL input backend independent of native key codes.
    private static final class InputButton { static final int LEFT = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT; }
    @Override public void tick() {
        if (playing && viewed != null) {
            long now = System.nanoTime();
            playhead += (now - playNanos) / 1e9 / viewed.duration();
            playNanos = now;
            if (playhead >= 1) { playhead = 1; playing = false; rebuild(); }
        }
    }
    @Override public boolean isPauseScreen() { return true; }
    private void closeCharts() {
        if (map != null) { map.close(); map = null; }
        if (speedView != null) { speedView.close(); speedView = null; }
        if (previewMap != null) { previewMap.close(); previewMap = null; }
    }
    @Override public void removed() { closeCharts(); super.removed(); }
    @Override public void onClose() { minecraft.gui.setScreen(null); }
}
