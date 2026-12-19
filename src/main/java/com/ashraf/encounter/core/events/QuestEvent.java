package com.ashraf.encounter.core.events;

import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * Quest happenings (0.8, D118), posted on {@code NeoForge.EVENT_BUS}, server side. {@code player} is who caused it (null when a
 * command or the server did, e.g. a party quest completed by a member's kill still names that member); {@code party} is the party
 * that owns the quest, or null for a personal quest.
 */
public abstract class QuestEvent extends Event {
    private final ResourceLocation quest;
    private final ServerPlayer player;
    private final UUID party;

    protected QuestEvent(ResourceLocation quest, ServerPlayer player, UUID party) {
        this.quest = quest;
        this.player = player;
        this.party = party;
    }

    public ResourceLocation getQuest() { return quest; }
    public ServerPlayer getPlayer() { return player; }
    public UUID getParty() { return party; }
    public boolean isPartyQuest() { return party != null; }

    public static final class Accepted extends QuestEvent {
        public Accepted(ResourceLocation q, ServerPlayer p, UUID party) { super(q, p, party); }
    }

    /** An objective's count changed: {@code stage} and {@code objective} index it in the quest file. */
    public static final class Progress extends QuestEvent {
        private final int stage, objective, count, target;

        public Progress(ResourceLocation q, ServerPlayer p, UUID party, int stage, int objective, int count, int target) {
            super(q, p, party);
            this.stage = stage;
            this.objective = objective;
            this.count = count;
            this.target = target;
        }

        public int getStage() { return stage; }
        public int getObjective() { return objective; }
        public int getCount() { return count; }
        public int getTarget() { return target; }
    }

    /** Stage {@code stage} was finished (the quest goes on with the next one, or completes). */
    public static final class StageCompleted extends QuestEvent {
        private final int stage;

        public StageCompleted(ResourceLocation q, ServerPlayer p, UUID party, int stage) {
            super(q, p, party);
            this.stage = stage;
        }

        public int getStage() { return stage; }
    }

    public static final class Completed extends QuestEvent {
        public Completed(ResourceLocation q, ServerPlayer p, UUID party) { super(q, p, party); }
    }

    public static final class Abandoned extends QuestEvent {
        public Abandoned(ResourceLocation q, ServerPlayer p, UUID party) { super(q, p, party); }
    }
}
