package com.ashraf.encounter.party;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure party rules: who is in which party, invites, leaders, friendly fire. No Minecraft classes (UUIDs and times only), so
 * every rule has a JUnit test. {@link PartyData} saves it with the world; {@link PartyCommands} is the player side.
 */
public final class PartyBook {
    public static final long INVITE_MS = 60_000;

    public enum Status { OK, ALREADY_IN_PARTY, NOT_IN_PARTY, NOT_LEADER, FULL, NO_INVITE, INVITE_EXPIRED, SELF, TARGET_IN_PARTY, TARGET_NOT_IN_YOUR_PARTY }

    /** A party. Members keep their join order; the first is not special, {@code leader} is. */
    public static final class Party {
        public final UUID id;
        UUID leader;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        boolean friendlyFire;

        Party(UUID id, UUID leader) {
            this.id = id;
            this.leader = leader;
            members.add(leader);
        }

        public UUID leader() { return leader; }
        public List<UUID> members() { return List.copyOf(members); }
        public boolean friendlyFire() { return friendlyFire; }
        public int size() { return members.size(); }
    }

    public record Outcome(Status status, Party party, List<UUID> leftOrJoined) {
        static Outcome of(Status s) { return new Outcome(s, null, List.of()); }
        static Outcome ok(Party p, List<UUID> who) { return new Outcome(Status.OK, p, who); }
        public boolean ok() { return status == Status.OK; }
    }

    private record Invite(UUID party, UUID inviter, long expiresAt) {}

    private final Map<UUID, Party> parties = new LinkedHashMap<>();
    private final Map<UUID, UUID> partyOf = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    private int maxSize;

    public PartyBook(int maxSize) {
        this.maxSize = Math.max(2, maxSize);
    }

    public void setMaxSize(int maxSize) { this.maxSize = Math.max(2, maxSize); }
    public int maxSize() { return maxSize; }

    public Party partyOf(UUID player) {
        UUID id = partyOf.get(player);
        return id == null ? null : parties.get(id);
    }

    public Collection<Party> all() { return List.copyOf(parties.values()); }

    public boolean sameParty(UUID a, UUID b) {
        UUID pa = partyOf.get(a);
        return pa != null && pa.equals(partyOf.get(b));
    }

    /** Friendly fire rule (D7): damage between two members of the same party is blocked unless that party turned it on. */
    public boolean blocksDamage(UUID attacker, UUID victim) {
        if (attacker.equals(victim) || !sameParty(attacker, victim)) return false;
        return !partyOf(attacker).friendlyFire;
    }

    public Outcome create(UUID player) {
        if (partyOf.containsKey(player)) return Outcome.of(Status.ALREADY_IN_PARTY);
        Party p = new Party(UUID.randomUUID(), player);
        parties.put(p.id, p);
        partyOf.put(player, p.id);
        invites.remove(player);
        return Outcome.ok(p, List.of(player));
    }

    /** Invites {@code target}; creates a party for the inviter if they have none. Only the leader can invite. */
    public Outcome invite(UUID inviter, UUID target, long now) {
        if (inviter.equals(target)) return Outcome.of(Status.SELF);
        if (partyOf.containsKey(target)) return Outcome.of(Status.TARGET_IN_PARTY);
        Party p = partyOf(inviter);
        if (p == null) p = create(inviter).party();
        else if (!p.leader.equals(inviter)) return Outcome.of(Status.NOT_LEADER);
        if (p.size() >= maxSize) return Outcome.of(Status.FULL);
        invites.put(target, new Invite(p.id, inviter, now + INVITE_MS));
        return Outcome.ok(p, List.of(target));
    }

    public Outcome accept(UUID player, long now) {
        if (partyOf.containsKey(player)) return Outcome.of(Status.ALREADY_IN_PARTY);
        Invite inv = invites.remove(player);
        if (inv == null) return Outcome.of(Status.NO_INVITE);
        if (now > inv.expiresAt) return Outcome.of(Status.INVITE_EXPIRED);
        Party p = parties.get(inv.party);
        if (p == null) return Outcome.of(Status.NO_INVITE);   // the party was disbanded meanwhile
        if (p.size() >= maxSize) return Outcome.of(Status.FULL);
        p.members.add(player);
        partyOf.put(player, p.id);
        return Outcome.ok(p, List.of(player));
    }

