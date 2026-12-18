package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * What a boss gives when it dies. {@code mode} {@code drop} drops it all at the boss; {@code per_player} rolls the entries
 * once for every player who hurt the boss (within 128 blocks) and hands it to them. {@code table} also runs a normal
 * loot table (a datapack file) on top. {@code xp} is the experience dropped.
 */
public record LootDef(String mode, String table, List<Entry> entries, int xp) {
    public static final LootDef NONE = new LootDef("drop", "", List.of(), 50);

    /** One item roll: {@code chance} 0 to 1, count between {@code min} and {@code max}. */
    public record Entry(String item, int min, int max, double chance) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.<Entry>create(i -> i.group(
                Codec.STRING.fieldOf("item").forGetter(Entry::item),
                Codec.intRange(1, 6400).optionalFieldOf("min", 1).forGetter(Entry::min),
                Codec.intRange(1, 6400).optionalFieldOf("max", 1).forGetter(Entry::max),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 1.0).forGetter(Entry::chance)
        ).apply(i, Entry::new)).validate(e -> e.max() < e.min()
                ? DataResult.error(() -> "loot entry " + e.item() + ": max is below min") : DataResult.success(e));
    }

    public static final Codec<LootDef> CODEC = RecordCodecBuilder.<LootDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("mode", "drop").forGetter(LootDef::mode),
            Codec.STRING.optionalFieldOf("table", "").forGetter(LootDef::table),
            Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(LootDef::entries),
            Codec.intRange(0, 100000).optionalFieldOf("xp", 50).forGetter(LootDef::xp)
    ).apply(i, LootDef::new)).validate(l -> l.mode().equals("drop") || l.mode().equals("per_player")
            ? DataResult.success(l) : DataResult.error(() -> "loot mode must be drop or per_player"));
}
