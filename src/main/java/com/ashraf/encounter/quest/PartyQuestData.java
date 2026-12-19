package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Party quests (D114): one {@link QuestBook} per party, saved with the world; a disbanded party's book is dropped. Also the party
 * quests whose rewards a member is owed because they were offline when the party finished (D115), paid at their next login.
 */
public final class PartyQuestData extends SavedData {
    private static final String KEY = "encounter_party_quests";
    private static final Codec<Map<UUID, QuestBook>> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, QuestBook.CODEC);
    private static final Codec<Map<UUID, List<String>>> OWED = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING.listOf());
    public static final int MAX_OWED = 64;
    private final Map<UUID, QuestBook> books = new HashMap<>();
    private final Map<UUID, List<String>> owed = new HashMap<>();

    public static PartyQuestData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PartyQuestData::new, PartyQuestData::load, null), KEY);
    }

    public QuestBook book(UUID party) { return books.getOrDefault(party, QuestBook.EMPTY); }

    public void put(UUID party, QuestBook b) {
        if (b.active().isEmpty() && b.done().isEmpty()) books.remove(party);
        else books.put(party, b);
        setDirty();
    }

    public void drop(UUID party) {
        if (books.remove(party) != null) setDirty();
    }

    /** Remember that {@code player} is owed the rewards of {@code quest}. */
    public void owe(UUID player, String quest) {
        List<String> l = new ArrayList<>(owed.getOrDefault(player, List.of()));
        if (l.size() >= MAX_OWED) return;
        l.add(quest);
        owed.put(player, List.copyOf(l));
        setDirty();
    }

    /** The quests whose rewards {@code player} is owed, forgotten as they are returned. */
    public List<String> takeOwed(UUID player) {
        List<String> l = owed.remove(player);
        if (l == null) return List.of();
        setDirty();
        return l;
    }

    public Map<UUID, QuestBook> all() { return Map.copyOf(books); }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CODEC.encodeStart(NbtOps.INSTANCE, books).resultOrPartial(e -> Encounter.LOG.error("Party quests: could not save: {}", e))
                .ifPresent(t -> tag.put("Books", t));
        OWED.encodeStart(NbtOps.INSTANCE, owed).resultOrPartial(e -> Encounter.LOG.error("Party quests: could not save owed rewards: {}", e))
                .ifPresent(t -> tag.put("Owed", t));
        return tag;
    }

    public static PartyQuestData load(CompoundTag tag, HolderLookup.Provider registries) {
        PartyQuestData d = new PartyQuestData();
        if (tag.contains("Books")) CODEC.parse(NbtOps.INSTANCE, tag.get("Books"))
                .resultOrPartial(e -> Encounter.LOG.error("Party quests: could not load: {}", e)).ifPresent(d.books::putAll);
        if (tag.contains("Owed")) OWED.parse(NbtOps.INSTANCE, tag.get("Owed"))
                .resultOrPartial(e -> Encounter.LOG.error("Party quests: could not load owed rewards: {}", e)).ifPresent(d.owed::putAll);
        return d;
    }
}
