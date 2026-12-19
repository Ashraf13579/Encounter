package com.ashraf.encounter.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a player carries (saved with the player, kept through death): their personal quests (D114) and their flags (D125). Immutable.
 * Rewards owed to an offline party member live in {@link PartyQuestData} (an offline player's data cannot be changed).
 */
public record PlayerQuests(QuestBook book, Set<String> flags, List<String> tracked) {
    public static final PlayerQuests EMPTY = new PlayerQuests(QuestBook.EMPTY, Set.of(), List.of());
    /** D125; D130 (tracked quests). */
    public static final int MAX_FLAGS = 512, MAX_FLAG = 96, MAX_TRACKED = 3;

    public static final Codec<PlayerQuests> CODEC = RecordCodecBuilder.create(i -> i.group(
            QuestBook.CODEC.optionalFieldOf("book", QuestBook.EMPTY).forGetter(PlayerQuests::book),
            Codec.STRING.listOf().xmap(l -> (Set<String>) Set.copyOf(l), s -> List.copyOf(s)).optionalFieldOf("flags", Set.of()).forGetter(PlayerQuests::flags),
            Codec.STRING.listOf().optionalFieldOf("tracked", List.of()).forGetter(PlayerQuests::tracked)
    ).apply(i, PlayerQuests::new));

    public PlayerQuests withBook(QuestBook b) { return new PlayerQuests(b, flags, tracked); }

    /** Tracks {@code quest} (D130): newest first; the oldest drops off past {@link #MAX_TRACKED}. Unchanged if already tracked. */
    public PlayerQuests track(String quest) {
        if (tracked.contains(quest)) return this;
        List<String> t = new java.util.ArrayList<>();
        t.add(quest);
        for (String q : tracked) if (t.size() < MAX_TRACKED) t.add(q);
        return new PlayerQuests(book, flags, List.copyOf(t));
    }

    public PlayerQuests untrack(String quest) {
        if (!tracked.contains(quest)) return this;
        return new PlayerQuests(book, flags, tracked.stream().filter(q -> !q.equals(quest)).toList());
    }

    /** A cleaned flag name, or null if it cannot be one: lower case, {@code a-z 0-9 _ - . / :}, at most {@link #MAX_FLAG}. */
    public static String cleanFlag(String raw) {
        if (raw == null) return null;
        String f = raw.strip().toLowerCase(java.util.Locale.ROOT);
        if (f.isEmpty() || f.length() > MAX_FLAG || !f.matches("[a-z0-9_\\-./:]+")) return null;
        return f.contains(":") ? f : "minecraft:" + f;
    }

    /** True when the player has {@code raw} (cleaned the same way as when it was set, so "foo" finds "minecraft:foo"). */
    public boolean hasFlag(String raw) {
        String f = cleanFlag(raw);
        return f != null && flags.contains(f);
    }

    /** Adds a flag; unchanged if it is there or the player has {@link #MAX_FLAGS}. */
    public PlayerQuests withFlag(String flag) {
        if (flags.contains(flag) || flags.size() >= MAX_FLAGS) return this;
        Set<String> s = new HashSet<>(flags);
        s.add(flag);
        return new PlayerQuests(book, Set.copyOf(s), tracked);
    }

    public PlayerQuests withoutFlag(String flag) {
        if (!flags.contains(flag)) return this;
        Set<String> s = new HashSet<>(flags);
        s.remove(flag);
        return new PlayerQuests(book, Set.copyOf(s), tracked);
    }
}
