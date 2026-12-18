package com.ashraf.encounter.core.events;

import java.util.UUID;
import net.neoforged.bus.api.Event;

/**
 * A party earned XP (0.3, D14). Posted on {@code NeoForge.EVENT_BUS}, server side, after the XP was added. {@code reason} is
 * {@code together}, {@code kill}, {@code boss}, or whatever a caller of {@code PartyProgress.grant} passed (quests: {@code quest}).
 */
public final class PartyXpEvent extends Event {
    private final UUID party;
    private final long amount, newXp;
    private final String reason;

    public PartyXpEvent(UUID party, long amount, long newXp, String reason) {
        this.party = party;
        this.amount = amount;
        this.newXp = newXp;
        this.reason = reason;
    }

    public UUID getParty() { return party; }
    /** XP added, after the party's {@code party_xp_bonus}. */
    public long getAmount() { return amount; }
    public long getNewXp() { return newXp; }
    public String getReason() { return reason; }
}
