package dev.boattrainer.client;

import static dev.boattrainer.client.Texts.tr;

import dev.boattrainer.core.Gate;
import dev.boattrainer.core.Track;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class TrackDraft {
    public String id = UUID.randomUUID().toString();
    public String name = tr("track.default");
    public String world;
    public String dimension;
    public int revision = 1;
    public boolean sprint;
    public Gate start;
    public Gate finish;
    public final List<Gate> sectors = new ArrayList<>();
    public int selectedGate;

    public TrackDraft(String world, String dimension) { this.world = world; this.dimension = dimension; }
    public static TrackDraft edit(Track track) {
        TrackDraft draft = new TrackDraft(track.world(), track.dimension());
        draft.id = track.id();
        draft.name = track.name();
        draft.revision = track.revision() + 1;
        draft.sprint = !track.circuit();
        draft.start = track.start();
        draft.finish = track.finish();
        draft.sectors.addAll(track.sectors());
        return draft;
    }
    public Track build() {
        if (sprint && finish == null) throw new IllegalArgumentException("Place a finish gate first");
        return new Track(id, name.strip(), world, dimension, revision, start, sectors, sprint ? finish : null);
    }
    public List<Gate> gates() {
        List<Gate> all = new ArrayList<>();
        if (start != null) all.add(start);
        all.addAll(sectors);
        if (sprint && finish != null) all.add(finish);
        return all;
    }
}
