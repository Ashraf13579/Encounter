package com.ashraf.encounter.party;

import com.ashraf.encounter.core.EncounterConfig;
import com.ashraf.encounter.core.events.PartyEvent;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * The party feature: commands ({@code /encounter party ...} and the short {@code /party ...}), friendly fire (D7) and party events.
 * Everyone may use these commands; only the leader can invite, kick, promote, disband or change friendly fire.
 */
public final class Parties {
    private Parties() {}

    public static void register() {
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

    private static void onDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer victim) || !(e.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        PartyBook book = book(victim.getServer());
        if (book != null && book.blocksDamage(attacker.getUUID(), victim.getUUID())) e.setCanceled(true);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tree(LiteralArgumentBuilder<CommandSourceStack> root) {
        return root
                .executes(Parties::list)
                .then(Commands.literal("create").executes(c -> run(c, (b, me, now) -> b.create(me), "You created a party. Invite players with /party invite <player>.")))
                .then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player()).executes(Parties::invite)))
                .then(Commands.literal("accept").executes(c -> run(c, (b, me, now) -> b.accept(me, now), "You joined the party.")))
                .then(Commands.literal("leave").executes(c -> run(c, (b, me, now) -> b.leave(me), "You left the party.")))
                // by name, so members who are offline can still be kicked or promoted (review C25)
                .then(Commands.literal("kick").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                    GameProfile target = oneProfile(c);
                    return run(c, (b, me, now) -> b.kick(me, target.getId()), "Removed " + target.getName() + " from the party.");
                })))
                .then(Commands.literal("promote").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
                    GameProfile target = oneProfile(c);
                    int r = run(c, (b, me, now) -> b.promote(me, target.getId()), target.getName() + " now leads the party.");
                    if (r > 0) tellParty(c.getSource().getServer(), target.getId(), target.getName() + " now leads the party.", c.getSource().getPlayer());
                    return r;
                })))
                .then(Commands.literal("disband").executes(c -> run(c, (b, me, now) -> b.disband(me), "The party is disbanded.")))
                .then(Commands.literal("ff")
                        .then(Commands.literal("on").executes(c -> run(c, (b, me, now) -> b.setFriendlyFire(me, true), "Friendly fire is ON: party members can hurt each other.")))
                        .then(Commands.literal("off").executes(c -> run(c, (b, me, now) -> b.setFriendlyFire(me, false), "Friendly fire is OFF."))))
                .then(Commands.literal("list").executes(Parties::list));
    }

    private interface Action { PartyBook.Outcome apply(PartyBook book, UUID me, long now); }

    /** Runs one party action for the player who typed the command, tells them and the party, posts events, saves. */
    private static int run(CommandContext<CommandSourceStack> c, Action action, String okMessage) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        MinecraftServer server = c.getSource().getServer();
        PartyData data = PartyData.get(server);
        List<UUID> before = data.book().partyOf(me.getUUID()) == null ? List.of() : data.book().partyOf(me.getUUID()).members();
        UUID partyBefore = data.book().partyOf(me.getUUID()) == null ? null : data.book().partyOf(me.getUUID()).id;
        PartyBook.Outcome out = action.apply(data.book(), me.getUUID(), System.currentTimeMillis());
        if (!out.ok()) {
            c.getSource().sendFailure(Component.literal(explain(out.status())));
            return 0;
        }
        data.setDirty();
        c.getSource().sendSuccess(() -> Component.literal(okMessage).withStyle(ChatFormatting.GREEN), false);
        PartyBook.Party now = data.book().partyOf(me.getUUID());
        // events and notes to the others
        for (UUID who : out.leftOrJoined()) {
            boolean joined = data.book().partyOf(who) != null;
            UUID party = joined ? data.book().partyOf(who).id : (partyBefore != null ? partyBefore : out.party().id);
            NeoForge.EVENT_BUS.post(joined ? new PartyEvent.Joined(party, who) : new PartyEvent.Left(party, who));
            String name = nameOf(server, who);
            List<UUID> tell = joined ? now.members() : before;
            for (UUID m : tell) {
                ServerPlayer p = server.getPlayerList().getPlayer(m);
                if (p != null && !m.equals(me.getUUID())) p.sendSystemMessage(Component.literal(name + (joined ? " joined the party." : " left the party.")).withStyle(ChatFormatting.YELLOW));
            }
        }
        return 1;
    }

    private static int invite(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        PartyData data = PartyData.get(c.getSource().getServer());
        boolean hadParty = data.book().partyOf(me.getUUID()) != null;
        PartyBook.Outcome out = data.book().invite(me.getUUID(), target.getUUID(), System.currentTimeMillis());
        if (!out.ok()) {
            c.getSource().sendFailure(Component.literal(explain(out.status())));
            return 0;
        }
        data.setDirty();
        if (!hadParty) NeoForge.EVENT_BUS.post(new PartyEvent.Joined(out.party().id, me.getUUID()));   // the invite made the party (review C25)
        String accept = EncounterConfig.partyShortCommand() ? "/party accept" : "/encounter party accept";
        MutableComponent button = Component.literal("[Accept]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, accept)));
        target.sendSystemMessage(Component.literal(me.getName().getString() + " invites you to their party (60 s). ").append(button));
        c.getSource().sendSuccess(() -> Component.literal("Invited " + target.getName().getString() + ".").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer me = c.getSource().getPlayerOrException();
        MinecraftServer server = c.getSource().getServer();
        PartyBook.Party p = PartyData.get(server).book().partyOf(me.getUUID());
        if (p == null) {
            c.getSource().sendSuccess(() -> Component.literal("You are not in a party. /party create, or /party invite <player>."), false);
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Party (" + p.size() + "/" + PartyData.get(server).book().maxSize() + "), friendly fire "
                + (p.friendlyFire() ? "on" : "off") + ":").withStyle(ChatFormatting.GOLD), false);
        for (UUID m : p.members()) {
            ServerPlayer mp = server.getPlayerList().getPlayer(m);
            String line = (m.equals(p.leader()) ? " * " : " - ") + nameOf(server, m)
                    + (mp == null ? " (offline)" : String.format(" %.0f/%.0f hp", mp.getHealth(), mp.getMaxHealth()));
            c.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return p.size();
    }

    private static GameProfile oneProfile(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var profiles = GameProfileArgument.getGameProfiles(c, "player");
        if (profiles.size() != 1) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("Name exactly one player.")).create();
        return profiles.iterator().next();
    }

    private static void tellParty(MinecraftServer server, UUID member, String text, ServerPlayer except) {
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

    private static String nameOf(MinecraftServer server, UUID id) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p != null) return p.getName().getString();
        var profile = server.getProfileCache() == null ? null : server.getProfileCache().get(id).orElse(null);
        return profile != null ? profile.getName() : id.toString().substring(0, 8);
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
        };
    }
}
