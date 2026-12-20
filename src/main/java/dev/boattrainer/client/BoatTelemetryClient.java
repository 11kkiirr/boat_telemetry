package dev.boattrainer.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.boattrainer.core.*;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BoatTelemetryClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("Boat Telemetry");
    public record TimedNotice(RaceEngine.Notice notice, long until) { }
    private TimedNotice checkpointFlash;
    private boolean improvementSound;
    public final WorldGuides guides = new WorldGuides();
    public TelemetryStore store;
    public RaceEngine race;
    public Track selected;
    public TrackDraft draft;
    public volatile String status = "Ready";
    public double speed;
    private String context = "";
    private UUID boatId;
    private long lastNanos;
    private double clock;
    private double lastYaw;
    private KeyMapping dashboard, restart, hud, line, mark;

    @Override public void onInitializeClient() {
        store = new TelemetryStore(FabricLoader.getInstance().getGameDir().resolve("boat-telemetry"), message -> {
            LOGGER.error(message);
            status = message;
        });
        store.load();
        race = new RaceEngine(store::record, this::notice);
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("boat_telemetry", "training"));
        dashboard = key("dashboard", InputConstants.KEY_B, category);
        restart = key("restart", InputConstants.KEY_R, category);
        hud = key("hud", InputConstants.KEY_H, category);
        line = key("line", InputConstants.KEY_J, category);
        mark = key("mark", InputConstants.KEY_K, category);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("boat_telemetry", "training"), new TrainingHud(this));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> { store.saveSettings(); store.close(); ChartTexture.shutdown(); });
        LOGGER.info("Boat Telemetry initialized; local data: {}", store.root());
    }
    private KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.boat_telemetry." + name, InputConstants.Type.KEYBOARD, code, category));
    }
    private void tick(Minecraft client) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.05 : (now - lastNanos) / 1e9;
        lastNanos = now;
        while (dashboard.consumeClick()) if (client.gui.screen() == null) client.gui.setScreen(new TrainingScreen(this));
        while (restart.consumeClick()) { race.abort("Lap aborted; cross the start gate to retry"); checkpointFlash = null; }
        while (hud.consumeClick()) { settings().hud = !settings().hud; store.saveSettings(); }
        while (line.consumeClick()) { settings().racingLine = !settings().racingLine; store.saveSettings(); }
        while (mark.consumeClick()) markDraft();
        if (client.level == null || client.player == null) {
            if (!context.isEmpty()) { context = ""; race.newSession(null); }
            boatId = null;
            speed = 0;
            return;
        }
        String currentContext = world() + "|" + dimension();
        if (!context.equals(currentContext)) {
            context = currentContext;
            boatId = null;
            if (selected == null || !matches(selected)) selected = store.tracks().stream().filter(this::matches).findFirst().orElse(null);
            race.newSession(selected != null && matches(selected) ? selected : null);
        }
        if (client.isPaused()) return;
        clock += dt;
        if (client.player.getVehicle() instanceof AbstractBoat boat && boat.getControllingPassenger() == client.player
                && boat.isAlive() && !boat.isRemoved() && client.player.isAlive()) {
            if (!boat.getUUID().equals(boatId)) {
                race.abort("Lap invalidated: boat changed");
                boatId = boat.getUUID();
                lastYaw = boat.getYRot();
            }
            var velocity = boat.getDeltaMovement();
            speed = Math.hypot(velocity.x, velocity.z) * 20;
            double yaw = boat.getYRot();
            double velocityYaw = Math.toDegrees(Math.atan2(-velocity.x, velocity.z));
            double drift = speed < 0.5 ? 0 : wrap(velocityYaw - yaw);
            double yawRate = wrap(yaw - lastYaw) / Math.max(dt, 0.001);
            if (draft == null) race.frame(new Sample(clock, new Vec(boat.getX(), boat.getY(), boat.getZ()), speed, yaw, drift, yawRate,
                    client.options.keyLeft.isDown(), client.options.keyRight.isDown(), client.options.keyUp.isDown(),
                    client.options.keyDown.isDown(), boat.horizontalCollision));
            lastYaw = yaw;
        } else {
            race.abort("Lap invalidated: left the boat");
            boatId = null;
            speed = 0;
        }
        guides.draw(this);
        if (improvementSound && settings().sounds) client.getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f, 0.4f));
        improvementSound = false;
    }
    private static double wrap(double degrees) { return ((degrees + 180) % 360 + 360) % 360 - 180; }
    private void notice(RaceEngine.Notice notice) {
        if (notice.kind() == RaceEngine.NoticeKind.MESSAGE) {
            status = notice.text(); checkpointFlash = null; improvementSound = false;
            if (RaceEngine.BACKWARDS_MESSAGE.equals(notice.text())) Minecraft.getInstance().gui.hud.setOverlayMessage(
                    Component.translatable("boat_telemetry.message.wrong_way_short"), false);
            return;
        }
        checkpointFlash = new TimedNotice(notice, System.nanoTime() + 1_000_000_000L);
        improvementSound = notice.delta() != null && notice.delta() < 0;
    }
    public TimedNotice checkpointFlash() {
        return checkpointFlash != null && checkpointFlash.until() > System.nanoTime() ? checkpointFlash : null;
    }
    public void message(String message) {
        status = message;
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal("[Boat Telemetry] " + Texts.diagnostic(message)));
    }
    public Settings settings() { return store.settings(); }
    public String world() {
        var client = Minecraft.getInstance();
        if (client.getSingleplayerServer() != null)
            return "local:" + client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        if (client.getCurrentServer() != null) return "server:" + client.getCurrentServer().ip.toLowerCase(Locale.ROOT);
        return "unknown";
    }
    public String dimension() {
        var level = Minecraft.getInstance().level;
        return level == null ? "unknown" : level.dimension().identifier().toString();
    }
    public boolean matches(Track track) { return track.world().equals(world()) && track.dimension().equals(dimension()); }
    public boolean draftMatches() { return draft != null && draft.world.equals(world()) && draft.dimension.equals(dimension()); }
    public void select(Track track) {
        selected = track;
        race.newSession(track != null && matches(track) ? track : null);
        checkpointFlash = null;
        improvementSound = false;
        status = track == null ? "No track selected" : matches(track) ? "Cross the start gate in the marked direction" : "This track belongs to another world or dimension";
    }
    public List<Lap> laps() { return store.laps(selected); }
    public Lap archivedBest() { return store.best(selected); }
    public Lap guideLap() { return race.best() != null ? race.best() : archivedBest(); }
    public Gate captureGate() {
        var player = Minecraft.getInstance().player;
        if (player == null || !draftMatches()) throw new IllegalArgumentException("Enter the draft's world and dimension first");
        var entity = player.getVehicle() instanceof AbstractBoat boat ? boat : player;
        return new Gate(new Vec(entity.getX(), entity.getY(), entity.getZ()), player.getYRot(), settings().gateWidth, settings().gateHeight);
    }
    public void markDraft() {
        if (draft == null) { message("Create a track draft in the dashboard first"); return; }
        try {
            Gate gate = captureGate();
            if (draft.start == null) { draft.start = gate; message("Start gate placed; look in the driving direction when placing gates"); }
            else if (draft.sectors.size() < 32) { draft.sectors.add(gate); message("Sector gate " + draft.sectors.size() + " placed"); }
            else message("Maximum 32 sector gates reached");
        } catch (IllegalArgumentException e) { message(e.getMessage()); }
    }
}
