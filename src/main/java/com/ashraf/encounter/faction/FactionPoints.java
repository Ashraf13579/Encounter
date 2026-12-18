package com.ashraf.encounter.faction;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;

/** A player's points per faction id (string form of the faction's id). Immutable: changes make a new object. Saved with the player. */
public record FactionPoints(Map<String, Integer> points) {
    public static final FactionPoints EMPTY = new FactionPoints(Map.of());
    public static final Codec<FactionPoints> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(FactionPoints::new, FactionPoints::points);

    public int get(String faction, int start) {
        return points.getOrDefault(faction, start);
    }

    public FactionPoints with(String faction, int value) {
        Map<String, Integer> m = new HashMap<>(points);
        m.put(faction, value);
        return new FactionPoints(Map.copyOf(m));
    }
}
