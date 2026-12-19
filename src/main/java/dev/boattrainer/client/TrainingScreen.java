package dev.boattrainer.client;

import dev.boattrainer.core.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class TrainingScreen extends Screen {
    private static final int TEXT = 0xFFEDF4FF, MUTED = 0xFF8DA5BD, ACCENT = Charts.CYAN;
    private static final String[] TABS = {"Training", "Tracks", "Analysis", "Settings", "Guide"};
    private final BoatTelemetryClient mod;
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
        var tracks = mod.store.tracks();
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
        button("New session", left, 26, w, () -> { mod.select(mod.selected); rebuild(); });
        button("Abort lap", left + w + 6, 26, w, () -> mod.race.abort("Lap aborted; cross start to retry"));
        button("Analyze laps", left + (w + 6) * 2, 26, w, () -> changeTab(2));
    }
    private void trackWidgets() {
        var draft = mod.draft;
        if (draft == null) {
            selectionWidgets();
            int w = (span - 6) / 2;
            button("New track", left, 49, w, () -> {
                if (minecraft.player == null) { mod.status = "Enter a world to create a track"; return; }
                mod.draft = new TrackDraft(mod.world(), mod.dimension());
                mod.race.abort("Track editor opened");
                rebuild();
            });
            button("Edit selected", left + w + 6, 49, w, () -> {
                if (mod.selected == null) { mod.status = "Select a saved track first"; return; }
                mod.draft = TrackDraft.edit(mod.selected);
                mod.race.abort("Track editor opened");
                rebuild();
            });
            return;
        }
        updatePreview();
        name = addRenderableWidget(new EditBox(font, left, y(25), span, 20, Component.literal("Track name")));
        name.setMaxLength(48);
        name.setValue(draft.name);
        name.setResponder(value -> draft.name = value);
        int w = (span - 12) / 3;
        button(draft.sprint ? "Sprint" : "Circuit", left, 53, w, () -> { draft.sprint = !draft.sprint; rebuild(); });
        button("Width: " + Formats.number(mod.settings().gateWidth), left + w + 6, 53, w, () -> {
            mod.settings().gateWidth = cycle(mod.settings().gateWidth, new double[] {4, 8, 16, 24, 32, 48, 64, 128});
            mod.store.saveSettings(); rebuild();
        });
        button("Height: " + Formats.number(mod.settings().gateHeight), left + (w + 6) * 2, 53, w, () -> {
            mod.settings().gateHeight = cycle(mod.settings().gateHeight, new double[] {4, 8, 16, 32, 64});
            mod.store.saveSettings(); rebuild();
        });
        button("Set start here", left, 81, w, () -> capture(() -> draft.start = mod.captureGate()));
        button("Add sector here", left + w + 6, 81, w, () -> { mod.markDraft(); rebuild(); });
        button("Set finish here", left + (w + 6) * 2, 81, w, () -> capture(() -> { draft.finish = mod.captureGate(); draft.sprint = true; }));
        button("<", left, 112, 24, () -> { draft.selectedGate = Math.max(0, draft.selectedGate - 1); rebuild(); });
        button(">", left + span - 24, 112, 24, () -> { draft.selectedGate = Math.min(draft.sectors.size() + 1, draft.selectedGate + 1); rebuild(); });
        int half = (span - 6) / 2;
        button("Replace gate here", left, 140, half, () -> capture(() -> {
            Gate gate = mod.captureGate();
            if (draft.selectedGate == 0) draft.start = gate;
            else if (draft.selectedGate <= draft.sectors.size()) draft.sectors.set(draft.selectedGate - 1, gate);
            else { draft.finish = gate; draft.sprint = true; }
        }));
        button("Remove selected gate", left + half + 6, 140, half, () -> {
            if (draft.selectedGate == 0) draft.start = null;
            else if (draft.selectedGate <= draft.sectors.size()) draft.sectors.remove(draft.selectedGate - 1);
            else draft.finish = null;
            draft.selectedGate = Math.min(draft.selectedGate, draft.sectors.size() + 1);
            rebuild();
        });
        button("Save track", left, 173, w, () -> {
            try {
                Track track = draft.build();
                if (!mod.store.healthy()) { mod.status = "Storage needs attention; see the game log"; return; }
                mod.store.saveTrack(track);
                mod.draft = null;
                mod.select(track);
                scroll = 0;
                changeTab(0);
            } catch (IllegalArgumentException e) { mod.status = e.getMessage(); }
        });
        button("Drive / place gates", left + w + 6, 173, w, this::onClose);
        button("Discard draft", left + (w + 6) * 2, 173, w, () -> { mod.draft = null; scroll = 0; rebuild(); });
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
        button("< Older", left, 26, w, () -> { lapIndex++; refreshAnalysis(); });
        button("Newer >", left + w + 6, 26, w, () -> { lapIndex--; refreshAnalysis(); });
        button("Export CSV", left + (w + 6) * 2, 26, w, () -> {
            if (viewed != null) mod.message("CSV export queued: " + mod.store.exportCsv(viewed));
        });
        button("Expand charts", left + (w + 6) * 3, 26, w, () -> {
            if (viewed != null) minecraft.gui.setScreen(new TelemetryChartsScreen(this, mod.selected, viewed, reference, mod.settings()));
        });
        int details = analysisDetails();
        button(playing ? "Pause replay" : "Play replay", left, details + 132, (span - 6) / 2, () -> { playing = !playing; playNanos = System.nanoTime(); rebuild(); });
        button("Reset replay", left + (span + 6) / 2, details + 132, (span - 6) / 2, () -> { playhead = 0; playing = false; rebuild(); });
        button("< Previous turn", left, details + 160, (span - 6) / 2, () -> selectCorner(-1));
        button("Next turn >", left + (span + 6) / 2, details + 160, (span - 6) / 2, () -> selectCorner(1));
        refreshAnalysis();
    }
    private void refreshAnalysis() {
        List<Lap> laps = mod.laps();
        lapIndex = Math.clamp(lapIndex, 0, Math.max(0, laps.size() - 1));
        Lap next = laps.isEmpty() ? null : laps.get(lapIndex), nextReference = mod.archivedBest();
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
            corner = speed(viewed.cornerSpeed()); distance = Formats.number(viewed.distance()) + " m";
            corners = LapAnalysis.corners(viewed);
            cornerIndex = Math.clamp(cornerIndex, 0, Math.max(0, corners.size() - 1));
            consistency = Formats.number(LapAnalysis.consistency(laps)) + " s";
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
        toggle("Training HUD", 0, s.hud, () -> s.hud = !s.hud);
        toggle("Best racing line", 29, s.racingLine, () -> s.racingLine = !s.racingLine);
        toggle("Session ghost marker", 58, s.ghost, () -> s.ghost = !s.ghost);
        toggle("Editor gate gizmos", 87, s.gateMarkers, () -> s.gateMarkers = !s.gateMarkers);
        toggle("Improvement chime", 116, s.sounds, () -> s.sounds = !s.sounds);
        button("Speed: " + s.unit(), left, 145, span, () -> { s.kmh = !s.kmh; mod.store.saveSettings(); rebuild(); });
    }
    private void toggle(String label, int offset, boolean value, Runnable action) {
        button(label + ": " + (value ? "ON" : "OFF"), left, offset, span, () -> { action.run(); mod.store.saveSettings(); rebuild(); });
    }
    private String speed(double mps) { return Formats.number(mod.settings().speed(mps)) + " " + mod.settings().unit(); }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xF50A111C);
        g.fill(left, 13, left + 3, 33, ACCENT);
        g.text(font, "BOAT TELEMETRY", left + 11, 14, TEXT);
        g.text(font, "TIME ATTACK / TRAINING LAB", left + 11, 27, MUTED);
        int tabWidth = span / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int x = left + tabWidth * i;
            g.fill(x, 43, x + tabWidth - 3, 62, i == tab ? 0xFF20394D : 0xFF121F2F);
            g.centeredText(font, TABS[i], x + (tabWidth - 3) / 2, 49, i == tab ? ACCENT : MUTED);
        }
        g.enableScissor(left, top - 1, left + span, height - 34);
        if (tab == 0) drawTraining(g);
        if (tab == 1) drawTracks(g);
        if (tab == 2) drawAnalysis(g, mouseX, mouseY);
        if (tab == 3) drawSettings(g);
        if (tab == 4) drawGuide(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.disableScissor();
        g.fill(left, height - 30, left + span, height - 29, 0xFF233247);
        g.text(font, font.plainSubstrByWidth(mod.status, span - 54), left, height - 23, mod.store.healthy() ? MUTED : Charts.RED);
        g.text(font, "Close", left + span - 31, height - 23, ACCENT);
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
        String track = mod.selected == null ? "No saved tracks" : mod.selected.name();
        g.centeredText(font, font.plainSubstrByWidth(track, span - 66), left + span / 2, y(6), TEXT);
        if (tab == 0 || tab == 2) return;
        text(g, mod.selected == null ? "Create your first track in Tracks" : (mod.selected.circuit() ? "CIRCUIT" : "SPRINT")
                + "  /  " + mod.selected.sectorCount() + " SECTORS  /  REV " + mod.selected.revision()
                + (mod.matches(mod.selected) ? "" : "  /  OTHER WORLD"), 29, MUTED);
    }
    private void drawTraining(GuiGraphicsExtractor g) {
        drawSelection(g);
        int half = (span - 12) / 2;
        var race = mod.race;
        valueLine(g, race.state() == RaceEngine.State.RUNNING ? "LAP " + (race.completed() + 1) + " / S" + (race.nextSector() + 1) : "ARMED", Formats.time(race.elapsed()), 58, half, TEXT);
        valueLine(g, "BEST", race.best() == null ? "--:--.---" : Formats.time(race.best().duration()), 72, half, Charts.GREEN);
        valueLine(g, "DELTA", race.match() == null ? "--.---" : Formats.delta(race.match().delta()) + " s", 86, half,
                race.match() != null && race.match().delta() > 0 ? Charts.RED : Charts.GREEN);
        valueLine(g, "OPTIMAL", Formats.time(race.optimal()), 100, half, ACCENT);
        valueLine(g, "SPEED", speed(mod.speed), 114, half, TEXT);
        valueLine(g, "LAPS", "" + race.completed(), 128, half, TEXT);
        Lap guide = mod.guideLap();
        if (map == null || cachedGuide != guide) {
            if (map != null) map.close();
            map = new Charts.MapView(mod.selected, null, guide); cachedGuide = guide;
        }
        Vec current = minecraft.player == null ? null : new Vec(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
        map.draw(g, left + half + 12, y(58), half, trainingMapHeight(), 0, current);
        int sectors = Math.max(160, trainingMapHeight() + 78);
        text(g, "SECTORS / SESSION BEST LAP", sectors, ACCENT);
        if (race.track() == null) { text(g, "Select a track in this world to arm timing.", sectors + 19, MUTED); return; }
        for (int i = 0; i < race.track().sectorCount(); i++) {
            String latest = race.last() == null ? "--:--.---" : Formats.time(race.last().sectorTime(i));
            text(g, "S" + (i + 1) + "    Reference " + Formats.time(race.referenceSector(i)) + "    Last " + latest, sectors + 19 + i * 15, TEXT);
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
            text(g, "BUILD A COURSE", 91, ACCENT);
            paragraph(g, "Create a draft, then drive or walk to each gate. Look in the intended driving direction. Press K to place the start, then sector gates in order. Reopen this editor with B to save or set a separate finish.", 111, TEXT);
            paragraph(g, "Circuits share a start/finish and need at least one sector gate. Sprints have a separate finish. Gates are local markers; the mod does not change blocks or boat physics.", 196, MUTED);
            paragraph(g, "Editing a saved track creates a new revision. Existing recordings remain on disk and are kept separate from the new layout.", 269, MUTED);
            return;
        }
        text(g, "TRACK DRAFT / REV " + draft.revision, 4, ACCENT);
        String gateName = draft.selectedGate == 0 ? "Start gate" : draft.selectedGate <= draft.sectors.size()
                ? "Sector gate " + draft.selectedGate : "Finish gate";
        g.centeredText(font, gateName, left + span / 2, y(118), TEXT);
        text(g, "Start: " + (draft.start == null ? "not placed" : coordinates(draft.start)) + "  /  Sector gates: " + draft.sectors.size(), 209, TEXT);
        text(g, "Finish: " + (draft.sprint ? draft.finish == null ? "not placed" : coordinates(draft.finish) : "shared with start"), 225, TEXT);
        paragraph(g, "Face the driving direction before placing a gate. Width and height apply to newly placed or replaced gates. Close this screen to move; your draft stays open. K places start / next sector.", 249, MUTED);
        if (previewMap != null) previewMap.draw(g, left, y(330), span, 150, 0, null);
        else text(g, "Preview appears once the course has valid start and finish gates.", 337, MUTED);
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
        if (viewed == null) { text(g, "No completed laps for this track revision yet.", 82, MUTED); return; }
        int half = (span - 12) / 2;
        String date = DateTimeFormatter.ofPattern("MMM dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(viewed.recordedAt()));
        text(g, "LAP " + (lapIndex + 1) + "/" + mod.laps().size() + "  " + date + "  " + Formats.time(viewed.duration()), 53, TEXT);
        int details = analysisDetails(), mapHeight = analysisMapHeight();
        row(g, "AVERAGE SPEED", average, left + 2, details, half, TEXT);
        row(g, "MAXIMUM SPEED", maximum, left + half + 12, details, half, TEXT);
        row(g, "CORNER SPEED", corner, left + 2, details + 31, half, TEXT);
        row(g, "DISTANCE / COLLISIONS", distance + " / " + viewed.collisionEvents(), left + half + 12, details + 31, half, TEXT);
        map.draw(g, left, y(70), half, mapHeight, playhead, null);
        g.text(font, "SPEED / LAP %", left + half + 12, y(70), ACCENT);
        speedView.draw(g, mod.settings(), left + half + 12, y(86), half, mapHeight - 16, playhead);
        if (mx >= left + half + 12 && mx < left + span && my >= y(86) && my < y(70 + mapHeight) && my >= top && my < height - 34) {
            double fraction = Math.clamp((mx - left - half - 12) / (double) Math.max(1, half - 1), 0, 1);
            if (!playing) playhead = fraction;
        }
        Sample sample = viewed.atTime(playhead * viewed.duration());
        text(g, "PLAYHEAD  " + Formats.time(sample.time()) + "   " + speed(sample.speed()), details + 65, TEXT);
        text(g, "Drift " + Formats.number(sample.drift()) + " deg  /  Turn " + Formats.number(sample.yawRate()) + " deg/s", details + 81, MUTED);
        text(g, "Inputs " + (sample.forward() ? "W " : "") + (sample.backward() ? "S " : "") + (sample.left() ? "A " : "")
                + (sample.right() ? "D " : "") + "  Collision: " + (sample.collision() ? "YES" : "no"), details + 97, MUTED);
        text(g, "Green: selected lap  /  Cyan: archived best", details + 115, ACCENT);
        if (!corners.isEmpty()) {
            var turn = corners.get(cornerIndex);
            text(g, "TURN " + (cornerIndex + 1) + "/" + corners.size() + "  " + (turn.left() ? "LEFT" : "RIGHT") + "  " + Formats.time(turn.start()) + " - " + Formats.time(turn.end()), details + 194, ACCENT);
            text(g, "Entry " + speed(turn.entrySpeed()) + "   Min " + speed(turn.minimumSpeed()) + "   Exit " + speed(turn.exitSpeed()), details + 210, TEXT);
        } else text(g, "No sustained turns detected in this lap", details + 194, MUTED);
        text(g, "SECTOR COMPARISON / ARCHIVED BEST LAP", details + 240, ACCENT);
        for (int i = 0; i < viewed.splits().size(); i++) {
            double delta = reference == null || reference.splits().size() <= i ? Double.NaN : viewed.sectorTime(i) - reference.sectorTime(i);
            text(g, "S" + (i + 1) + "   " + Formats.time(viewed.sectorTime(i)) + "   " + Formats.delta(delta) + " s", details + 260 + i * 15,
                    delta > 0 ? Charts.RED : Charts.GREEN);
        }
        int footer = details + 280 + viewed.splits().size() * 15;
        text(g, "Consistency / latest 10 laps: " + consistency, footer, TEXT);
        text(g, "Lap delta vs archived best: " + (reference == null ? "--" : Formats.delta(viewed.duration() - reference.duration()) + " s"), footer + 16, TEXT);
        paragraph(g, "Corner speed is time weighted while absolute heading rate is at least 15 degrees/s. Replay and speed overlays use each lap's normalized time, not matched position. Hover over the graph to inspect telemetry.", footer + 42, MUTED);
    }
    private void drawSettings(GuiGraphicsExtractor g) {
        text(g, "HUD: centered above the hotbar", 179, MUTED);
        paragraph(g, "All timing and recordings stay on this computer. Telemetry is sampled at client tick rate, normally 20 Hz. Full valid laps are recorded automatically; aborted laps are discarded.", 216, MUTED);
        text(g, "Storage: boat-telemetry/", 297, ACCENT);
        paragraph(g, "The latest 100 recordings and each layout's archived best are available in the viewer. Older JSON files stay on disk. CSV exports use meters, seconds and explicit speed units. Rebind keys in Minecraft Controls.", 318, MUTED);
    }
    private void drawGuide(GuiGraphicsExtractor g) {
        text(g, "01 / CREATE YOUR TRACK", 2, ACCENT);
        paragraph(g, "Open Tracks and create a draft. Stand or sit in your boat at the center of the start line, look down the course, then press K. Drive to each sector boundary and press K again. Save in the editor. For a sprint, set a separate finish there.", 23, TEXT);
        text(g, "02 / TRAIN", 129, ACCENT);
        paragraph(g, "Approach the start from behind its arrow. Cross every sector in order, then finish. Circuits start the next lap immediately. R aborts and re-arms timing without teleporting. New session clears timing records for this session only.", 150, TEXT);
        text(g, "03 / READ YOUR PACE", 244, ACCENT);
        paragraph(g, "Negative green delta means faster. The HUD appears after crossing the start. Sector flashes compare with that sector on the session best complete lap. A quicker sector plays a chime. Optimal remains a separate analysis of the best individual sectors.", 265, TEXT);
        text(g, "04 / ANALYZE", 371, ACCENT);
        paragraph(g, "Analysis shows local recordings for the selected track revision. Inspect speed, corner speed, drift, steering, collisions and the racing line. Hover the graph to move the replay cursor. Export CSV for external analysis. The cyan reference is the archived best lap.", 392, TEXT);
        text(g, "DEFAULT KEYS", 498, ACCENT);
        paragraph(g, "B dashboard / R retry / H HUD / J racing line / K place draft gate. All keys are rebindable. Single-player pause freezes the timer; multiplayer menus do not pause the race. Exiting the boat, death, changing worlds and large corrections invalidate an active lap.", 519, MUTED);
        paragraph(g, "Gate order checks cannot prove that you stayed on the track between gates. Add sector gates at corners and possible shortcuts. These timings are for personal practice, not server-verified race results.", 625, MUTED);
    }
    private void paragraph(GuiGraphicsExtractor g, String value, int offset, int color) {
        g.textWithWordWrap(font, Component.literal(value), left + 2, y(offset), span - 8, color);
    }
    private int contentHeight() {
        return switch (tab) {
            case 0 -> Math.max(160, trainingMapHeight() + 78) + 40 + (mod.race.track() == null ? 1 : mod.race.track().sectorCount()) * 15;
            case 1 -> mod.draft == null ? 345 : 490;
            case 2 -> viewed == null ? 120 : analysisDetails() + 410 + viewed.splits().size() * 15;
            case 3 -> 410;
            default -> 730;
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
        if (event.y() >= height - 30 && event.x() > left + span - 48) { onClose(); return true; }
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
