package com.ashraf.encounter.pvp;

import com.ashraf.encounter.core.EncounterConfig;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Challenges, the queue and the PvP commands (D155): {@code /pvp ...} and {@code /encounter pvp ...}. */
public final class PvpCommands {
    public static final ResourceLocation DEFAULT_MODE = ResourceLocation.fromNamespaceAndPath("encounter", "duel");
    static final long CHALLENGE_MS = 30_000;
    static final long DECLINE_WAIT_MS = 30_000;

    record Challenge(UUID from, ResourceLocation mode, ResourceLocation arena, long expires) {}
    record Queued(UUID leader, ResourceLocation mode, int size, long since) {}

    private static final Map<UUID, Challenge> CHALLENGES = new HashMap<>();
    private static final Map<String, Long> DECLINED = new HashMap<>();
    private static final List<Queued> QUEUE = new ArrayList<>();

    private PvpCommands() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
            d.register(Commands.literal("encounter").then(ops(tree(Commands.literal("pvp")))));
            if (EncounterConfig.pvpShortCommand()) d.register(tree(Commands.literal("pvp")));
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) second(e.getServer());
        });
    }

    private static final SuggestionProvider<CommandSourceStack> MODES = (c, b) ->
            SharedSuggestionProvider.suggest(Pvp.MODES.all().keySet().stream().map(ResourceLocation::toString), b);
    private static final SuggestionProvider<CommandSourceStack> ARENAS = (c, b) ->
            SharedSuggestionProvider.suggest(java.util.stream.Stream.concat(java.util.stream.Stream.of("field"),
                    Pvp.ARENAS.all().keySet().stream().map(ResourceLocation::toString)), b);

    private static LiteralArgumentBuilder<CommandSourceStack> tree(LiteralArgumentBuilder<CommandSourceStack> root) {
        return root
                .then(Commands.literal("challenge").then(Commands.argument("player", EntityArgument.player())
                        .executes(c -> challenge(c, DEFAULT_MODE, null))
                        .then(Commands.argument("mode", ResourceLocationArgument.id()).suggests(MODES)
                                .executes(c -> challenge(c, ResourceLocationArgument.getId(c, "mode"), null))
                                .then(Commands.argument("arena", ResourceLocationArgument.id()).suggests(ARENAS)
                                        .executes(c -> challenge(c, ResourceLocationArgument.getId(c, "mode"), ResourceLocationArgument.getId(c, "arena")))))))
                .then(Commands.literal("accept").executes(PvpCommands::accept))
                .then(Commands.literal("decline").executes(PvpCommands::decline))
                .then(Commands.literal("queue")
                        .executes(c -> queue(c, DEFAULT_MODE))
                        .then(Commands.literal("leave").executes(PvpCommands::unqueue))
                        .then(Commands.argument("mode", ResourceLocationArgument.id()).suggests(MODES)
                                .executes(c -> queue(c, ResourceLocationArgument.getId(c, "mode")))))
                .then(Commands.literal("leave").executes(c -> {
                    ServerPlayer me = c.getSource().getPlayerOrException();
                    if (!Matches.leave(me.getUUID())) return fail(c, "You are not in a match.");
                    return 1;
                }))
                .then(Commands.literal("list").executes(PvpCommands::list))
                .then(Commands.literal("stats")
                        .executes(c -> stats(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> stats(c, EntityArgument.getPlayer(c, "player")))));
    }

    /** Operator commands, only under {@code /encounter pvp}. */
    private static LiteralArgumentBuilder<CommandSourceStack> ops(LiteralArgumentBuilder<CommandSourceStack> root) {
        return root
                .then(Commands.literal("start").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("mode", ResourceLocationArgument.id()).suggests(MODES)
                                .then(Commands.argument("arena", ResourceLocationArgument.id()).suggests(ARENAS)
                                        .then(Commands.argument("a", EntityArgument.players())
                                                .then(Commands.literal("vs").then(Commands.argument("b", EntityArgument.players()).executes(PvpCommands::opStart)))))))
                .then(Commands.literal("stop").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("match", IntegerArgumentType.integer(1)).executes(c -> {
                            int id = IntegerArgumentType.getInteger(c, "match");
                            if (!Matches.stop(id)) return fail(c, "No match " + id + ".");
                            c.getSource().sendSuccess(() -> Component.literal("Match " + id + " stopped; everyone is back."), true);
                            return 1;
                        })));
    }

    private static String cmd() { return EncounterConfig.pvpShortCommand() ? "/pvp" : "/encounter pvp"; }

    // ---- teams ----

    /** The side a player brings to a mode: themselves for a duel, their party's online members (leader first) for a team mode. */
    static List<ServerPlayer> side(MinecraftServer server, ServerPlayer p, ModeDef mode) {
        if (mode.type().equals("duel")) return List.of(p);
        PartyBook book = Parties.book(server);
        PartyBook.Party party = book == null ? null : book.partyOf(p.getUUID());
        if (party == null) return List.of(p);
        if (!party.leader().equals(p.getUUID())) {
            ServerPlayer leader = Parties.player(server, party.leader());
            throw new IllegalStateException("Only your party's leader" + (leader == null ? "" : ", " + leader.getGameProfile().getName() + ",") + " can do that.");
        }
        List<ServerPlayer> out = new ArrayList<>();
        out.add(p);
        for (UUID u : party.members()) {
            if (out.size() >= mode.teamSize()) break;
            ServerPlayer m = Parties.player(server, u);
            if (m != null && !u.equals(p.getUUID())) out.add(m);
        }
        return out;
    }

    static String sideName(MinecraftServer server, ServerPlayer p, ModeDef mode) {
        if (mode.type().equals("duel")) return p.getGameProfile().getName();
        PartyBook book = Parties.book(server);
        PartyBook.Party party = book == null ? null : book.partyOf(p.getUUID());
        return party == null ? p.getGameProfile().getName() : Parties.displayName(server, party);
    }

    /** A free arena that hosts the mode (with a boss point when the mode needs one), or null for a field dome. */
    static ResourceLocation pickArena(ResourceLocation modeId, ModeDef mode) {
        for (var e : Pvp.ARENAS.all().entrySet()) {
            ArenaDef a = e.getValue();
            if (a.hosts(modeId) && !Matches.arenaBusy(e.getKey()) && (mode.boss().isEmpty() || a.boss().isPresent())) return e.getKey();
        }
        return null;
    }

    private static Match begin(MinecraftServer server, ResourceLocation modeId, ResourceLocation arena, ServerPlayer a, ServerPlayer b) {
        ModeDef mode = Pvp.MODES.get(modeId).orElseThrow(() -> new IllegalStateException("There is no PvP mode " + modeId + "."));
        List<ServerPlayer> ta = side(server, a, mode), tb = side(server, b, mode);
        for (ServerPlayer p : ta) if (tb.contains(p)) throw new IllegalStateException("You cannot fight your own party in a team match.");
        if (arena == null) arena = pickArena(modeId, mode);
        return Matches.start(server, modeId, arena, List.of(ta, tb), new String[] {sideName(server, a, mode), sideName(server, b, mode)});
    }

    // ---- challenges ----

    private static int challenge(CommandContext<CommandSourceStack> c, ResourceLocation modeId, ResourceLocation arena) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        ServerPlayer them = EntityArgument.getPlayer(c, "player");
        MinecraftServer server = c.getSource().getServer();
        if (them == me) return fail(c, "You cannot challenge yourself.");
        ModeDef mode = Pvp.MODES.get(modeId).orElse(null);
        if (mode == null) return fail(c, "There is no PvP mode " + modeId + ".");
        if (arena != null && arena.getPath().equals("field") && arena.getNamespace().equals("minecraft")) arena = null;
        if (arena != null && Pvp.ARENAS.get(arena).isEmpty()) return fail(c, "There is no PvP arena " + arena + ".");
        if (Matches.of(me.getUUID()) != null || Matches.of(them.getUUID()) != null) return fail(c, "One of you is already in a match.");
        Long wait = DECLINED.get(me.getUUID() + ">" + them.getUUID());
        if (wait != null && wait > System.currentTimeMillis()) return fail(c, them.getGameProfile().getName() + " declined; wait a little before asking again.");
        try {
            side(server, me, mode);
            if (!mode.type().equals("duel")) {
                PartyBook book = Parties.book(server);
                PartyBook.Party tp = book == null ? null : book.partyOf(them.getUUID());
                if (tp != null && !tp.leader().equals(them.getUUID())) {
                    ServerPlayer l = Parties.player(server, tp.leader());
                    return fail(c, "Challenge their party's leader" + (l == null ? "" : ", " + l.getGameProfile().getName()) + ".");
                }
            }
        } catch (IllegalStateException ex) {
            return fail(c, ex.getMessage());
        }
        CHALLENGES.put(them.getUUID(), new Challenge(me.getUUID(), modeId, arena, System.currentTimeMillis() + CHALLENGE_MS));
        String where = arena == null ? "" : " in " + Pvp.ARENAS.get(arena).map(ArenaDef::name).orElse(arena.toString());
        them.sendSystemMessage(Component.literal(me.getGameProfile().getName() + " challenges you: " + mode.name() + where + ". ").withStyle(ChatFormatting.GOLD)
                .append(button("[Accept]", ChatFormatting.GREEN, cmd() + " accept")).append(" ")
                .append(button("[Decline]", ChatFormatting.RED, cmd() + " decline")));
        c.getSource().sendSuccess(() -> Component.literal("Challenge sent to " + them.getGameProfile().getName() + " (" + mode.name() + "); it lasts 30 s."), false);
        return 1;
    }

    private static Component button(String text, ChatFormatting color, String command) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color).withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    private static int accept(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        Challenge ch = CHALLENGES.remove(me.getUUID());
        if (ch == null || ch.expires() < System.currentTimeMillis()) return fail(c, "You have no open challenge.");
        MinecraftServer server = c.getSource().getServer();
        ServerPlayer from = Parties.player(server, ch.from());
        if (from == null) return fail(c, "The challenger is gone.");
        try {
            begin(server, ch.mode(), ch.arena(), from, me);
        } catch (IllegalStateException ex) {
            from.sendSystemMessage(Component.literal("The match could not start: " + ex.getMessage()).withStyle(ChatFormatting.RED));
            return fail(c, "The match could not start: " + ex.getMessage());
        }
        return 1;
    }

    private static int decline(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        Challenge ch = CHALLENGES.remove(me.getUUID());
        if (ch == null) return fail(c, "You have no open challenge.");
        DECLINED.put(ch.from() + ">" + me.getUUID(), System.currentTimeMillis() + DECLINE_WAIT_MS);
        ServerPlayer from = Parties.player(c.getSource().getServer(), ch.from());
        if (from != null) from.sendSystemMessage(Component.literal(me.getGameProfile().getName() + " declined.").withStyle(ChatFormatting.GRAY));
        c.getSource().sendSuccess(() -> Component.literal("Declined."), false);
        return 1;
    }

    // ---- the queue ----

    private static int queue(CommandContext<CommandSourceStack> c, ResourceLocation modeId) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        ModeDef mode = Pvp.MODES.get(modeId).orElse(null);
        if (mode == null) return fail(c, "There is no PvP mode " + modeId + ".");
        if (Matches.of(me.getUUID()) != null) return fail(c, "You are already in a match.");
        int size;
        try {
            size = side(c.getSource().getServer(), me, mode).size();
        } catch (IllegalStateException ex) {
            return fail(c, ex.getMessage());
        }
        QUEUE.removeIf(q -> q.leader().equals(me.getUUID()));
        QUEUE.add(new Queued(me.getUUID(), modeId, size, System.currentTimeMillis()));
        c.getSource().sendSuccess(() -> Component.literal("Queued for " + mode.name() + " (" + size + " a side). " + cmd() + " queue leave to stop."), false);
        second(c.getSource().getServer());
        return 1;
    }

    private static int unqueue(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        if (!QUEUE.removeIf(q -> q.leader().equals(me.getUUID()))) return fail(c, "You are not queued.");
        c.getSource().sendSuccess(() -> Component.literal("Left the queue."), false);
        return 1;
    }

    /** Once a second: old challenges expire, and two queued sides of the same mode and size start a match. */
    static void second(MinecraftServer server) {
        long now = System.currentTimeMillis();
        CHALLENGES.values().removeIf(ch -> ch.expires() < now);
        DECLINED.values().removeIf(t -> t < now);
        QUEUE.removeIf(q -> Parties.player(server, q.leader()) == null || Matches.of(q.leader()) != null);
        for (int i = 0; i < QUEUE.size(); i++) {
            for (int j = i + 1; j < QUEUE.size(); j++) {
                Queued a = QUEUE.get(i), b = QUEUE.get(j);
                if (!a.mode().equals(b.mode()) || a.size() != b.size()) continue;
                ServerPlayer pa = Parties.player(server, a.leader()), pb = Parties.player(server, b.leader());
                try {
                    ModeDef mode = Pvp.MODES.get(a.mode()).orElseThrow(() -> new IllegalStateException("The mode is gone."));
                    ResourceLocation arena = pickArena(a.mode(), mode);
                    if (arena == null && (pa.level() != pb.level() || pa.distanceTo(pb) > 48)) continue;   // waits for a free arena
                    QUEUE.remove(j);
                    QUEUE.remove(i);
                    begin(server, a.mode(), arena, pa, pb);
                    return;
                } catch (IllegalStateException ex) {
                    pa.sendSystemMessage(Component.literal("A queued match could not start: " + ex.getMessage()).withStyle(ChatFormatting.RED));
                    pb.sendSystemMessage(Component.literal("A queued match could not start: " + ex.getMessage()).withStyle(ChatFormatting.RED));
                    return;
                }
            }
        }
    }

    // ---- information ----

    private static int list(CommandContext<CommandSourceStack> c) {
        var src = c.getSource();
        src.sendSuccess(() -> Component.literal("Modes:").withStyle(ChatFormatting.GOLD), false);
        Pvp.MODES.all().forEach((id, m) -> src.sendSuccess(() -> Component.literal(" " + id + "  " + m.name() + " (" + m.type() + ", up to "
                + m.teamSize() + " a side)"), false));
        src.sendSuccess(() -> Component.literal("Arenas:" + (Pvp.ARENAS.all().isEmpty() ? " none (challenges use a field dome)" : "")).withStyle(ChatFormatting.GOLD), false);
        Pvp.ARENAS.all().forEach((id, a) -> src.sendSuccess(() -> Component.literal(" " + id + "  " + a.name() + (Matches.arenaBusy(id) ? " (in use)" : "")), false));
        src.sendSuccess(() -> Component.literal("Matches running: " + Matches.running().size()).withStyle(ChatFormatting.GOLD), false);
        for (Match m : Matches.running()) {
            src.sendSuccess(() -> Component.literal(" #" + m.id() + " " + m.mode().name() + ": " + m.teamNames[0] + " vs " + m.teamNames[1]
                    + " at " + m.placeName + ", " + (m.state().ticksLeft() + 19) / 20 + " s"), false);
        }
        return Matches.running().size();
    }

    private static int stats(CommandContext<CommandSourceStack> c, ServerPlayer p) {
        Map<String, Integer> s = p.getData(Pvp.STATS);
        c.getSource().sendSuccess(() -> Component.literal(p.getGameProfile().getName() + "'s matches:").withStyle(ChatFormatting.GOLD), false);
        for (String kind : ModeDef.TYPES) {
            int w = s.getOrDefault(kind + ".win", 0), l = s.getOrDefault(kind + ".loss", 0), d = s.getOrDefault(kind + ".draw", 0);
            if (w + l + d > 0) c.getSource().sendSuccess(() -> Component.literal(" " + kind.replace('_', ' ') + ": " + w + " won, " + l + " lost, " + d + " drawn"), false);
        }
        if (s.isEmpty()) c.getSource().sendSuccess(() -> Component.literal(" none yet"), false);
        return s.size();
    }

    private static int opStart(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation modeId = ResourceLocationArgument.getId(c, "mode");
        ResourceLocation arena = ResourceLocationArgument.getId(c, "arena");
        if (arena.getPath().equals("field")) arena = null;
        List<ServerPlayer> a = new ArrayList<>(EntityArgument.getPlayers(c, "a")), b = new ArrayList<>(EntityArgument.getPlayers(c, "b"));
        try {
            String[] names = {a.size() == 1 ? a.get(0).getGameProfile().getName() : "Red", b.size() == 1 ? b.get(0).getGameProfile().getName() : "Blue"};
            Match m = Matches.start(c.getSource().getServer(), modeId, arena, List.of(a, b), names);
            c.getSource().sendSuccess(() -> Component.literal("Match " + m.id() + " started."), true);
            return m.id();
        } catch (IllegalStateException ex) {
            return fail(c, ex.getMessage());
        }
    }

    private static int fail(CommandContext<CommandSourceStack> c, String why) {
        c.getSource().sendFailure(Component.literal(why));
        return 0;
    }

    /** Forgets challenges, declines and the queue: at server start and stop (C254), and in tests. */
    static void clear() {
        CHALLENGES.clear();
        DECLINED.clear();
        QUEUE.clear();
    }

    static Iterator<Queued> queued() { return QUEUE.iterator(); }
}
