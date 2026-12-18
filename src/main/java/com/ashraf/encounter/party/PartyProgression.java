package com.ashraf.encounter.party;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Party levels and perks (0.3, D14 and D15): {@code data/<ns>/encounter/party/progression.json}. Pure (no Minecraft classes), so the
 * XP curve and perk unlocking have JUnit tests. {@code levels} lists level 2 upward: the total XP needed to reach it and the perks it
 * unlocks. Level 1 needs 0 XP. A party's level always follows from its XP (D19), so retuning the curve re-levels every party.
 */
public record PartyProgression(XpRules xp, int auraIntervalSeconds, List<Level> levels) {

    public static final List<String> PERK_TYPES = List.of("aura", "boss_loot_bonus", "party_xp_bonus", "max_size_bonus", "xp_bonus");
    public static final int MAX_LEVELS = 100;

    /** Where party XP comes from. Every amount is in party XP; radii are blocks. */
    public record XpRules(int togetherPerMinute, double togetherRadius, int kill, double killRadius, int killCapPerMinute,
                          int bossBase, double bossPerHealth, int bossMinMembers) {
        public static final XpRules NONE = new XpRules(0, 64, 0, 32, 0, 0, 0, 2);
        public static final Codec<XpRules> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 100_000).optionalFieldOf("together_per_minute", 0).forGetter(XpRules::togetherPerMinute),
                Codec.doubleRange(1, 1024).optionalFieldOf("together_radius", 64.0).forGetter(XpRules::togetherRadius),
                Codec.intRange(0, 100_000).optionalFieldOf("kill", 0).forGetter(XpRules::kill),
                Codec.doubleRange(1, 1024).optionalFieldOf("kill_radius", 32.0).forGetter(XpRules::killRadius),
                Codec.intRange(0, 1_000_000).optionalFieldOf("kill_cap_per_minute", 0).forGetter(XpRules::killCapPerMinute),
                Codec.intRange(0, 1_000_000).optionalFieldOf("boss_base", 0).forGetter(XpRules::bossBase),
                Codec.doubleRange(0, 1000).optionalFieldOf("boss_per_health", 0.0).forGetter(XpRules::bossPerHealth),
                Codec.intRange(1, 64).optionalFieldOf("boss_min_members", 2).forGetter(XpRules::bossMinMembers)
        ).apply(i, XpRules::new));
    }

    /**
     * One perk. {@code type} is one of {@link #PERK_TYPES}. {@code aura}: {@code effect} (a mob effect id), {@code amplifier} (0 = level I)
     * and {@code radius}. {@code boss_loot_bonus}: {@code amount} is the chance (0 to 1) of one extra per-player loot roll.
     * {@code party_xp_bonus} and {@code xp_bonus}: {@code amount} is the fraction added (0.1 = +10%); {@code xp_bonus} also uses {@code radius}.
     * {@code max_size_bonus}: {@code amount} extra slots (whole number). {@code name} replaces the generated description when set.
     */
    public record PerkDef(String type, String effect, int amplifier, double radius, double amount, String name) {
        public static final Codec<PerkDef> CODEC = RecordCodecBuilder.<PerkDef>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(PerkDef::type),
                Codec.STRING.optionalFieldOf("effect", "").forGetter(PerkDef::effect),
                Codec.intRange(0, 9).optionalFieldOf("amplifier", 0).forGetter(PerkDef::amplifier),
                Codec.doubleRange(1, 256).optionalFieldOf("radius", 16.0).forGetter(PerkDef::radius),
                Codec.doubleRange(0, 10).optionalFieldOf("amount", 0.0).forGetter(PerkDef::amount),
                Codec.STRING.optionalFieldOf("name", "").forGetter(PerkDef::name)
        ).apply(i, PerkDef::new)).validate(PerkDef::check);

        private static DataResult<PerkDef> check(PerkDef p) {
            if (!PERK_TYPES.contains(p.type())) return DataResult.error(() -> "perk type '" + p.type() + "' is not one of " + PERK_TYPES);
            switch (p.type()) {
                case "aura" -> {
                    if (p.effect().isEmpty()) return DataResult.error(() -> "an aura perk needs an 'effect' (for example minecraft:speed)");
                }
                case "boss_loot_bonus" -> {
                    if (p.amount() <= 0 || p.amount() > 1) return DataResult.error(() -> "boss_loot_bonus 'amount' is a chance above 0 and at most 1");
                }
                case "max_size_bonus" -> {
                    if (p.amount() < 1 || p.amount() != Math.floor(p.amount())) return DataResult.error(() -> "max_size_bonus 'amount' is a whole number of slots, 1 or more");
                }
                default -> {
                    if (p.amount() <= 0) return DataResult.error(() -> p.type() + " needs an 'amount' above 0 (0.1 = +10%)");
                }
            }
            if (p.name().length() > 48) return DataResult.error(() -> "a perk name has at most 48 characters");
            return DataResult.success(p);
        }
    }

    /** Level {@code level} is reached at {@code xp} total party XP and unlocks {@code perks}. */
    public record Level(int level, long xp, List<PerkDef> perks) {
        public static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("level").forGetter(Level::level),
                Codec.LONG.fieldOf("xp").forGetter(Level::xp),
                PerkDef.CODEC.listOf().optionalFieldOf("perks", List.of()).forGetter(Level::perks)
        ).apply(i, Level::new));
    }

    /** No levels, no XP, no perks: used when no valid progression file is loaded. */
    public static final PartyProgression NONE = new PartyProgression(XpRules.NONE, 4, List.of());

    public static final Codec<PartyProgression> CODEC = RecordCodecBuilder.<PartyProgression>create(i -> i.group(
            XpRules.CODEC.optionalFieldOf("xp", XpRules.NONE).forGetter(PartyProgression::xp),
            Codec.intRange(1, 60).optionalFieldOf("aura_interval_seconds", 4).forGetter(PartyProgression::auraIntervalSeconds),
            Level.CODEC.listOf().fieldOf("levels").forGetter(PartyProgression::levels)
    ).apply(i, PartyProgression::new)).validate(PartyProgression::check);

    private static DataResult<PartyProgression> check(PartyProgression p) {
        if (p.levels().size() > MAX_LEVELS - 1) return DataResult.error(() -> "at most " + MAX_LEVELS + " levels");
        long last = 0;
        for (int i = 0; i < p.levels().size(); i++) {
            Level l = p.levels().get(i);
            int want = i + 2;
            if (l.level() != want) return DataResult.error(() -> "levels must be listed 2, 3, 4 ... in order; entry " + (want - 1) + " says level " + l.level());
            if (l.xp() <= last) {
                long prev = last;
                return DataResult.error(() -> "level " + l.level() + " needs more total XP than the level before (" + prev + "), it says " + l.xp());
            }
            last = l.xp();
        }
        return DataResult.success(p);
    }

    // ---- the curve ----

    public int maxLevel() { return 1 + levels.size(); }

    /** The level a party with this much XP has (1 when below the first threshold). */
    public int levelFor(long xp) {
        int level = 1;
        for (Level l : levels) {
            if (xp >= l.xp()) level = l.level();
            else break;
        }
        return level;
    }

    /** Total XP needed to reach {@code level} (0 for level 1 and below; the last threshold above the top). */
    public long xpFor(int level) {
        if (level <= 1 || levels.isEmpty()) return 0;
        return levels.get(Math.min(level, maxLevel()) - 2).xp();
    }

    // ---- perks ----

    /** Every perk unlocked at or below {@code level}, lowest level first. */
    public List<PerkDef> perksAt(int level) {
        List<PerkDef> out = new ArrayList<>();
        for (Level l : levels) if (l.level() <= level) out.addAll(l.perks());
        return out;
    }

    /** Sum of {@code amount} over the unlocked perks of one type (bonuses of the same type add up, D17). */
    public double sum(int level, String type) {
        double s = 0;
        for (PerkDef p : perksAt(level)) if (p.type().equals(type)) s += p.amount();
        return s;
    }

    /** Chance of one extra per-player boss loot roll, capped at 1. */
    public double bossLootChance(int level) { return Math.min(1.0, sum(level, "boss_loot_bonus")); }

    /** Extra party slots. */
    public int sizeBonus(int level) { return (int) Math.round(sum(level, "max_size_bonus")); }

    /** The {@code xp_bonus} radius: the largest of the unlocked xp_bonus perks (0 when there is none). */
    public double xpBonusRadius(int level) {
        double r = 0;
        for (PerkDef p : perksAt(level)) if (p.type().equals("xp_bonus")) r = Math.max(r, p.radius());
        return r;
    }

    /** One aura to apply: effect id, the strongest unlocked amplifier for it, and the largest radius. */
    public record Aura(String effect, int amplifier, double radius) {}

    /** Unlocked auras, one per effect: the same effect twice keeps the highest amplifier and the largest radius (D17). */
    public List<Aura> auras(int level) {
        Map<String, Aura> by = new LinkedHashMap<>();
        for (PerkDef p : perksAt(level)) {
            if (!p.type().equals("aura")) continue;
            Aura old = by.get(p.effect());
            by.put(p.effect(), old == null ? new Aura(p.effect(), p.amplifier(), p.radius())
                    : new Aura(p.effect(), Math.max(old.amplifier(), p.amplifier()), Math.max(old.radius(), p.radius())));
        }
        return List.copyOf(by.values());
    }
}
