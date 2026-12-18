package com.ashraf.encounter.core.events;

import java.util.UUID;
import net.neoforged.bus.api.Event;

/** A player joined or left a party (left includes kicked and disbanded). Posted on {@code NeoForge.EVENT_BUS}, server side. */
public abstract class PartyEvent extends Event {
    private final UUID party, player;

    protected PartyEvent(UUID party, UUID player) {
        this.party = party;
        this.player = player;
    }

    public UUID getParty() { return party; }
    public UUID getPlayer() { return player; }

    public static final class Joined extends PartyEvent {
        public Joined(UUID party, UUID player) { super(party, player); }
    }

    public static final class Left extends PartyEvent {
        public Left(UUID party, UUID player) { super(party, player); }
    }
}
