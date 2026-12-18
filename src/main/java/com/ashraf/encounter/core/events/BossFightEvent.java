package com.ashraf.encounter.core.events;

import com.ashraf.encounter.boss.BossEntity;
import java.util.Set;
import java.util.UUID;
import net.neoforged.bus.api.Event;

/**
 * Boss fight events, posted on {@code NeoForge.EVENT_BUS} (server side) so quests, WMD, Fantasia or any mod can react.
 * Read-only: changing the boss from a listener is allowed, cancelling is not supported.
 */
public abstract class BossFightEvent extends Event {
    private final BossEntity boss;

    protected BossFightEvent(BossEntity boss) {
        this.boss = boss;
    }

    public BossEntity getBoss() { return boss; }

    /** The fight became engaged. {@code players} is the count used for scaling (players near the boss's home). */
    public static final class Start extends BossFightEvent {
        private final int players;
        public Start(BossEntity boss, int players) { super(boss); this.players = players; }
        public int getPlayers() { return players; }
    }

    /** The boss entered a new phase. */
    public static final class PhaseChange extends BossFightEvent {
        private final int from, to;
        private final String phaseId;
        public PhaseChange(BossEntity boss, int from, int to, String phaseId) { super(boss); this.from = from; this.to = to; this.phaseId = phaseId; }
        public int getFrom() { return from; }
        public int getTo() { return to; }
        public String getPhaseId() { return phaseId; }
    }

    /** The boss died. {@code participants}: players who damaged it plus their party members who were near (D9). */
    public static final class Defeated extends BossFightEvent {
        private final Set<UUID> participants;
        public Defeated(BossEntity boss, Set<UUID> participants) { super(boss); this.participants = Set.copyOf(participants); }
        public Set<UUID> getParticipants() { return participants; }
    }

    /** The fight was lost (everyone died, ran or the boss was dragged away) or reset by command; the boss is reset. */
    public static final class Wiped extends BossFightEvent {
        public Wiped(BossEntity boss) { super(boss); }
    }
}
