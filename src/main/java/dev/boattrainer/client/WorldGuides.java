package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import dev.boattrainer.core.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Native depth-tested gizmos; all trajectory geometry is cached until the reference lap changes. */
public final class WorldGuides {
    private record Piece(Vec center, Gizmo gizmo) { }
    private final Map<Long, List<Piece>> cells = new HashMap<>();
    private Lap cached;
    private int lastSubmitted;
    private int lastGates;
    public int submittedStrips() { return lastSubmitted; }
    public int submittedGates() { return lastGates; }

    public void draw(BoatTelemetryClient mod) {
        var client = Minecraft.getInstance();
        lastSubmitted = lastGates = 0;
        if (client.level == null || client.player == null) return;
        Vec eye = new Vec(client.player.getX(), client.player.getY(), client.player.getZ());
        try (var ignored = client.collectPerTickGizmos()) {
            if (mod.settings().gateMarkers && mod.draftMatches()) {
                var gates = mod.draft.gates();
                for (int i = 0; i < gates.size(); i++) {
                    Gate gate = gates.get(i);
                    if (eye.distance(gate.center()) > 160) continue;
                    boolean start = gate == mod.draft.start, finish = mod.draft.sprint && gate == mod.draft.finish;
                    int index = start ? 0 : finish ? mod.draft.sectors.size() + 1 : mod.draft.sectors.indexOf(gate) + 1;
                    int color = start ? 0xFF63E6B4 : finish ? 0xFFCAAEFF : 0xFFFFC76A;
                    drawGate(gate, start ? tr("gizmo.start") : finish ? tr("gizmo.finish") : tr("gizmo.sector", index), color, index == mod.draft.selectedGate);
                    lastGates++;
                }
            }
            Lap lap = mod.race.track() == null ? null : mod.guideLap();
            if (lap != cached) rebuild(lap);
            if (mod.settings().racingLine && mod.draft == null && lap != null) {
                int cx = cell(eye.x()), cz = cell(eye.z());
                outer: for (int x = cx - 3; x <= cx + 3; x++) for (int z = cz - 3; z <= cz + 3; z++) {
                    for (Piece piece : cells.getOrDefault(key(x, z), List.of())) {
                        if (eye.distance(piece.center()) > 96) continue;
                        Gizmos.addGizmo(piece.gizmo());
                        if (++lastSubmitted >= 1200) break outer;
                    }
                }
            }
            if (mod.draft == null && mod.settings().ghost && mod.race.state() == RaceEngine.State.RUNNING && mod.race.best() != null
                    && mod.race.elapsed() <= mod.race.best().duration()) {
                Sample ghost = mod.race.best().atTime(mod.race.elapsed());
                if (eye.distance(ghost.position()) < 96) {
                    Vec p = ghost.position();
                    Gizmos.cuboid(new AABB(p.x() - 0.65, p.y() + 0.1, p.z() - 0.65, p.x() + 0.65, p.y() + 0.45, p.z() + 0.65),
                            GizmoStyle.strokeAndFill(0xC8C7B5FF, 1.5f, 0x28C7B5FF));
                }
            }
        }
    }
    private void rebuild(Lap lap) {
        cached = lap;
        cells.clear();
        for (var strip : RibbonGeometry.build(lap, 0.85)) {
            Vec3 a = vector(strip.leftA()), b = vector(strip.rightA()), c = vector(strip.rightB()), d = vector(strip.leftB());
            Gizmo gizmo = (primitives, alpha) -> primitives.addQuad(a, d, c, b, strip.color());
            cells.computeIfAbsent(key(cell(strip.center().x()), cell(strip.center().z())), k -> new ArrayList<>())
                    .add(new Piece(strip.center(), gizmo));
        }
    }
    private static int cell(double position) { return (int) Math.floor(position / 32); }
    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xFFFFFFFFL); }
    private static Vec3 vector(Vec v) { return new Vec3(v.x(), v.y(), v.z()); }
    private static void drawGate(Gate gate, String label, int color, boolean selected) {
        Vec a = gate.edge(-gate.width() / 2), b = gate.edge(gate.width() / 2);
        double low = gate.center().y() - gate.height() / 2, high = gate.center().y() + gate.height() / 2;
        Vec3 bottomA = new Vec3(a.x(), low, a.z()), bottomB = new Vec3(b.x(), low, b.z());
        Vec3 topA = new Vec3(a.x(), high, a.z()), topB = new Vec3(b.x(), high, b.z());
        Gizmos.rect(bottomA, bottomB, topB, topA, GizmoStyle.strokeAndFill(color, selected ? 3 : 1.8f, (color & 0xFFFFFF) | 0x18000000));
        Gizmos.line(vector(a), vector(b), color, selected ? 3 : 2);
        Vec3 center = vector(gate.center()).add(0, 0.3, 0);
        Gizmos.arrow(center, center.add(gate.nx() * 3.5, 0, gate.nz() * 3.5), color, 2.5f);
        Gizmos.billboardText(label, new Vec3(gate.center().x(), high + 0.4, gate.center().z()),
                TextGizmo.Style.forColorAndCentered(color).withScale(0.7f));
    }
}
