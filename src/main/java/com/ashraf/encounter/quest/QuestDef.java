package com.ashraf.encounter.quest;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * A quest (0.8, D110 to D116): {@code data/<ns>/encounter/quest/<path>.json}. Stages in order, each with objectives done in any order
 * (D111); prerequisites (D113); rewards (D115); {@code party} for a party quest (D114); {@code repeatable} false or a cooldown in
 * seconds (D116); {@code boards}: the quest boards that list it (D120); {@code party_range}: for a party quest, the blocks within which
 * members share rewards (0 = the server's {@code quests.partyRange}, itself 0 = no limit; D127). Pure data, no Minecraft classes.
 */
public record QuestDef(String title, String description, String icon, List<Stage> stages, Requires requires, Rewards rewards,
                       boolean party, int cooldown, List<String> boards, int partyRange) {

    /** D128 limits. */
    public static final int MAX_STAGES = 8, MAX_OBJECTIVES = 8, MAX_COUNT = 10_000, MAX_TEXT = 512, MAX_TITLE = 64;
    /** {@code cooldown} when the quest is not repeatable. */
    public static final int NOT_REPEATABLE = -1;
    public static final String DEFAULT_BOARD = "encounter:default";
    public static final List<String> TYPES = List.of("kill", "boss", "collect", "deliver", "reach", "flag", "talk");

    public boolean repeatable() { return cooldown >= 0; }

    /** The range that applies: this quest's own, else the server's ({@code serverRange}); 0 = no limit (D127). */
    public int rangeWith(int serverRange) { return partyRange > 0 ? partyRange : Math.max(0, serverRange); }

    /**
     * One thing to do (D112). {@code type} is one of {@link #TYPES}; the fields it uses:
     * kill: {@code entity} or {@code tag}; boss: {@code boss}; collect / deliver: {@code item}; reach: {@code pos} + {@code dimension}
     * or {@code near_boss}, and {@code radius}; flag: {@code flag}; talk: {@code npc} (an NPC preset) and optionally {@code node} (a
     * dialogue node the talk must reach, D137). {@code count} (default 1) for kill, boss, collect and deliver.
     * {@code text} is what the log shows (a default is made from the type when empty).
     */
    public record Objective(String type, String entity, String tag, String boss, String item, int count, List<Integer> pos,
                            String dimension, String nearBoss, double radius, String flag, String text, String npc, String node) {
        public static final Codec<Objective> CODEC = RecordCodecBuilder.<Objective>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Objective::type),
                Codec.STRING.optionalFieldOf("entity", "").forGetter(Objective::entity),
                Codec.STRING.optionalFieldOf("tag", "").forGetter(Objective::tag),
                Codec.STRING.optionalFieldOf("boss", "").forGetter(Objective::boss),
                Codec.STRING.optionalFieldOf("item", "").forGetter(Objective::item),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Objective::count),
                Codec.INT.listOf().optionalFieldOf("pos", List.of()).forGetter(Objective::pos),
                Codec.STRING.optionalFieldOf("dimension", "minecraft:overworld").forGetter(Objective::dimension),
                Codec.STRING.optionalFieldOf("near_boss", "").forGetter(Objective::nearBoss),
                Codec.DOUBLE.optionalFieldOf("radius", 8.0).forGetter(Objective::radius),
                Codec.STRING.optionalFieldOf("flag", "").forGetter(Objective::flag),
                Codec.STRING.optionalFieldOf("text", "").forGetter(Objective::text),
                Codec.STRING.optionalFieldOf("npc", "").forGetter(Objective::npc),
                Codec.STRING.optionalFieldOf("node", "").forGetter(Objective::node)
        ).apply(i, Objective::new)).validate(Objective::check);

        /** The number to reach: {@code count} for counted types, 1 for reach and flag. */
        public int target() { return counted() ? count : 1; }

        public boolean counted() { return type.equals("kill") || type.equals("boss") || type.equals("collect") || type.equals("deliver"); }

        /** The line the log shows. */
        public String label() {
            if (!text.isBlank()) return text;
            return switch (type) {
                case "kill" -> "Slay " + (entity.isEmpty() ? "#" + strip(tag) : name(entity));
                case "boss" -> "Defeat " + name(boss);
                case "collect" -> "Carry " + name(item);
                case "deliver" -> "Bring " + name(item) + " to a quest board";
                case "reach" -> nearBoss.isEmpty() ? "Go to " + pos : "Find " + name(nearBoss);
                case "talk" -> "Talk to " + name(npc);
                default -> "Do: " + flag;
            };
        }

        private static String strip(String t) { return t.startsWith("#") ? t.substring(1) : t; }

        private static String name(String id) {
            String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
            return path.replace('_', ' ');
        }

        private static DataResult<Objective> check(Objective o) {
            if (!TYPES.contains(o.type)) return DataResult.error(() -> "unknown objective type '" + o.type + "' (one of " + TYPES + ")");
            if (o.count < 1 || o.count > MAX_COUNT) return DataResult.error(() -> "count must be 1 to " + MAX_COUNT + ", is " + o.count);
            if (o.text.length() > MAX_TEXT) return DataResult.error(() -> "objective text is longer than " + MAX_TEXT);
            String err = switch (o.type) {
                case "kill" -> o.entity.isEmpty() == o.tag.isEmpty() ? "a kill objective needs exactly one of entity or tag" : null;
                case "boss" -> o.boss.isEmpty() ? "a boss objective needs boss" : null;
                case "collect", "deliver" -> o.item.isEmpty() ? "a " + o.type + " objective needs item" : null;
                case "reach" -> (o.pos.isEmpty() == o.nearBoss.isEmpty()) ? "a reach objective needs exactly one of pos or near_boss"
                        : !o.pos.isEmpty() && o.pos.size() != 3 ? "pos must be [x, y, z]"
                        : o.radius <= 0 || o.radius > 512 ? "radius must be above 0 and at most 512" : null;
                case "talk" -> o.npc.isEmpty() ? "a talk objective needs npc" : null;
                default -> o.flag.isEmpty() ? "a flag objective needs flag" : null;
            };
            return err == null ? DataResult.success(o) : DataResult.error(() -> err);
        }
    }

    /** A stage: its text (what the log says to do now) and its objectives, all needed, in any order. */
    public record Stage(String text, List<Objective> objectives) {
        public static final Codec<Stage> CODEC = RecordCodecBuilder.<Stage>create(i -> i.group(
                Codec.STRING.optionalFieldOf("text", "").forGetter(Stage::text),
                Objective.CODEC.listOf().fieldOf("objectives").forGetter(Stage::objectives)
        ).apply(i, Stage::new)).validate(s -> s.objectives.isEmpty() || s.objectives.size() > MAX_OBJECTIVES
                ? DataResult.error(() -> "a stage needs 1 to " + MAX_OBJECTIVES + " objectives, has " + s.objectives.size())
                : s.text.length() > MAX_TEXT ? DataResult.error(() -> "stage text is longer than " + MAX_TEXT) : DataResult.success(s));
    }

    /** Points in one faction between {@code min} and {@code max} (both optional). */
    public record FactionRange(String id, int min, int max) {
        public static final Codec<FactionRange> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(FactionRange::id),
                Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(FactionRange::min),
                Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(FactionRange::max)
        ).apply(i, FactionRange::new));

        public boolean holds(int points) { return points >= min && points <= max; }
    }

    /** Prerequisites (D113); all must hold. {@code partyLevel} 0 means no party needed for it. */
    public record Requires(List<String> quests, List<FactionRange> factions, int partyLevel, List<String> flags) {
        public static final Requires NONE = new Requires(List.of(), List.of(), 0, List.of());
        public static final Codec<Requires> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("quests", List.of()).forGetter(Requires::quests),
                FactionRange.CODEC.listOf().optionalFieldOf("faction", List.of()).forGetter(Requires::factions),
                Codec.INT.optionalFieldOf("party_level", 0).forGetter(Requires::partyLevel),
                Codec.STRING.listOf().optionalFieldOf("flags", List.of()).forGetter(Requires::flags)
        ).apply(i, Requires::new));
    }

    public record ItemReward(String item, int count) {
        public static final Codec<ItemReward> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("item").forGetter(ItemReward::item),
                Codec.intRange(1, 6400).optionalFieldOf("count", 1).forGetter(ItemReward::count)
        ).apply(i, ItemReward::new));
    }

    public record FactionReward(String id, int points) {
        public static final Codec<FactionReward> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(FactionReward::id),
                Codec.INT.fieldOf("points").forGetter(FactionReward::points)
        ).apply(i, FactionReward::new));
    }

    /** Rewards (D115): per player except {@code partyXp}, which a party gets once. */
    public record Rewards(List<ItemReward> items, int xp, int partyXp, List<FactionReward> factions, String lootTable, List<String> commands) {
        public static final Rewards NONE = new Rewards(List.of(), 0, 0, List.of(), "", List.of());
        public static final Codec<Rewards> CODEC = RecordCodecBuilder.create(i -> i.group(
                ItemReward.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Rewards::items),
                Codec.intRange(0, 1_000_000).optionalFieldOf("xp", 0).forGetter(Rewards::xp),
                Codec.intRange(0, 1_000_000).optionalFieldOf("party_xp", 0).forGetter(Rewards::partyXp),
                FactionReward.CODEC.listOf().optionalFieldOf("faction", List.of()).forGetter(Rewards::factions),
                Codec.STRING.optionalFieldOf("loot_table", "").forGetter(Rewards::lootTable),
                Codec.STRING.listOf().optionalFieldOf("commands", List.of()).forGetter(Rewards::commands)
        ).apply(i, Rewards::new));
    }

    /** {@code repeatable}: false (default), true (no cooldown) or a cooldown in seconds. */
    private static final Codec<Integer> REPEATABLE = Codec.either(Codec.BOOL, Codec.intRange(0, Integer.MAX_VALUE)).xmap(
            e -> e.map(b -> b ? 0 : NOT_REPEATABLE, s -> s),
            c -> c < 0 ? Either.left(false) : Either.right(c));

    public static final Codec<QuestDef> CODEC = RecordCodecBuilder.<QuestDef>create(i -> i.group(
            Codec.STRING.fieldOf("title").forGetter(QuestDef::title),
            Codec.STRING.optionalFieldOf("description", "").forGetter(QuestDef::description),
            Codec.STRING.optionalFieldOf("icon", "minecraft:paper").forGetter(QuestDef::icon),
            Stage.CODEC.listOf().fieldOf("stages").forGetter(QuestDef::stages),
            Requires.CODEC.optionalFieldOf("requires", Requires.NONE).forGetter(QuestDef::requires),
            Rewards.CODEC.optionalFieldOf("rewards", Rewards.NONE).forGetter(QuestDef::rewards),
            Codec.BOOL.optionalFieldOf("party", false).forGetter(QuestDef::party),
            REPEATABLE.optionalFieldOf("repeatable", NOT_REPEATABLE).forGetter(QuestDef::cooldown),
            Codec.STRING.listOf().optionalFieldOf("boards", List.of(DEFAULT_BOARD)).forGetter(QuestDef::boards),
            Codec.intRange(0, 100_000).optionalFieldOf("party_range", 0).forGetter(QuestDef::partyRange)
    ).apply(i, QuestDef::new)).validate(QuestDef::check);

    private static DataResult<QuestDef> check(QuestDef q) {
        if (q.title.isBlank() || q.title.length() > MAX_TITLE) return DataResult.error(() -> "title must be 1 to " + MAX_TITLE + " characters");
        if (q.description.length() > MAX_TEXT) return DataResult.error(() -> "description is longer than " + MAX_TEXT);
        if (q.stages.isEmpty() || q.stages.size() > MAX_STAGES) return DataResult.error(() -> "a quest needs 1 to " + MAX_STAGES + " stages, has " + q.stages.size());
        if (q.requires.partyLevel() < 0) return DataResult.error(() -> "party_level must be 0 or more");
        return DataResult.success(q);
    }

    /** True if this quest has an objective of {@code type} in any stage (for D117: only check what can matter). */
    public boolean uses(String type) {
        for (Stage s : stages) for (Objective o : s.objectives) if (o.type.equals(type)) return true;
        return false;
    }
}
