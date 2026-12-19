package com.ashraf.encounter.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;

/**
 * The quests one owner has (a player for personal quests, a party for party quests, D114): the active ones with their progress and
 * the completed ones with how often and when. Immutable: every change returns a new book. Pure logic for JUnit.
 */
public record QuestBook(Map<String, QuestProgress> active, Map<String, Done> done) {
    public static final QuestBook EMPTY = new QuestBook(Map.of(), Map.of());
    /** D128. */
    public static final int MAX_ACTIVE = 64;

    /** How often a quest was completed and when the last time was (ms since the epoch). */
    public record Done(int times, long last) {
        public static final Codec<Done> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("times").forGetter(Done::times),
                Codec.LONG.fieldOf("last").forGetter(Done::last)
        ).apply(i, Done::new));
    }

    public static final Codec<QuestBook> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, QuestProgress.CODEC).optionalFieldOf("active", Map.of()).forGetter(QuestBook::active),
            Codec.unboundedMap(Codec.STRING, Done.CODEC).optionalFieldOf("done", Map.of()).forGetter(QuestBook::done)
    ).apply(i, QuestBook::new));

    public boolean isActive(String id) { return active.containsKey(id); }
    public boolean everDone(String id) { return done.containsKey(id); }

    /** Why this book cannot take quest {@code id} now, or null if it can (prerequisites are checked elsewhere). */
    public String cannotTake(String id, QuestDef def, long nowMs) {
        if (active.containsKey(id)) return "already on it";
        if (active.size() >= MAX_ACTIVE) return "too many quests at once (" + MAX_ACTIVE + ")";
        Done d = done.get(id);
        if (d == null) return null;
        if (!def.repeatable()) return "already done";
        long wait = d.last() + def.cooldown() * 1000L - nowMs;
        return wait > 0 ? "again in " + formatWait(wait) : null;
    }

    /** "2 h 5 min", "4 min", "30 s". */
    public static String formatWait(long ms) {
        long s = Math.max(1, (ms + 999) / 1000);
        if (s < 60) return s + " s";
        long m = s / 60;
        if (m < 60) return m + " min";
        return (m / 60) + " h" + (m % 60 == 0 ? "" : " " + (m % 60) + " min");
    }

    public QuestBook with(String id, QuestProgress p) {
        Map<String, QuestProgress> a = new HashMap<>(active);
        a.put(id, p);
        return new QuestBook(Map.copyOf(a), done);
    }

    public QuestBook without(String id) {
        if (!active.containsKey(id)) return this;
        Map<String, QuestProgress> a = new HashMap<>(active);
        a.remove(id);
        return new QuestBook(Map.copyOf(a), done);
    }

    /** Moves {@code id} from active to done (one more time, now). */
    public QuestBook complete(String id, long nowMs) {
        Map<String, QuestProgress> a = new HashMap<>(active);
        a.remove(id);
        Map<String, Done> d = new HashMap<>(done);
        Done old = d.get(id);
        d.put(id, new Done(old == null ? 1 : old.times() + 1, nowMs));
        return new QuestBook(Map.copyOf(a), Map.copyOf(d));
    }

    /** Forgets a quest entirely (active and done): {@code /encounter quest reset}. */
    public QuestBook reset(String id) {
        Map<String, QuestProgress> a = new HashMap<>(active);
        Map<String, Done> d = new HashMap<>(done);
        a.remove(id);
        d.remove(id);
        return new QuestBook(Map.copyOf(a), Map.copyOf(d));
    }
}
