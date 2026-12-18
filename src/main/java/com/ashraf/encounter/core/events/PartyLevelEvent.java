package com.ashraf.encounter.core.events;

import java.util.UUID;
import net.neoforged.bus.api.Event;

/** A party reached a new level (0.3, D16). Posted on {@code NeoForge.EVENT_BUS}, server side, after the XP was added. */
public final class PartyLevelEvent extends Event {
    private final UUID party;
    private final int oldLevel, newLevel;

    public PartyLevelEvent(UUID party, int oldLevel, int newLevel) {
        this.party = party;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
    }

    public UUID getParty() { return party; }
    public int getOldLevel() { return oldLevel; }
    public int getNewLevel() { return newLevel; }
}
