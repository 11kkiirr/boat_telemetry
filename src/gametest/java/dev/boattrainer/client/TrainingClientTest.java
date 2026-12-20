package dev.boattrainer.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.boattrainer.core.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Real renderer and widget smoke test, with telemetry injected only into the test's local library. */
public final class TrainingClientTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        BoatTelemetryClient mod = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(e -> e instanceof BoatTelemetryClient).map(e -> (BoatTelemetryClient) e).findFirst().orElseThrow();
        context.runOnClient(client -> client.options.renderDistance().set(4));
        selectLanguage(context, "en_us");
        try (var world = context.worldBuilder().create()) {
            // Exercise the real boat/controller/tick adapter on ice before the viewer fixtures.
            world.getServer().runCommand("forceload add -8 -8 8 80");
            world.getServer().runCommand("fill -8 -60 -8 8 -60 80 minecraft:blue_ice");
            world.getServer().runCommand("tp @p 0 -58 -3 0 0");
            world.getServer().runCommand("summon minecraft:oak_boat 0 -59 -3 {Tags:[\"boat_training_test\"]}");
            world.getServer().runCommand("ride @p mount @e[tag=boat_training_test,limit=1]");
            context.waitFor(client -> client.player != null && client.player.getVehicle()
                    instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat);
            context.runOnClient(client -> {
                Track sprint = new Track(UUID.randomUUID().toString(), "Ice Sprint Test", mod.world(), mod.dimension(), 1,
                        gate(0, 0, 0), List.of(gate(0, 8, 0)), gate(0, 16, 0));
                mod.store.saveTrack(sprint);
                mod.select(sprint);
                if (mod.race.startedAttempt()) throw new AssertionError("Race HUD was activated before crossing start");
            });
            context.waitTicks(3);
            context.runOnClient(client -> {
                if (mod.guides.submittedGates() != 0) throw new AssertionError("Course gates leaked into gameplay");
            });
            context.takeScreenshot("armed-no-race-hud");
            context.getInput().lookAt(0, 0);
            context.getInput().holdKey(options -> options.keyUp);
            try { context.waitFor(client -> mod.race.completed() == 1, 200); }
            finally { context.getInput().releaseKey(options -> options.keyUp); }
            context.runOnClient(client -> {
                if (mod.race.best() == null || mod.race.best().splits().size() != 2 || mod.laps().size() != 1)
                    throw new AssertionError("Physical ice boat run did not produce a timed, recorded lap");
            });
            context.waitFor(client -> mod.checkpointFlash() == null, 80);
            context.takeScreenshot("time-attack-hud");
            world.getServer().runCommand("ride @p dismount");
            context.runOnClient(client -> {
                mod.draft = new TrackDraft(mod.world(), mod.dimension());
                mod.draft.start = gate(0, 35, 0);
                mod.draft.sectors.add(gate(0, 55, 0));
            });
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (mod.guides.submittedGates() != 2) throw new AssertionError("Editor did not submit both gate gizmos");
            });
            context.takeScreenshot("editor-gizmos");
            context.runOnClient(client -> {
                mod.draft = null;
                Track track = new Track(UUID.randomUUID().toString(), "Glacier Practice Circuit", mod.world(), mod.dimension(), 1,
                        gate(0, 0, 0), List.of(gate(30, 40, 90), gate(-20, 80, 180)), null);
                mod.store.saveTrack(track);
                mod.select(track);
                mod.store.record(demoLap(track, 26.4, 1));
                mod.store.record(demoLap(track, 27.8, 1.03));
            });
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (mod.guides.submittedGates() != 0 || mod.guides.submittedStrips() == 0)
                    throw new AssertionError("Racing ribbon must be visible without editor gates");
            });
            world.getServer().runCommand("gamemode creative @p");
            world.getServer().runCommand("tp @p 42 -54 32 0 38");
            context.waitTicks(4);
            context.takeScreenshot("racing-ribbon");
            context.runOnClient(client -> client.gui.setScreen(new TrainingScreen(mod)));
            context.waitTicks(5);
            context.takeScreenshot("training-dashboard");
            clickTab(context, 2);
            context.waitTicks(20);
            context.takeScreenshot("telemetry-analysis");
            int built = Charts.rasterBuilds();
            pressButton(context, "Play replay");
            context.waitTicks(20);
            context.runOnClient(client -> {
                if (Charts.rasterBuilds() != built) throw new AssertionError("Replay rebuilt static chart geometry");
            });
            pressButton(context, "Pause replay");
            pressButton(context, "Expand charts");
            context.waitTicks(20);
            context.takeScreenshot("expanded-telemetry-charts");
            context.runOnClient(client -> client.gui.screen().mouseScrolled(100, 80, 0, 3));
            context.waitTicks(10);
            context.takeScreenshot("zoomed-telemetry-map");
            pressButton(context, "Speed");
            context.waitTicks(10);
            context.takeScreenshot("expanded-speed-graph");
            context.runOnClient(client -> client.gui.screen().onClose());
            context.runOnClient(client -> {
                var screen = (TrainingScreen) client.gui.screen();
                screen.mouseScrolled(100, 100, 0, -8);
            });
            context.waitTicks(3);
            context.takeScreenshot("telemetry-sectors-and-turns");
            clickTab(context, 1);
            context.runOnClient(client -> {
                Button create = client.gui.screen().children().stream()
                        .filter(w -> w instanceof Button b && b.getMessage().getString().equals("New track"))
                        .map(w -> (Button) w).findFirst().orElseThrow();
                create.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
                if (mod.draft == null) throw new AssertionError("New track did not open an editor draft");
                mod.draft.start = gate(0, 0, 0);
                mod.draft.sectors.add(gate(0, 40, 0));
            });
            context.waitTicks(3);
            context.takeScreenshot("track-editor");
            context.getInput().resizeWindow(640, 480);
            context.waitTicks(3);
            context.takeScreenshot("compact-track-editor");
            clickTab(context, 3);
            context.waitTicks(2);
            context.takeScreenshot("training-settings");
            selectLanguage(context, "uk_ua");
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> {
                if (!Texts.tr("tab.training").equals("Тренування")
                        || !Texts.unit(mod.settings()).equals(mod.settings().kmh ? "км/год" : "м/с"))
                    throw new AssertionError("Ukrainian resources did not load");
                if (!Texts.diagnostic("Lap invalidated: gate crossed backwards").contains("зворотному"))
                    throw new AssertionError("Reverse crossing status was not translated");
                int savedLaps = mod.laps().size();
                Gate start = mod.selected.start();
                Vec before = new Vec(start.center().x() - start.nx(), start.center().y(), start.center().z() - start.nz());
                Vec after = new Vec(start.center().x() + start.nx(), start.center().y(), start.center().z() + start.nz());
                mod.race.abort("Retry");
                mod.race.frame(probe(0, before)); mod.race.frame(probe(0.5, after)); mod.race.frame(probe(1, before));
                if (mod.race.state() != RaceEngine.State.ARMED || mod.race.startedAttempt()
                        || mod.checkpointFlash() != null || !mod.status.equals(RaceEngine.BACKWARDS_MESSAGE)
                        || mod.laps().size() != savedLaps)
                    throw new AssertionError("Backwards crossing did not cancel the client attempt cleanly");
                client.gui.setScreen(new TrainingScreen(mod));
            });
            context.waitTicks(5);
            context.takeScreenshot("ukrainian-training");
            clickTab(context, 2);
            context.waitTicks(15);
            context.takeScreenshot("ukrainian-analysis");
            pressButton(context, "Відкрити графіки");
            context.waitTicks(15);
            context.takeScreenshot("ukrainian-map");
            pressButton(context, "Швидкість");
            context.waitTicks(10);
            context.takeScreenshot("ukrainian-speed");
            context.runOnClient(client -> client.gui.screen().onClose());
            clickTab(context, 1);
            context.waitTicks(3);
            context.takeScreenshot("ukrainian-editor");
            context.getInput().resizeWindow(640, 480);
            context.waitTicks(3);
            context.takeScreenshot("ukrainian-compact-editor");
            clickTab(context, 4);
            context.waitTicks(3);
            context.takeScreenshot("ukrainian-guide");
            context.runOnClient(client -> client.gui.screen().mouseScrolled(100, 100, 0, -100));
            context.waitTicks(3);
            context.takeScreenshot("ukrainian-guide-bottom");
            clickTab(context, 3);
            context.waitTicks(3);
            context.takeScreenshot("ukrainian-settings");
            selectLanguage(context, "en_us");
            context.runOnClient(client -> {
                mod.draft = null;
                client.gui.setScreen(null);
                if (ChartTexture.FAILURES.get() != 0) throw new AssertionError("A chart raster failed to upload");
            });
        }
    }
    private static Sample probe(double time, Vec position) {
        return new Sample(time, position, 2, 0, 0, 0, false, false, false, false, false);
    }
    private static void selectLanguage(ClientGameTestContext context, String code) {
        var reload = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CompletableFuture<Void>>();
        context.runOnClient(client -> {
            if (client.getLanguageManager().getSelected().equals(code)) {
                reload.set(java.util.concurrent.CompletableFuture.completedFuture(null));
                return;
            }
            client.options.languageCode = code;
            client.getLanguageManager().setSelected(code);
            reload.set(client.reloadResourcePacks());
        });
        context.waitFor(client -> reload.get().isDone(), 400);
        reload.get().join();
        context.waitFor(client -> client.gui.overlay() == null, 400);
    }
    private static void pressButton(ClientGameTestContext context, String label) {
        context.runOnClient(client -> {
            Button button = client.gui.screen().children().stream()
                    .filter(w -> w instanceof Button b && b.getMessage().getString().equals(label))
                    .map(w -> (Button) w).findFirst().orElseThrow();
            button.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        });
    }
    private static void clickTab(ClientGameTestContext context, int index) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            int span = Math.min(940, screen.width - 24), left = (screen.width - span) / 2;
            screen.mouseClicked(new MouseButtonEvent(left + (index + 0.5) * (span / 5), 51,
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
        });
    }
    private static Gate gate(double x, double z, double yaw) { return new Gate(new Vec(x, -59, z), yaw, 16, 8); }
    private static Lap demoLap(Track track, double duration, double radiusScale) {
        List<Sample> samples = new ArrayList<>();
        for (int i = 0; i <= 528; i++) {
            double f = i / 528.0, angle = f * Math.PI * 2;
            double speed = 25 + Math.sin(angle * 3) * 11;
            samples.add(new Sample(duration * f, new Vec(Math.sin(angle) * 45 * radiusScale, -59,
                    (1 - Math.cos(angle)) * 40), speed, f * 360, Math.sin(angle * 3) * 20,
                    i % 130 < 80 ? 30 : 0, i % 130 < 80, false, true, false, i > 300 && i < 305));
        }
        return new Lap(UUID.randomUUID().toString(), track.id(), 1, System.currentTimeMillis(), duration,
                List.of(duration * 0.3, duration * 0.65, duration), samples);
    }
}
