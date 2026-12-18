package com.ashraf.encounter.party;

import com.ashraf.encounter.Encounter;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The party screen's network messages (0.3, D13). The client sends only {@link Action} (an intent: what to do and one short text);
 * the server answers with {@link Snapshot} (everything the screen shows) and {@link Notice} (the result line). Every string and list
 * has a hard limit on the wire, checked when reading, so a modified client or server cannot send huge payloads.
 */
public final class PartyPayloads {
    private PartyPayloads() {}

    /** Longest text in an {@link Action}: a UUID (kick, promote), a player name (16) or a party name (24). */
    public static final int ACTION_TEXT = 36;
    public static final int MAX_MEMBERS = PartyBook.MAX_PARTY;
    public static final int MAX_PERK_LINES = 128;
    public static final int NAME_TEXT = 32, PLAYER_TEXT = 16, PERK_TEXT = 96, NOTICE_TEXT = 256;

    /** Cuts a string to {@code max} characters so writing it never throws. */
    public static String clamp(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static int count(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new DecoderException("party payload list of " + n + " (max " + max + ")");
        return n;
    }

    // ---- client to server ----

    /** What the player clicked: {@code kind} is a {@link PartyActions.Kind} ordinal; {@code text} a name, UUID or new party name. */
    public record Action(int kind, String text) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(Encounter.id("party_action"));
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, a) -> { buf.writeVarInt(a.kind); buf.writeUtf(clamp(a.text, ACTION_TEXT), ACTION_TEXT); },
                buf -> new Action(buf.readVarInt(), buf.readUtf(ACTION_TEXT)));

        public Action(PartyActions.Kind kind, String text) { this(kind.ordinal(), clamp(text, ACTION_TEXT)); }

        @Override public Type<Action> type() { return TYPE; }
    }

    // ---- server to client ----

    public record Member(UUID id, String name, boolean online, float health, float maxHealth) {}

    public record PerkLine(int level, String text, boolean unlocked) {}

    /**
     * Everything the screen shows. {@code inParty} false: only the invite fields matter. {@code xpLevelStart} and {@code xpNextLevel}
     * are the totals for this level and the next ({@code xpNextLevel} -1 at the top level). {@code ageMs} is computed by the server
     * (no clock skew). {@code inviter} is "" when there is no open invite.
     */
    public record Snapshot(boolean inParty, String name, int level, int maxLevel, long xp, long xpLevelStart, long xpNextLevel, long ageMs,
                           boolean friendlyFire, int maxSize, UUID leader, List<Member> members, List<PerkLine> perks,
                           String inviter, String inviteParty) implements CustomPacketPayload {
        public static final UUID NOBODY = new UUID(0, 0);
        public static final Type<Snapshot> TYPE = new Type<>(Encounter.id("party_snapshot"));
        public static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(Snapshot::write, Snapshot::read);

        public static Snapshot none(String inviter, String inviteParty) {
            return new Snapshot(false, "", 0, 0, 0, 0, -1, 0, false, 0, NOBODY, List.of(), List.of(), inviter, inviteParty);
        }

        private static void write(FriendlyByteBuf buf, Snapshot s) {
            buf.writeBoolean(s.inParty);
            buf.writeUtf(clamp(s.name, NAME_TEXT), NAME_TEXT);
            buf.writeVarInt(s.level);
            buf.writeVarInt(s.maxLevel);
            buf.writeVarLong(s.xp);
            buf.writeVarLong(s.xpLevelStart);
            buf.writeLong(s.xpNextLevel);
            buf.writeVarLong(Math.max(0, s.ageMs));
            buf.writeBoolean(s.friendlyFire);
            buf.writeVarInt(s.maxSize);
            buf.writeUUID(s.leader);
            List<Member> ms = s.members.size() > MAX_MEMBERS ? s.members.subList(0, MAX_MEMBERS) : s.members;
            buf.writeVarInt(ms.size());
            for (Member m : ms) {
                buf.writeUUID(m.id);
                buf.writeUtf(clamp(m.name, PLAYER_TEXT), PLAYER_TEXT);
                buf.writeBoolean(m.online);
                buf.writeFloat(m.health);
                buf.writeFloat(m.maxHealth);
            }
            List<PerkLine> ps = s.perks.size() > MAX_PERK_LINES ? s.perks.subList(0, MAX_PERK_LINES) : s.perks;
            buf.writeVarInt(ps.size());
            for (PerkLine p : ps) {
                buf.writeVarInt(p.level);
                buf.writeUtf(clamp(p.text, PERK_TEXT), PERK_TEXT);
                buf.writeBoolean(p.unlocked);
            }
            buf.writeUtf(clamp(s.inviter, PLAYER_TEXT), PLAYER_TEXT);
            buf.writeUtf(clamp(s.inviteParty, NAME_TEXT), NAME_TEXT);
        }

        private static Snapshot read(FriendlyByteBuf buf) {
            boolean in = buf.readBoolean();
            String name = buf.readUtf(NAME_TEXT);
            int level = buf.readVarInt(), maxLevel = buf.readVarInt();
            long xp = buf.readVarLong(), start = buf.readVarLong(), next = buf.readLong(), age = buf.readVarLong();
            boolean ff = buf.readBoolean();
            int maxSize = buf.readVarInt();
            UUID leader = buf.readUUID();
            int nm = count(buf, MAX_MEMBERS);
            List<Member> members = new ArrayList<>(nm);
            for (int i = 0; i < nm; i++) members.add(new Member(buf.readUUID(), buf.readUtf(PLAYER_TEXT), buf.readBoolean(), buf.readFloat(), buf.readFloat()));
            int np = count(buf, MAX_PERK_LINES);
            List<PerkLine> perks = new ArrayList<>(np);
            for (int i = 0; i < np; i++) perks.add(new PerkLine(buf.readVarInt(), buf.readUtf(PERK_TEXT), buf.readBoolean()));
            return new Snapshot(in, name, level, maxLevel, xp, start, next, age, ff, maxSize, leader, List.copyOf(members), List.copyOf(perks),
                    buf.readUtf(PLAYER_TEXT), buf.readUtf(NAME_TEXT));
        }

        @Override public Type<Snapshot> type() { return TYPE; }
    }

    /** The answer to one action, shown on the screen's status line (and in chat). */
    public record Notice(boolean ok, String text) implements CustomPacketPayload {
        public static final Type<Notice> TYPE = new Type<>(Encounter.id("party_notice"));
        public static final StreamCodec<FriendlyByteBuf, Notice> CODEC = StreamCodec.of(
                (buf, n) -> { buf.writeBoolean(n.ok); buf.writeUtf(clamp(n.text, NOTICE_TEXT), NOTICE_TEXT); },
                buf -> new Notice(buf.readBoolean(), buf.readUtf(NOTICE_TEXT)));

        @Override public Type<Notice> type() { return TYPE; }
    }

    /** Opens the party screen ({@code /party} with no arguments). */
    public record Open() implements CustomPacketPayload {
        public static final Open INSTANCE = new Open();
        public static final Type<Open> TYPE = new Type<>(Encounter.id("party_open"));
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.unit(INSTANCE);

        @Override public Type<Open> type() { return TYPE; }
    }
}
