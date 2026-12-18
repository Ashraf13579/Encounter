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
    /** Longest party name (0.3, D13). */
    public static final int MAX_NAME = 24;
    /** Hard ceiling on party size whatever the config and perks say (the screen's member list is limited to this). */
    public static final int MAX_PARTY = 64;

    public enum Status { OK, ALREADY_IN_PARTY, NOT_IN_PARTY, NOT_LEADER, FULL, NO_INVITE, INVITE_EXPIRED, SELF, TARGET_IN_PARTY, TARGET_NOT_IN_YOUR_PARTY, INVALID_NAME }

    /** A party. Members keep their join order; the first is not special, {@code leader} is. */
    public static final class Party {
        public final UUID id;
        UUID leader;
        final LinkedHashSet<UUID> members = new LinkedHashSet<>();
        boolean friendlyFire;
        String name = "";
        long createdAt;
        long xp;

        Party(UUID id, UUID leader) {
            this.id = id;
            this.leader = leader;
            members.add(leader);
        }

        public UUID leader() { return leader; }
        public List<UUID> members() { return List.copyOf(members); }
        public boolean friendlyFire() { return friendlyFire; }
        public int size() { return members.size(); }
        /** The leader-chosen name, or "" for none (the screen then shows "<leader>'s party"). */
        public String name() { return name; }
        /** When the party was made (ms since 1970); its age is "together for ...". */
        public long createdAt() { return createdAt; }
        /** Party XP (0.3, D14). The level follows from it through the progression file. */
        public long xp() { return xp; }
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
    private java.util.function.ToIntFunction<Party> sizeBonus = p -> 0;

    public PartyBook(int maxSize) {
        this.maxSize = Math.max(2, maxSize);
    }

    public void setMaxSize(int maxSize) { this.maxSize = Math.max(2, maxSize); }
    public int maxSize() { return maxSize; }

    /** Extra slots a party has (the {@code max_size_bonus} perk, D15). Set by the server from the progression file. */
    public void setSizeBonus(java.util.function.ToIntFunction<Party> bonus) { this.sizeBonus = bonus == null ? p -> 0 : bonus; }

    /** Most members this party may have: the server limit plus its perk bonus. */
    public int maxSizeOf(Party p) { return Math.min(MAX_PARTY, maxSize + Math.max(0, sizeBonus.applyAsInt(p))); }

    public Party byId(UUID partyId) { return partyId == null ? null : parties.get(partyId); }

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
        return create(player, System.currentTimeMillis());
    }

    public Outcome create(UUID player, long now) {
        if (partyOf.containsKey(player)) return Outcome.of(Status.ALREADY_IN_PARTY);
        Party p = new Party(UUID.randomUUID(), player);
        p.createdAt = now;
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
        if (p == null) p = create(inviter, now).party();
        else if (!p.leader.equals(inviter)) return Outcome.of(Status.NOT_LEADER);
        if (p.size() >= maxSizeOf(p)) return Outcome.of(Status.FULL);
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
        if (p.size() >= maxSizeOf(p)) return Outcome.of(Status.FULL);
        p.members.add(player);
        partyOf.put(player, p.id);
        return Outcome.ok(p, List.of(player));
    }

    /** Turns an invite down (0.3: the screen's Decline button). */
    public Outcome decline(UUID player) {
        Invite inv = invites.remove(player);
        if (inv == null) return Outcome.of(Status.NO_INVITE);
        Party p = parties.get(inv.party);
        return p == null ? Outcome.of(Status.NO_INVITE) : Outcome.ok(p, List.of());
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

    /** Renames the party (leader only). The name is trimmed; see {@link #cleanName}. */
    public Outcome rename(UUID leader, String name) {
        Party p = partyOf(leader);
        if (p == null) return Outcome.of(Status.NOT_IN_PARTY);
        if (!p.leader.equals(leader)) return Outcome.of(Status.NOT_LEADER);
        String clean = cleanName(name);
        if (clean == null) return Outcome.of(Status.INVALID_NAME);
        p.name = clean;
        return Outcome.ok(p, List.of());
    }

    /** A valid party name: trimmed, 1 to {@value #MAX_NAME} characters, no formatting code sign and no control characters. Null if invalid. */
    public static String cleanName(String raw) {
        if (raw == null) return null;
        String s = raw.strip();
        if (s.isEmpty() || s.length() > MAX_NAME) return null;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\u00a7' || Character.isISOControl(ch) || Character.getType(ch) == Character.FORMAT) return null;   // FORMAT: bidi overrides, zero-width (review C29)
        }
        return s;
    }

    /** Adds party XP (saturating, never below 0). Returns the new XP, or -1 if there is no such party. */
    public long addXp(UUID partyId, long amount) {
        Party p = parties.get(partyId);
        if (p == null) return -1;
        long sum = amount > 0 && p.xp > Long.MAX_VALUE - amount ? Long.MAX_VALUE : p.xp + amount;
        p.xp = Math.max(0, sum);
        return p.xp;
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

    /** Players with an open invite to {@code party}. */
    public List<UUID> invitedTo(UUID party) {
        List<UUID> out = new ArrayList<>();
        invites.forEach((player, inv) -> { if (inv.party.equals(party)) out.add(player); });
        return out;
    }

    /** Who sent the open invite, or null (expired invites count as none). */
    public UUID pendingInviter(UUID player, long now) {
        Invite inv = invites.get(player);
        return inv == null || now > inv.expiresAt ? null : inv.inviter;
    }

    private void dropInvitesTo(UUID party) {
        invites.values().removeIf(i -> i.party.equals(party));
    }

    // ---- loading (used by PartyData) ----

    /** Restores a saved party. Members already in another party are skipped, so a corrupt save cannot put a player in two parties. */
    public void restore(UUID id, UUID leader, List<UUID> members, boolean friendlyFire) {
        restore(id, leader, members, friendlyFire, "", 0, 0);
    }

    /** Restores a saved party with its 0.3 data. An invalid saved name becomes "" (no name). */
    public void restore(UUID id, UUID leader, List<UUID> members, boolean friendlyFire, String name, long createdAt, long xp) {
        Party p = new Party(id, leader);
        String clean = cleanName(name);
        p.name = clean == null ? "" : clean;
        p.createdAt = createdAt;
        p.xp = Math.max(0, xp);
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
