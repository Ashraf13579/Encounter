package com.ashraf.encounter.party;

import com.ashraf.encounter.core.EncounterConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Parties saved with the world (D6). Invites are not saved: they expire in 60 s anyway. */
public final class PartyData extends SavedData {
    private static final String KEY = "encounter_parties";
    private final PartyBook book = new PartyBook(EncounterConfig.partyMaxSize());

    public static PartyData get(MinecraftServer server) {
        PartyData d = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PartyData::new, PartyData::load, null), KEY);
        d.book.setMaxSize(EncounterConfig.partyMaxSize());
        return d;
    }

    public PartyBook book() { return book; }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (PartyBook.Party p : book.all()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", p.id);
            t.putUUID("Leader", p.leader());
            ListTag members = new ListTag();
            for (UUID m : p.members()) members.add(NbtUtils.createUUID(m));
            t.put("Members", members);
            t.putBoolean("FriendlyFire", p.friendlyFire());
            list.add(t);
        }
        tag.put("Parties", list);
        return tag;
    }

    static PartyData load(CompoundTag tag, HolderLookup.Provider registries) {
        PartyData d = new PartyData();
        for (Tag raw : tag.getList("Parties", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            List<UUID> members = new ArrayList<>();
            for (Tag m : t.getList("Members", Tag.TAG_INT_ARRAY)) members.add(NbtUtils.loadUUID(m));
            d.book.restore(t.getUUID("Id"), t.getUUID("Leader"), members, t.getBoolean("FriendlyFire"));
        }
        return d;
    }
}
