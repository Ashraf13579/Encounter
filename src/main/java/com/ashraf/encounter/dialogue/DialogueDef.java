package com.ashraf.encounter.dialogue;

import com.ashraf.encounter.quest.QuestDef;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A dialogue tree (0.8, D133 to D135, D139): {@code data/<ns>/encounter/dialogue/<path>.json}. Named nodes and a start node; a node
 * has pages, choices (each with an optional condition, actions and a goto) and redirects (checked on entering). Pure data and
 * checks, no Minecraft classes; {@link DialogueLogic} walks it.
 */
public record DialogueDef(String start, Map<String, Node> nodes) {
    public static final int MAX_NODES = 64, MAX_PAGES = 8, MAX_CHOICES = 6, MAX_ACTIONS = 8, MAX_REDIRECTS = 16, MAX_TEXT = 512, MAX_CHOICE_TEXT = 128;
    public static final String END = "end";
    public static final List<String> STATES = List.of("active", "done", "not_done", "available", "turn_in");
    public static final List<String> ACTIONS = List.of("accept", "turn_in", "set_flag", "clear_flag", "command");

    /** A quest and the state it must be in (D134). */
    public record QuestState(String id, String state) {
        public static final Codec<QuestState> CODEC = RecordCodecBuilder.<QuestState>create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(QuestState::id),
                Codec.STRING.fieldOf("state").forGetter(QuestState::state)
        ).apply(i, QuestState::new)).validate(q -> STATES.contains(q.state) ? DataResult.success(q)
                : DataResult.error(() -> "unknown quest state '" + q.state + "' (one of " + STATES + ")"));
    }

    /** A condition (D134): every field that is set must hold. */
    public record Condition(List<String> flags, List<String> notFlags, List<QuestState> quests, List<QuestDef.FactionRange> factions,
                            int partyLevel, Optional<Boolean> party) {
        public static final Condition ALWAYS = new Condition(List.of(), List.of(), List.of(), List.of(), 0, Optional.empty());
        public static final Codec<Condition> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("flags", List.of()).forGetter(Condition::flags),
                Codec.STRING.listOf().optionalFieldOf("not_flags", List.of()).forGetter(Condition::notFlags),
                QuestState.CODEC.listOf().optionalFieldOf("quests", List.of()).forGetter(Condition::quests),
                QuestDef.FactionRange.CODEC.listOf().optionalFieldOf("faction", List.of()).forGetter(Condition::factions),
                Codec.INT.optionalFieldOf("party_level", 0).forGetter(Condition::partyLevel),
                Codec.BOOL.optionalFieldOf("party").forGetter(Condition::party)
        ).apply(i, Condition::new));
    }

    /** One action (D135): {@code type} one of {@link #ACTIONS}; {@code quest} for accept and turn_in, {@code flag}, {@code command}. */
    public record Action(String type, String quest, String flag, String command) {
        public static final Codec<Action> CODEC = RecordCodecBuilder.<Action>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Action::type),
                Codec.STRING.optionalFieldOf("quest", "").forGetter(Action::quest),
                Codec.STRING.optionalFieldOf("flag", "").forGetter(Action::flag),
                Codec.STRING.optionalFieldOf("command", "").forGetter(Action::command)
        ).apply(i, Action::new)).validate(Action::check);

        private static DataResult<Action> check(Action a) {
            String err = switch (a.type) {
                case "accept", "turn_in" -> a.quest.isEmpty() ? "a " + a.type + " action needs quest" : null;
                case "set_flag", "clear_flag" -> a.flag.isEmpty() ? "a " + a.type + " action needs flag" : null;
                case "command" -> a.command.isEmpty() ? "a command action needs command" : null;
                default -> "unknown action type '" + a.type + "' (one of " + ACTIONS + ")";
            };
            return err == null ? DataResult.success(a) : DataResult.error(() -> err);
        }
    }

    public record Choice(String text, Condition condition, List<Action> actions, String target) {
        public static final Codec<Choice> CODEC = RecordCodecBuilder.<Choice>create(i -> i.group(
                Codec.STRING.fieldOf("text").forGetter(Choice::text),
                Condition.CODEC.optionalFieldOf("if", Condition.ALWAYS).forGetter(Choice::condition),
                Action.CODEC.listOf().optionalFieldOf("actions", List.of()).forGetter(Choice::actions),
                Codec.STRING.optionalFieldOf("goto", END).forGetter(Choice::target)
        ).apply(i, Choice::new)).validate(c -> c.text.isBlank() || c.text.length() > MAX_CHOICE_TEXT
                ? DataResult.error(() -> "choice text must be 1 to " + MAX_CHOICE_TEXT + " characters")
                : c.actions.size() > MAX_ACTIONS ? DataResult.error(() -> "at most " + MAX_ACTIONS + " actions per choice") : DataResult.success(c));
    }

    public record Redirect(Condition condition, String target) {
        public static final Codec<Redirect> CODEC = RecordCodecBuilder.create(i -> i.group(
                Condition.CODEC.optionalFieldOf("if", Condition.ALWAYS).forGetter(Redirect::condition),
                Codec.STRING.fieldOf("goto").forGetter(Redirect::target)
        ).apply(i, Redirect::new));
    }

    /** {@code speaker} "" means the NPC's own name. */
    public record Node(String speaker, List<String> pages, List<Choice> choices, List<Redirect> redirect) {
        public static final Codec<Node> CODEC = RecordCodecBuilder.<Node>create(i -> i.group(
                Codec.STRING.optionalFieldOf("speaker", "").forGetter(Node::speaker),
                Codec.STRING.listOf().optionalFieldOf("pages", List.of()).forGetter(Node::pages),
                Choice.CODEC.listOf().optionalFieldOf("choices", List.of()).forGetter(Node::choices),
                Redirect.CODEC.listOf().optionalFieldOf("redirect", List.of()).forGetter(Node::redirect)
        ).apply(i, Node::new)).validate(Node::check);

        private static DataResult<Node> check(Node n) {
            if (n.pages.size() > MAX_PAGES) return DataResult.error(() -> "at most " + MAX_PAGES + " pages per node");
            if (n.pages.isEmpty() && n.redirect.isEmpty()) return DataResult.error(() -> "a node needs pages (or only redirects)");
            for (String p : n.pages) if (p.length() > MAX_TEXT) return DataResult.error(() -> "a page is longer than " + MAX_TEXT);
            if (n.choices.size() > MAX_CHOICES) return DataResult.error(() -> "at most " + MAX_CHOICES + " choices per node");
            if (n.redirect.size() > MAX_REDIRECTS) return DataResult.error(() -> "at most " + MAX_REDIRECTS + " redirects per node");
            return DataResult.success(n);
        }
    }

    public static final Codec<DialogueDef> CODEC = RecordCodecBuilder.<DialogueDef>create(i -> i.group(
            Codec.STRING.fieldOf("start").forGetter(DialogueDef::start),
            Codec.unboundedMap(Codec.STRING, Node.CODEC).fieldOf("nodes").forGetter(DialogueDef::nodes)
    ).apply(i, DialogueDef::new)).validate(DialogueDef::check);

    private static DataResult<DialogueDef> check(DialogueDef d) {
        if (d.nodes.isEmpty() || d.nodes.size() > MAX_NODES) return DataResult.error(() -> "a dialogue needs 1 to " + MAX_NODES + " nodes");
        if (!d.nodes.containsKey(d.start)) return DataResult.error(() -> "start node '" + d.start + "' does not exist");
        if (d.nodes.containsKey(END)) return DataResult.error(() -> "'" + END + "' is reserved (it closes the dialogue)");
        for (Map.Entry<String, Node> e : d.nodes.entrySet()) {
            for (Choice c : e.getValue().choices)
                if (!c.target.equals(END) && !d.nodes.containsKey(c.target))
                    return DataResult.error(() -> "node '" + e.getKey() + "': a choice goes to '" + c.target + "', which does not exist");
            for (Redirect r : e.getValue().redirect)
                if (!d.nodes.containsKey(r.target))
                    return DataResult.error(() -> "node '" + e.getKey() + "': a redirect goes to '" + r.target + "', which does not exist");
        }
        return DataResult.success(d);
    }
}
