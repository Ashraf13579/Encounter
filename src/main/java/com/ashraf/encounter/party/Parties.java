package com.ashraf.encounter.party;

import com.ashraf.encounter.core.EncounterConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * The party feature: commands ({@code /encounter party ...} and the short {@code /party ...}), friendly fire (D7), and since 0.3 the
 * party screen ({@link PartyNet}, {@link PartySync}) and party XP and perks ({@link PartyProgress}). Commands and the screen share one
 * action path ({@link PartyActions}). Everyone may use these commands; only the leader can invite, kick, promote, rename, disband or
 * change friendly fire.
 */
public final class Parties {
    private Parties() {}

    /** GameTest hook: fake players are not in the player list, so tests register them here to count as online members. */
    private static final Map<UUID, ServerPlayer> TEST_PLAYERS = new ConcurrentHashMap<>();

    public static void register(IEventBus modBus) {
        ProgressionRegistry.register();
        PartyNet.register(modBus);
        PartySync.register();
        PartyProgress.register();
        NeoForge.EVENT_BUS.addListener(Parties::onDamage);
        NeoForge.EVENT_BUS.addListener(Parties::onLogout);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
            d.register(Commands.literal("encounter").then(tree(Commands.literal("party"))));
            boolean shortForm = EncounterConfig.partyShortCommand();
            com.ashraf.encounter.Encounter.LOG.info("Party commands: /encounter party{}", shortForm ? " and /party" : " only (short form off in config)");
            if (shortForm) d.register(tree(Commands.literal("party")));
        });
    }

    /** The book for a running server; null on a client or before the server exists. */
    public static PartyBook book(MinecraftServer server) {
        return server == null ? null : PartyData.get(server).book();
    }

    /** An online player by id (or a fake player a GameTest registered). */
    public static ServerPlayer player(MinecraftServer server, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        return p != null ? p : TEST_PLAYERS.get(id);
    }

    public static void addTestPlayer(ServerPlayer p) { TEST_PLAYERS.put(p.getUUID(), p); }
    public static void removeTestPlayer(ServerPlayer p) { TEST_PLAYERS.remove(p.getUUID()); }

    private static void onDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer victim) || !(e.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        // 0.9 (D156): inside a match the match's own friendly-fire rule decides, not the party's
        if (com.ashraf.encounter.pvp.Matches.of(attacker.getUUID()) != null || com.ashraf.encounter.pvp.Matches.of(victim.getUUID()) != null) return;
        PartyBook book = book(victim.getServer());
        if (book != null && book.blocksDamage(attacker.getUUID(), victim.getUUID())) e.setCanceled(true);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tree(LiteralArgumentBuilder<CommandSourceStack> root) {
        return root
                .executes(Parties::openOrList)
                .then(Commands.literal("create").executes(c -> run(c, PartyActions.Kind.CREATE, null, "", "")))
                .then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ServerPlayer t = EntityArgument.getPlayer(c, "player");
                    return run(c, PartyActions.Kind.INVITE, t.getUUID(), t.getName().getString(), "");
                })))
                .then(Commands.literal("accept").executes(c -> run(c, PartyActions.Kind.ACCEPT, null, "", "")))
                .then(Commands.literal("decline").executes(c -> run(c, PartyActions.Kind.DECLINE, null, "", "")))
                .then(Commands.literal("leave").executes(c -> run(c, PartyActions.Kind.LEAVE, null, "", "")))
                // by name, so members who are offline can still be kicked or promoted (review C25)
                .then(Commands.literal("kick").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                    GameProfile t = oneProfile(c);
                    return run(c, PartyActions.Kind.KICK, t.getId(), t.getName(), "");
                })))
                .then(Commands.literal("promote").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                    GameProfile t = oneProfile(c);
                    return run(c, PartyActions.Kind.PROMOTE, t.getId(), t.getName(), "");
                })))
                .then(Commands.literal("rename").then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(c -> run(c, PartyActions.Kind.RENAME, null, "", StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("disband").executes(c -> run(c, PartyActions.Kind.DISBAND, null, "", "")))
                .then(Commands.literal("ff")
                        .then(Commands.literal("on").executes(c -> run(c, PartyActions.Kind.FF_ON, null, "", "")))
                        .then(Commands.literal("off").executes(c -> run(c, PartyActions.Kind.FF_OFF, null, "", ""))))
                .then(Commands.literal("list").executes(Parties::list));
    }

    /** Runs one action through the shared path and reports it like any command. */
    private static int run(CommandContext<CommandSourceStack> c, PartyActions.Kind kind, UUID target, String targetName, String text) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        PartyActions.Result r = PartyActions.perform(c.getSource().getServer(), me, kind, target, targetName, text);
        if (!r.ok()) {
            c.getSource().sendFailure(Component.literal(r.message()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(r.message()).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    /** {@code /party} alone opens the party screen (D13); a client that cannot show it gets the text list. */
    private static int openOrList(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        return PartyNet.openScreen(me) ? 1 : list(c);
    }

    private static int list(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        MinecraftServer server = c.getSource().getServer();
        PartyBook book = PartyData.get(server).book();
        PartyBook.Party p = book.partyOf(me.getUUID());
        if (p == null) {
            c.getSource().sendSuccess(() -> Component.literal("You are not in a party. /party create, or /party invite <player>."), false);
            return 0;
        }
        PartyProgression prog = ProgressionRegistry.current();
        int level = prog.levelFor(p.xp());
        c.getSource().sendSuccess(() -> Component.literal(displayName(server, p) + " (" + p.size() + "/" + book.maxSizeOf(p) + "), level " + level
                + ", " + p.xp() + " XP, friendly fire " + (p.friendlyFire() ? "on" : "off") + ":").withStyle(ChatFormatting.GOLD), false);
        for (UUID m : p.members()) {
            ServerPlayer mp = server.getPlayerList().getPlayer(m);
            String line = (m.equals(p.leader()) ? " * " : " - ") + nameOf(server, m)
                    + (mp == null ? " (offline)" : String.format(" %.0f/%.0f hp", mp.getHealth(), mp.getMaxHealth()));
            c.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return p.size();
    }

    private static GameProfile oneProfile(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var profiles = GameProfileArgument.getGameProfiles(c, "player");
        if (profiles.size() != 1) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("Name exactly one player.")).create();
        return profiles.iterator().next();
    }

    /** Tells every online member of {@code member}'s party, except {@code except}. */
    static void tellParty(MinecraftServer server, UUID member, String text, ServerPlayer except) {
        PartyBook.Party p = PartyData.get(server).book().partyOf(member);
        if (p == null) return;
        for (UUID m : p.members()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(m);
            if (sp != null && sp != except) sp.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** A leader who logs out hands the party to the first member still online (review C25: otherwise nobody could manage it). */
    private static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer leaver) || leaver.getServer() == null) return;
        MinecraftServer server = leaver.getServer();
        PartyData data = PartyData.get(server);
        UUID next = data.book().handOverFrom(leaver.getUUID(), id -> server.getPlayerList().getPlayer(id) != null && !id.equals(leaver.getUUID()));
        if (next != null) {
            data.setDirty();
            tellParty(server, next, leaver.getName().getString() + " logged out; " + nameOf(server, next) + " now leads the party.", leaver);
        }
    }

    static String nameOf(MinecraftServer server, UUID id) {
        ServerPlayer p = player(server, id);
        if (p != null) return p.getName().getString();
        var profile = server.getProfileCache() == null ? null : server.getProfileCache().get(id).orElse(null);
        return profile != null ? profile.getName() : id.toString().substring(0, 8);
    }

    /** The party's name, or "<leader>'s party" when it has none. */
    public static String displayName(MinecraftServer server, PartyBook.Party p) {
        return p.name().isEmpty() ? nameOf(server, p.leader()) + "'s party" : p.name();
    }

    static String explain(PartyBook.Status s) {
        return switch (s) {
            case OK -> "Done.";
            case ALREADY_IN_PARTY -> "You are already in a party. Leave it first with /party leave.";
            case NOT_IN_PARTY -> "You are not in a party.";
            case NOT_LEADER -> "Only the party leader can do that.";
            case FULL -> "The party is full.";
            case NO_INVITE -> "You have no party invite.";
            case INVITE_EXPIRED -> "That invite has expired. Ask for a new one.";
            case SELF -> "You cannot do that to yourself.";
            case TARGET_IN_PARTY -> "That player is already in a party.";
            case TARGET_NOT_IN_YOUR_PARTY -> "That player is not in your party.";
            case INVALID_NAME -> "A party name has 1 to " + PartyBook.MAX_NAME + " characters and no formatting codes.";
        };
    }
}
