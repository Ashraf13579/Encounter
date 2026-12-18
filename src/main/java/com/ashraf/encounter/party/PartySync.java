package com.ashraf.encounter.party;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Builds and sends party snapshots (0.3, D13). A snapshot goes to every online member whenever the party changes (actions, XP, levels,
 * logins and logouts), and once a second to players who have the screen open (for health). Server side only.
 */
public final class PartySync {
    private PartySync() {}

    private static final Set<UUID> VIEWERS = ConcurrentHashMap.newKeySet();
    /** Players who logged out this tick; their parties get a fresh snapshot on the next tick. */
    private static final Set<UUID> LEFT = ConcurrentHashMap.newKeySet();

    static void register() {
        NeoForge.EVENT_BUS.addListener(PartySync::onTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.getServer() != null) pushParty(p.getServer(), p.getUUID());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || p.getServer() == null) return;
            VIEWERS.remove(p.getUUID());
            LEFT.add(p.getUUID());   // pushed on the next server tick: by then the player is off the list and any leader handover is done (review C29)
        });
    }

    static void open(UUID player) { VIEWERS.add(player); }
    static void close(UUID player) { VIEWERS.remove(player); }
    public static boolean viewing(UUID player) { return VIEWERS.contains(player); }

    private static void onTick(ServerTickEvent.Post e) {
        if (!LEFT.isEmpty()) {
            List<UUID> left = List.copyOf(LEFT);
            LEFT.removeAll(left);
            for (UUID id : left) pushParty(e.getServer(), id);
        }
        if (ProgressionRegistry.takeChanged()) {   // /reload changed levels or perks: every online player gets new numbers (review C29)
            push(e.getServer(), e.getServer().getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).toList());
            return;
        }
        if (VIEWERS.isEmpty() || e.getServer().getTickCount() % 20 != 0) return;
        push(e.getServer(), List.copyOf(VIEWERS));
    }

    /** Sends a fresh snapshot to every member of {@code player}'s party (or just to them when they have none). */
    public static void pushParty(MinecraftServer server, UUID player) {
        PartyBook.Party p = Parties.book(server).partyOf(player);
        List<UUID> who = new ArrayList<>(p == null ? List.of() : p.members());
        if (!who.contains(player)) who.add(player);
        push(server, who);
    }

    /** Sends each online player in {@code players} their own snapshot. Offline ones are skipped. */
    public static void push(MinecraftServer server, Collection<UUID> players) {
        for (UUID id : players) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp == null || !sp.connection.hasChannel(PartyPayloads.Snapshot.TYPE)) continue;
            PacketDistributor.sendToPlayer(sp, snapshotFor(server, id));
        }
    }

    /** What {@code player} sees in the party screen right now. */
    public static PartyPayloads.Snapshot snapshotFor(MinecraftServer server, UUID player) {
        PartyBook book = Parties.book(server);
        long now = System.currentTimeMillis();
        PartyBook.Party p = book.partyOf(player);
        if (p == null) {
            UUID inviter = book.pendingInviter(player, now);
            PartyBook.Party invParty = book.byId(book.pendingInvite(player, now));
            return PartyPayloads.Snapshot.none(inviter == null ? "" : Parties.nameOf(server, inviter), invParty == null ? "" : Parties.displayName(server, invParty));
        }
        PartyProgression prog = ProgressionRegistry.current();
        int level = prog.levelFor(p.xp());
        List<PartyPayloads.Member> members = new ArrayList<>();
        for (UUID m : p.members()) {
            ServerPlayer mp = server.getPlayerList().getPlayer(m);
            members.add(new PartyPayloads.Member(m, Parties.nameOf(server, m), mp != null, mp == null ? 0 : mp.getHealth(), mp == null ? 0 : mp.getMaxHealth()));
        }
        List<PartyPayloads.PerkLine> perks = new ArrayList<>();
        for (PartyProgression.Level l : prog.levels()) {
            for (PartyProgression.PerkDef perk : l.perks()) perks.add(new PartyPayloads.PerkLine(l.level(), PartyText.describe(perk), l.level() <= level));
        }
        long next = level >= prog.maxLevel() ? -1 : prog.xpFor(level + 1);
        return new PartyPayloads.Snapshot(true, Parties.displayName(server, p), level, prog.maxLevel(), p.xp(), prog.xpFor(level), next,
                now - p.createdAt(), p.friendlyFire(), book.maxSizeOf(p), p.leader(), members, perks, "", "");
    }
}
