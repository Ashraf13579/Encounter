package com.ashraf.encounter.faction;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;

/**
 * An alignment or faction (D10): {@code data/<ns>/encounter/faction/<name>.json}. Players have points in it, between {@code min} and
 * {@code max}, starting at {@code start}. {@code tiers} name ranges of points (a tier applies from its {@code from} value up to the
 * next tier). {@code rules} change points when a player kills something. Pure logic, no Minecraft classes.
 */
public record FactionDef(String name, String color, int min, int max, int start, List<Tier> tiers, List<Rule> rules) {

    public static final List<String> COLORS = List.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold",
            "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");

    /** A named range: applies to points at or above {@code from} until the next tier's {@code from}. */
    public record Tier(String name, int from) {
        public static final Codec<Tier> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Tier::name),
                Codec.INT.fieldOf("from").forGetter(Tier::from)
        ).apply(i, Tier::new));
    }

    /**
     * One way to gain or lose points. Exactly one of {@code kill} (entity id), {@code kill_tag} (entity type tag, with or without #),
     * {@code kill_boss} (boss id) or {@code kill_player} (true) is set. For {@code kill_player}, {@code victim_min}/{@code victim_max}
     * limit it to victims whose points in THIS faction are in that range (so killing heroes can make you a villain).
     * {@code kill_boss} gives the points to everyone who took part in the fight, not only the killer.
     */
    public record Rule(String kill, String killTag, String killBoss, boolean killPlayer, int victimMin, int victimMax, int points) {
        public static final Codec<Rule> CODEC = RecordCodecBuilder.<Rule>create(i -> i.group(
                Codec.STRING.optionalFieldOf("kill", "").forGetter(Rule::kill),
                Codec.STRING.optionalFieldOf("kill_tag", "").forGetter(Rule::killTag),
                Codec.STRING.optionalFieldOf("kill_boss", "").forGetter(Rule::killBoss),
                Codec.BOOL.optionalFieldOf("kill_player", false).forGetter(Rule::killPlayer),
                Codec.INT.optionalFieldOf("victim_min", Integer.MIN_VALUE).forGetter(Rule::victimMin),
                Codec.INT.optionalFieldOf("victim_max", Integer.MAX_VALUE).forGetter(Rule::victimMax),
                Codec.INT.fieldOf("points").forGetter(Rule::points)
        ).apply(i, Rule::new)).validate(r -> {
            int set = (r.kill().isEmpty() ? 0 : 1) + (r.killTag().isEmpty() ? 0 : 1) + (r.killBoss().isEmpty() ? 0 : 1) + (r.killPlayer() ? 1 : 0);
            return set == 1 ? DataResult.success(r) : DataResult.error(() -> "a faction rule needs exactly one of kill, kill_tag, kill_boss or kill_player, it has " + set);
        });

        boolean matches(KillFacts f) {
            if (!kill.isEmpty()) return kill.equals(f.entityId());
            if (!killTag.isEmpty()) return f.tags().contains(killTag.startsWith("#") ? killTag.substring(1) : killTag);
            if (!killBoss.isEmpty()) return killBoss.equals(f.bossId());
            return killPlayer && f.player() && f.victimPoints() >= victimMin && f.victimPoints() <= victimMax;
        }
    }

    /** What was killed, as plain strings. {@code bossId} is empty for non-bosses; {@code victimPoints} only matters for players. */
    public record KillFacts(String entityId, Set<String> tags, String bossId, boolean player, int victimPoints) {}

    public static final Codec<FactionDef> CODEC = RecordCodecBuilder.<FactionDef>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(FactionDef::name),
            Codec.STRING.optionalFieldOf("color", "white").forGetter(FactionDef::color),
            Codec.INT.optionalFieldOf("min", -1000).forGetter(FactionDef::min),
            Codec.INT.optionalFieldOf("max", 1000).forGetter(FactionDef::max),
            Codec.INT.optionalFieldOf("start", 0).forGetter(FactionDef::start),
            Tier.CODEC.listOf().fieldOf("tiers").forGetter(FactionDef::tiers),
            Rule.CODEC.listOf().optionalFieldOf("rules", List.of()).forGetter(FactionDef::rules)
    ).apply(i, FactionDef::new)).validate(FactionDef::check);

    private static DataResult<FactionDef> check(FactionDef f) {
        if (!COLORS.contains(f.color())) return DataResult.error(() -> "faction colour must be one of " + COLORS);
        if (f.min() >= f.max()) return DataResult.error(() -> "faction min must be below max");
        if (f.start() < f.min() || f.start() > f.max()) return DataResult.error(() -> "faction start must be between min and max");
        if (f.tiers().isEmpty()) return DataResult.error(() -> "a faction needs at least one tier");
        for (int i = 1; i < f.tiers().size(); i++) {
            if (f.tiers().get(i).from() <= f.tiers().get(i - 1).from())
                return DataResult.error(() -> "tiers must be listed from the lowest 'from' to the highest, with no repeats");
        }
        return DataResult.success(f);
    }

    /** Total points the rules give for one kill (several rules can match and add up). */
    public int pointsFor(KillFacts facts) {
        int sum = 0;
        for (Rule r : rules) if (r.matches(facts)) sum += r.points();
        return sum;
    }

    public int clamp(int points) {
        return Math.max(min, Math.min(max, points));
    }

    /** The tier for these points: the last tier whose {@code from} is at or below them; below the first tier, the first tier. */
    public String tierOf(int points) {
        String name = tiers.get(0).name();
        for (Tier t : tiers) if (points >= t.from()) name = t.name();
        return name;
    }
}
