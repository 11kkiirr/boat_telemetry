package dev.boattrainer.client;

import java.util.Map;
import dev.boattrainer.core.Settings;
import dev.boattrainer.core.RaceEngine;
import net.minecraft.client.resources.language.I18n;

/** Minecraft language resources are resolved when drawn, including persistent engine diagnostics. */
public final class Texts {
    private static final Map<String, String> PREFIX_KEYS = Map.ofEntries(
            Map.entry("CSV export queued: ", "message.export"),
            Map.entry("Cannot create telemetry directory: ", "message.directory"),
            Map.entry("Cannot read archived bests: ", "message.read_best"),
            Map.entry("Skipped unreadable archived best: ", "message.skip_best"),
            Map.entry("Skipped unreadable recording: ", "message.skip_lap"),
            Map.entry("Cannot read lap history: ", "message.read_laps"),
            Map.entry("Telemetry save failed: ", "message.save"),
            Map.entry("Cannot read course; original file preserved: ", "message.read_course"),
            Map.entry("Cannot read courses: ", "message.read_courses"),
            Map.entry("Legacy import incomplete; original files preserved: ", "message.legacy_import"),
            Map.entry("Cannot open course library: ", "message.open_library"));
    private Texts() { }
    public static String tr(String key, Object... arguments) {
        return I18n.get("boat_telemetry." + key, arguments);
    }
    public static String unit(Settings settings) { return tr(settings.kmh ? "unit.kmh" : "unit.mps"); }
    public static String diagnostic(String message) {
        for (var entry : PREFIX_KEYS.entrySet()) {
            String prefix = entry.getKey();
            if (message.startsWith(prefix)) return tr(entry.getValue(), message.substring(prefix.length()));
        }
        String sectorPrefix = "Sector gate ", sectorSuffix = " placed";
        if (message.startsWith(sectorPrefix) && message.endsWith(sectorSuffix))
            return tr("message.sector_placed", message.substring(sectorPrefix.length(), message.length() - sectorSuffix.length()));
        return switch (message) {
            case "Save or discard the draft before reloading files" -> tr("message.reload_draft");
            case "Loading courses and records" -> tr("message.loading");
            case "Telemetry library scan did not finish before shutdown." -> tr("message.library_shutdown");
            case "Ready" -> tr("message.ready");
            case "Lap aborted; cross the start gate to retry" -> tr("message.abort");
            case "Lap aborted; cross start to retry" -> tr("message.abort_short");
            case "Track editor opened" -> tr("message.editor");
            case "Lap invalidated: boat changed" -> tr("message.boat");
            case "Lap invalidated: left the boat" -> tr("message.left_boat");
            case "Lap invalidated: teleport or capture gap" -> tr("message.teleport");
            case RaceEngine.BACKWARDS_MESSAGE -> tr("message.backwards");
            case "Lap invalidated: missing sector gate" -> tr("message.missing");
            case "Lap invalidated: wrong sector order" -> tr("message.order");
            case "Lap invalidated: course is too short" -> tr("message.short");
            case "Lap invalidated: 30 minute recording limit" -> tr("message.limit");
            case "No track selected" -> tr("message.no_track");
            case "Cross the start gate in the marked direction" -> tr("message.start");
            case "This track belongs to another dimension" -> tr("message.world");
            case "Enter the draft's dimension first" -> tr("message.draft_world");
            case "Create a track draft in the dashboard first" -> tr("message.need_draft");
            case "Start gate placed; look in the driving direction when placing gates" -> tr("message.placed_start");
            case "Maximum 32 sector gates reached" -> tr("message.sector_limit");
            case "Enter a world to create a track" -> tr("message.enter_world");
            case "Select a saved track first" -> tr("message.select_saved");
            case "Storage needs attention; see the game log" -> tr("message.storage");
            case "Gate placed; direction follows your view, not the boat's heading" -> tr("message.placed");
            case "Place a finish gate first" -> tr("message.finish_first");
            case "Invalid track" -> tr("message.invalid_track");
            case "A circuit needs at least one sector gate (maximum 32)" -> tr("message.circuit");
            case "Gate centers must be at least one block apart" -> tr("message.spacing");
            case "Invalid gate geometry" -> tr("message.geometry");
            case "Cannot read settings.json; defaults are active. File preserved." -> tr("message.read_settings");
            case "Cannot read tracks.json; original file preserved. Restore it before saving tracks." -> tr("message.read_tracks");
            case "Storage needs attention; track was not saved." -> tr("message.unsaved");
            case "Telemetry writes have not finished before shutdown." -> tr("message.shutdown");
            default -> message; // Unknown technical details and user content remain intact.
        };
    }
}
