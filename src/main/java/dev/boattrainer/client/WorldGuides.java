package dev.boattrainer.client;

import dev.boattrainer.core.*;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;

/** Uses the vanilla particle pipeline, so guides work across rendering backends. */
public final class WorldGuides {
    private WorldGuides() { }
    public static void draw(BoatTelemetryClient mod) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        Vec eye = new Vec(client.player.getX(), client.player.getY(), client.player.getZ());
        int budget = 180;
        if (mod.settings().gateMarkers) {
            var gates = new ArrayList<Gate>();
            if (mod.draftMatches()) gates.addAll(mod.draft.gates());
            else if (mod.race.track() != null) {
                gates.add(mod.race.track().start());
                gates.addAll(mod.race.track().sectors());
                if (!mod.race.track().circuit()) gates.add(mod.race.track().finish());
            }
            for (int i = 0; i < gates.size() && budget > 0; i++) {
                Gate gate = gates.get(i);
                if (eye.distance(gate.center()) > 80) continue;
                int color = i == 0 ? 0x44E6BC : 0xFFC76A;
                int steps = Math.min(24, (int) Math.ceil(gate.width()));
                for (int j = 0; j <= steps && budget-- > 0; j++) {
                    Vec edge = gate.edge(-gate.width() / 2 + gate.width() * j / steps);
                    particle(edge, 0.1, color, 0.8f);
                }
                for (int j = 1; j <= 4 && budget-- > 0; j++) {
                    particle(new Vec(gate.center().x() + gate.nx() * j, gate.center().y(), gate.center().z() + gate.nz() * j),
                            0.3, color, 1);
                }
                for (double sign : new double[] {-1, 1}) for (int j = 1; j <= Math.min(4, gate.height() / 2) && budget-- > 0; j++)
                    particle(gate.edge(sign * gate.width() / 2), j, color, 0.8f);
            }
        }
        Lap best = mod.guideLap();
        if (best == null || mod.race.track() == null) return;
        if (mod.settings().racingLine) {
            Vec previous = null;
            for (Sample sample : best.samples()) {
                Vec p = sample.position();
                if (eye.distance(p) > 64 || previous != null && previous.distance(p) < 2) continue;
                if (--budget < 0) break;
                particle(p, 0.2, 0x51D9ED, 0.65f);
                previous = p;
            }
        }
        if (mod.settings().ghost && mod.race.state() == RaceEngine.State.RUNNING && mod.race.best() != null
                && mod.race.elapsed() <= mod.race.best().duration()) {
            Sample ghost = mod.race.best().atTime(mod.race.elapsed());
            if (eye.distance(ghost.position()) < 96) {
                particle(ghost.position(), 0.5, 0xC7B5FF, 2);
                particle(ghost.position(), 1.0, 0xC7B5FF, 1.5f);
            }
        }
    }
    private static void particle(Vec p, double yOffset, int color, float size) {
        Minecraft.getInstance().level.addAlwaysVisibleParticle(new DustParticleOptions(color, size), true,
                p.x(), p.y() + yOffset, p.z(), 0, 0, 0);
    }
}
