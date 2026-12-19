package dev.boattrainer.core;

import java.util.List;
import java.util.UUID;

public record Track(String id, String name, String world, String dimension, int revision,
                    Gate start, List<Gate> sectors, Gate finish) {
    public Track {
        UUID.fromString(id);
        if (name == null || name.isBlank() || name.length() > 48 || world == null || world.isBlank()
                || dimension == null || dimension.isBlank() || revision < 1 || start == null || sectors == null)
            throw new IllegalArgumentException("Invalid track");
        sectors = List.copyOf(sectors);
        if (sectors.size() > 32 || (finish == null && sectors.isEmpty()))
            throw new IllegalArgumentException("A circuit needs at least one sector gate (maximum 32)");
        var gates = new java.util.ArrayList<Gate>();
        gates.add(start);
        gates.addAll(sectors);
        if (finish != null) gates.add(finish);
        for (int i = 0; i < gates.size(); i++) for (int j = i + 1; j < gates.size(); j++) {
            if (gates.get(i).center().distance(gates.get(j).center()) < 1)
                throw new IllegalArgumentException("Gate centers must be at least one block apart");
        }
    }
    public boolean circuit() { return finish == null; }
    public Gate end() { return circuit() ? start : finish; }
    public int sectorCount() { return sectors.size() + 1; }
}