    /** Leaves the party. A leaving leader hands over to the next member; the last member leaving disbands it. */
    public Outcome leave(UUID player) {
        Party p = partyOf(player);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        p.members.remove(player);
        partyOf.remove(player);
        if (p.members.isEmpty()) {
            parties.remove(p.id);
            dropInvitesTo(p.id);
        } else if (p.leader.equals(player)) {
            p.leader = p.members.iterator().next();
        }
        return Outcome.ok(p, List.of(player));
    }

    public Outcome kick(UUID leader, UUID target) {
        Party p = partyOf(leader);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        if (!p.leader.equals(leader)) return Outcome.of(Status.NOT_LEADER);
        if (leader.equals(target)) return Outcome.of(Status.SELF);
        if (!p.members.contains(target)) return Outcome.of(Status.TARGET_NOT_IN_YOUR_PARTY);
        return leave(target);
    }

    public Outcome disband(UUID leader) {
        Party p = partyOf(leader);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        if (!p.leader.equals(leader)) return Outcome.of(Status.NOT_LEADER);
        List<UUID> gone = new ArrayList<>(p.members);
        for (UUID m : gone) partyOf.remove(m);
        parties.remove(p.id);
        dropInvitesTo(p.id);
        return Outcome.ok(p, gone);
    }

    public Outcome setFriendlyFire(UUID leader, boolean on) {
        Party p = partyOf(leader);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        if (!p.leader.equals(leader)) return Outcome.of(Status.NOT_LEADER);
        p.friendlyFire = on;
        return Outcome.ok(p, List.of());
    }

    public Outcome promote(UUID leader, UUID target) {
        Party p = partyOf(leader);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        if (!p.leader.equals(leader)) return Outcome.of(Status.NOT_LEADER);
        if (!p.members.contains(target)) return Outcome.of(Status.TARGET_NOT_IN_YOUR_PARTY);
        p.leader = target;
        return Outcome.ok(p, List.of());   // nobody joined or left (review C25: listing the target here made a false Joined event)
    }

    /**
     * When the leader goes offline: leadership passes to the first member for whom {@code online} is true. Returns the new leader,
     * or null when the player was not a leader or no other member is online (then nothing changes).
     */
    public UUID handOverFrom(UUID leaver, java.util.function.Predicate<UUID> online) {
        Party p = partyOf(leaver);
        if (p == null || !p.leader.equals(leaver)) return null;
        for (UUID m : p.members) {
            if (!m.equals(leaver) && online.test(m)) {
                p.leader = m;
                return m;
            }
        }
        return null;
    }

    /** The party an open invite is for, or null (expired invites count as none). */
    public UUID pendingInvite(UUID player, long now) {
        Invite inv = invites.get(player);
        return inv == null || now > inv.expiresAt ? null : inv.party;
    }

    private void dropInvitesTo(UUID party) {
        invites.values().removeIf(i -> i.party.equals(party));
    }

    // ---- loading (used by PartyData) ----

    /** Restores a saved party. Members already in another party are skipped, so a corrupt save cannot put a player in two parties. */
    public void restore(UUID id, UUID leader, List<UUID> members, boolean friendlyFire) {
        Party p = new Party(id, leader);
        p.members.clear();
        for (UUID m : members) if (!partyOf.containsKey(m)) p.members.add(m);
        if (p.members.isEmpty()) return;
        if (!p.members.contains(leader)) p.leader = p.members.iterator().next();
        p.friendlyFire = friendlyFire;
        parties.put(id, p);
        for (UUID m : p.members) partyOf.put(m, id);
    }

    public Set<UUID> partyIds() { return Set.copyOf(parties.keySet()); }
}
