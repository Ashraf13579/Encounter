package com.ashraf.encounter.pvp;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * A match mode (D150, D152): {@code data/<ns>/encounter/pvp/mode/<path>.json}. The kind of match and every rule of it. Limits D162.
 */
public record ModeDef(String name, String type, int teamSize, int timeLimit, int countdown, int lives, int respawnSeconds,
                      String win, int scoreToWin, boolean friendlyFire, Optional<List<ItemStack>> kit, int fieldRadius,
                      List<Reward> rewards, Moments moments, Optional<BossRule> boss) {

    public static final List<String> TYPES = List.of("duel", "team", "boss_assisted");
    public static final List<String> WINS = List.of("last_standing", "score");
    public static final int MAX_TEAM = 16;

    /** One timed effect, given at a fight moment (D159) or as the boss's boon (D157). */
    public record EffectSpec(ResourceLocation effect, int amplifier, int seconds) {
        public static final Codec<EffectSpec> CODEC = RecordCodecBuilder.<EffectSpec>create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("effect").forGetter(EffectSpec::effect),
                Codec.intRange(0, 9).optionalFieldOf("amplifier", 0).forGetter(EffectSpec::amplifier),
                Codec.intRange(1, 3600).optionalFieldOf("seconds", 10).forGetter(EffectSpec::seconds)
        ).apply(i, EffectSpec::new));
        static final Codec<List<EffectSpec>> LIST = CODEC.listOf().validate(l -> l.size() <= 8 ? DataResult.success(l) : DataResult.error(() -> "at most 8 effects"));
    }

    /** Faction points for a result (D158). */
    public record Reward(ResourceLocation faction, int win, int loss, int draw) {
        public static final Codec<Reward> CODEC = RecordCodecBuilder.<Reward>create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("faction").forGetter(Reward::faction),
                Codec.intRange(-1000, 1000).optionalFieldOf("win", 0).forGetter(Reward::win),
                Codec.intRange(-1000, 1000).optionalFieldOf("loss", 0).forGetter(Reward::loss),
                Codec.intRange(-1000, 1000).optionalFieldOf("draw", 0).forGetter(Reward::draw)
        ).apply(i, Reward::new));
    }

    /** Overtime (D159): how long, and the effects everyone standing gets. In a dome, the dome closes to half over it. */
    public record Overtime(int seconds, List<EffectSpec> effects) {
        public static final Overtime NONE = new Overtime(0, List.of());
        public static final Codec<Overtime> CODEC = RecordCodecBuilder.<Overtime>create(i -> i.group(
                Codec.intRange(0, 600).optionalFieldOf("seconds", 0).forGetter(Overtime::seconds),
                EffectSpec.LIST.optionalFieldOf("effects", List.of()).forGetter(Overtime::effects)
        ).apply(i, Overtime::new));
    }

    /** The fight moments (D159). */
    public record Moments(List<EffectSpec> lastStand, Overtime overtime, List<EffectSpec> firstBlood) {
        public static final Moments NONE = new Moments(List.of(), Overtime.NONE, List.of());
        public static final Codec<Moments> CODEC = RecordCodecBuilder.<Moments>create(i -> i.group(
                EffectSpec.LIST.optionalFieldOf("last_stand", List.of()).forGetter(Moments::lastStand),
                Overtime.CODEC.optionalFieldOf("overtime", Overtime.NONE).forGetter(Moments::overtime),
                EffectSpec.LIST.optionalFieldOf("first_blood", List.of()).forGetter(Moments::firstBlood)
        ).apply(i, Moments::new));
    }

    /** The boss of a boss-assisted match (D157). */
    public record BossRule(ResourceLocation id, String boonBy, List<EffectSpec> boon, int respawn) {
        public static final Codec<BossRule> CODEC = RecordCodecBuilder.<BossRule>create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(BossRule::id),
                Codec.STRING.optionalFieldOf("boon_by", "last_hit").forGetter(BossRule::boonBy),
                EffectSpec.LIST.optionalFieldOf("boon", List.of()).forGetter(BossRule::boon),
                Codec.intRange(0, 3600).optionalFieldOf("respawn", 0).forGetter(BossRule::respawn)
        ).apply(i, BossRule::new)).validate(b -> b.boonBy().equals("last_hit") || b.boonBy().equals("most_damage")
                ? DataResult.success(b) : DataResult.error(() -> "boon_by must be last_hit or most_damage, not " + b.boonBy()));
    }

    private static final Codec<List<ItemStack>> KIT = ItemStack.CODEC.listOf()
            .validate(l -> l.size() <= 41 ? DataResult.success(l) : DataResult.error(() -> "a kit has at most 41 stacks"));

    public static final Codec<ModeDef> CODEC = RecordCodecBuilder.<ModeDef>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(ModeDef::name),
            Codec.STRING.fieldOf("type").forGetter(ModeDef::type),
            Codec.intRange(1, MAX_TEAM).optionalFieldOf("team_size", 1).forGetter(ModeDef::teamSize),
            Codec.intRange(30, 3600).optionalFieldOf("time_limit", 300).forGetter(ModeDef::timeLimit),
            Codec.intRange(0, 30).optionalFieldOf("countdown", 5).forGetter(ModeDef::countdown),
            Codec.intRange(0, 99).optionalFieldOf("lives", 1).forGetter(ModeDef::lives),
            Codec.intRange(0, 60).optionalFieldOf("respawn_seconds", 3).forGetter(ModeDef::respawnSeconds),
            Codec.STRING.optionalFieldOf("win", "last_standing").forGetter(ModeDef::win),
            Codec.intRange(0, 1000).optionalFieldOf("score_to_win", 0).forGetter(ModeDef::scoreToWin),
            Codec.BOOL.optionalFieldOf("friendly_fire", false).forGetter(ModeDef::friendlyFire),
            KIT.optionalFieldOf("kit").forGetter(ModeDef::kit),
            Codec.intRange(4, 64).optionalFieldOf("field_radius", 16).forGetter(ModeDef::fieldRadius),
            Reward.CODEC.listOf().optionalFieldOf("rewards", List.of()).forGetter(ModeDef::rewards),
            Moments.CODEC.optionalFieldOf("moments", Moments.NONE).forGetter(ModeDef::moments),
            BossRule.CODEC.optionalFieldOf("boss").forGetter(ModeDef::boss)
    ).apply(i, ModeDef::new)).validate(ModeDef::check);

    private static DataResult<ModeDef> check(ModeDef m) {
        if (m.name().isBlank() || m.name().length() > 48) return DataResult.error(() -> "name must be 1 to 48 characters");
        if (!TYPES.contains(m.type())) return DataResult.error(() -> "type must be one of " + TYPES + ", not " + m.type());
        if (!WINS.contains(m.win())) return DataResult.error(() -> "win must be one of " + WINS + ", not " + m.win());
        if (m.type().equals("duel") && m.teamSize() != 1) return DataResult.error(() -> "a duel has team_size 1");
        if (m.lives() == 0 && !m.win().equals("score")) return DataResult.error(() -> "unlimited lives (0) need win: score");
        if (m.win().equals("score") && m.scoreToWin() <= 0) return DataResult.error(() -> "win: score needs score_to_win above 0");
        if (m.type().equals("boss_assisted") != m.boss().isPresent())
            return DataResult.error(() -> "a boss_assisted mode needs a boss, and only it may have one");
        if (m.rewards().size() > 8) return DataResult.error(() -> "at most 8 rewards");
        return DataResult.success(m);
    }

    public MatchState.Rules rules() {
        return new MatchState.Rules(lives, win.equals("score"), scoreToWin, countdown * 20, timeLimit * 20,
                moments.overtime().seconds() * 20, respawnSeconds * 20, friendlyFire);
    }

    /** "duel" or "team" for stats: boss-assisted matches count as team matches with a boss. */
    public String statKind() { return type; }
}
