package com.ashraf.encounter.party;

import com.ashraf.encounter.core.EncounterConfig;
import com.ashraf.encounter.core.events.PartyEvent;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

/**
 * One path for every party action, used by the commands AND the party screen (0.3, D13), so both follow the same {@link PartyBook}
 * rules and give the same messages. It changes the book, saves, posts {@link PartyEvent}s, tells the other members and pushes fresh
 * snapshots ({@link PartySync}) to everyone affected.
 */
public final class PartyActions {
    private PartyActions() {}

    /** Every intent the screen can send. OPEN and CLOSE only start and stop the live snapshot (health once a second). */
    public enum Kind { OPEN, CLOSE, CREATE, INVITE, ACCEPT, DECLINE, LEAVE, KICK, PROMOTE, DISBAND, FF_ON, FF_OFF, RENAME;
        private static final Kind[] ALL = values();
        /** The kind with this ordinal, or null for anything else (a bad packet). */
        public static Kind of(int ordinal) { return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : null; }
    }

    public record Result(boolean ok, String message) {}

    /**
     * Runs one action for {@code me}. {@code target}/{@code targetName}: the player for INVITE, KICK and PROMOTE (resolved by the caller);
     * {@code text}: the new name for RENAME. Returns whether it worked and the message for {@code me}.
     */
    public static Result perform(MinecraftServer server, ServerPlayer me, Kind kind, UUID target, String targetName, String text) {
        PartyData data = PartyData.get(server);
        PartyBook book = data.book();
        long now = System.currentTimeMillis();
        UUID self = me.getUUID();
        PartyBook.Party before = book.partyOf(self);
        List<UUID> membersBefore = before == null ? List.of() : before.members();
        UUID partyBefore = before == null ? null : before.id;
        UUID inviteFrom = kind == Kind.DECLINE ? book.pendingInviter(self, now) : null;
        List<UUID> invitedBefore = partyBefore == null ? List.of() : book.invitedTo(partyBefore);
        if ((kind == Kind.INVITE || kind == Kind.KICK || kind == Kind.PROMOTE) && target == null) return new Result(false, "Name a player.");
        PartyBook.Outcome out = switch (kind) {
            case CREATE -> book.create(self, now);
            case INVITE -> book.invite(self, target, now);
            case ACCEPT -> book.accept(self, now);
            case DECLINE -> book.decline(self);
            case LEAVE -> book.leave(self);
            case KICK -> book.kick(self, target);
            case PROMOTE -> book.promote(self, target);
            case DISBAND -> book.disband(self);
            case FF_ON -> book.setFriendlyFire(self, true);
            case FF_OFF -> book.setFriendlyFire(self, false);
            case RENAME -> book.rename(self, text);
            case OPEN, CLOSE -> PartyBook.Outcome.of(PartyBook.Status.OK);
        };
        if (!out.ok()) return new Result(false, Parties.explain(out.status()));
        if (kind == Kind.OPEN || kind == Kind.CLOSE) return new Result(true, "");
        data.setDirty();
        PartyBook.Party nowParty = book.partyOf(self);
        String myName = me.getName().getString();

        if (kind == Kind.INVITE && before == null) NeoForge.EVENT_BUS.post(new PartyEvent.Joined(out.party().id, self));   // the invite made the party (review C25)
        // joined / left events and notes to the others (kick, leave, accept, disband)
        for (UUID who : out.leftOrJoined()) {
            if (kind == Kind.INVITE) break;   // the invited player has not joined yet
            boolean joined = book.partyOf(who) != null;
            UUID party = joined ? book.partyOf(who).id : (partyBefore != null ? partyBefore : out.party().id);
            NeoForge.EVENT_BUS.post(joined ? new PartyEvent.Joined(party, who) : new PartyEvent.Left(party, who));
            String name = Parties.nameOf(server, who);
            List<UUID> tell = joined ? nowParty.members() : membersBefore;
            for (UUID m : tell) {
                ServerPlayer p = server.getPlayerList().getPlayer(m);
                if (p != null && !m.equals(self)) p.sendSystemMessage(Component.literal(name + (joined ? " joined the party." : " left the party.")).withStyle(ChatFormatting.YELLOW));
            }
        }

        String message = switch (kind) {
            case CREATE -> "You created a party. Invite players with /party invite <player> or from the party screen.";
            case INVITE -> {
                ServerPlayer t = server.getPlayerList().getPlayer(target);
                if (t != null) {
                    String accept = EncounterConfig.partyShortCommand() ? "/party accept" : "/encounter party accept";
                    MutableComponent button = Component.literal("[Accept]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, accept)));
                    t.sendSystemMessage(Component.literal(myName + " invites you to their party (60 s). ").append(button));
                }
                yield "Invited " + targetName + ".";
            }
            case ACCEPT -> "You joined the party.";
            case DECLINE -> {
                ServerPlayer inviter = inviteFrom == null ? null : server.getPlayerList().getPlayer(inviteFrom);
                if (inviter != null) inviter.sendSystemMessage(Component.literal(myName + " declined your party invite.").withStyle(ChatFormatting.YELLOW));
                yield "You declined the invite.";
            }
            case LEAVE -> "You left the party.";
            case KICK -> "Removed " + targetName + " from the party.";
            case PROMOTE -> {
                Parties.tellParty(server, target, targetName + " now leads the party.", me);
                yield targetName + " now leads the party.";
            }
            case DISBAND -> "The party is disbanded.";
            case FF_ON -> "Friendly fire is ON: party members can hurt each other.";
            case FF_OFF -> "Friendly fire is OFF.";
            case RENAME -> {
                Parties.tellParty(server, self, myName + " renamed the party to \"" + nowParty.name() + "\".", me);
                yield "The party is now called \"" + nowParty.name() + "\".";
            }
            case OPEN, CLOSE -> "";
        };

        Set<UUID> affected = new LinkedHashSet<>(membersBefore);
        affected.add(self);
        if (nowParty != null) affected.addAll(nowParty.members());
        affected.addAll(out.leftOrJoined());
        if (target != null) affected.add(target);
        if (inviteFrom != null) affected.add(inviteFrom);
        if (partyBefore != null && book.byId(partyBefore) == null) affected.addAll(invitedBefore);   // the party is gone: drop its Accept buttons (review C29)
        PartySync.push(server, affected);
        return new Result(true, message);
    }
}
