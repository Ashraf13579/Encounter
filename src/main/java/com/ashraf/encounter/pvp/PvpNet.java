package com.ashraf.encounter.pvp;

import com.ashraf.encounter.Encounter;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The fight HUD's one message (D160): the server sends it on every change and once a second; the client only draws it. */
public final class PvpNet {
    private PvpNet() {}

    public static volatile Consumer<CustomPacketPayload> clientSink = p -> {};
    static final int TEXT = 48;

    /**
     * {@code on} false hides the HUD. {@code phase}: 0 countdown, 1 fight, 2 overtime, 3 ended. {@code lives} -1 unlimited.
     * {@code result} at the end: 1 win, 0 draw, -1 loss.
     */
    public record Hud(boolean on, String title, int seconds, int phase, String nameA, String nameB, int standingA, int standingB,
                      int scoreA, int scoreB, boolean scoreMode, int lives, boolean out, int result) implements CustomPacketPayload {
        public static final Type<Hud> TYPE = new Type<>(Encounter.id("pvp_hud"));
        public static final Hud OFF = new Hud(false, "", 0, 0, "", "", 0, 0, 0, 0, false, 0, false, 0);
        public static final StreamCodec<FriendlyByteBuf, Hud> CODEC = StreamCodec.of(
                (buf, h) -> {
                    buf.writeBoolean(h.on);
                    buf.writeUtf(clamp(h.title), TEXT);
                    buf.writeVarInt(Math.max(0, Math.min(36_000, h.seconds)));
                    buf.writeByte(Math.max(0, Math.min(3, h.phase)));
                    buf.writeUtf(clamp(h.nameA), TEXT);
                    buf.writeUtf(clamp(h.nameB), TEXT);
                    buf.writeVarInt(clampN(h.standingA));
                    buf.writeVarInt(clampN(h.standingB));
                    buf.writeVarInt(clampN(h.scoreA));
                    buf.writeVarInt(clampN(h.scoreB));
                    buf.writeBoolean(h.scoreMode);
                    buf.writeVarInt(Math.max(-1, Math.min(99, h.lives)) + 1);
                    buf.writeBoolean(h.out);
                    buf.writeByte(Math.max(-1, Math.min(1, h.result)) + 1);
                },
                buf -> new Hud(buf.readBoolean(), buf.readUtf(TEXT), Math.min(36_000, buf.readVarInt()), Math.min(3, buf.readByte()),
                        buf.readUtf(TEXT), buf.readUtf(TEXT), clampN(buf.readVarInt()), clampN(buf.readVarInt()), clampN(buf.readVarInt()),
                        clampN(buf.readVarInt()), buf.readBoolean(), Math.min(99, buf.readVarInt() - 1), buf.readBoolean(), Math.max(-1, Math.min(1, buf.readByte() - 1))));

        @Override public Type<Hud> type() { return TYPE; }
    }

    private static String clamp(String s) { return s.length() > TEXT ? s.substring(0, TEXT) : s; }
    private static int clampN(int n) { return Math.max(0, Math.min(1000, n)); }

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
                .playToClient(Hud.TYPE, Hud.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p))));
    }

    private static boolean talks(ServerPlayer p) {
        return !(p instanceof FakePlayer) && !p.hasDisconnected() && p.connection.hasChannel(Hud.TYPE);
    }

    /** What one player's HUD shows of a match. Public for tests. */
    public static Hud hudFor(Match m, UUID player) {
        MatchState s = m.state;
        int phase = switch (s.phase()) { case COUNTDOWN -> 0; case FIGHT -> 1; case OVERTIME -> 2; case ENDED -> 3; };
        int t = s.teamOf(player);
        int result = s.phase() != MatchState.Phase.ENDED || s.winner() == MatchState.DRAW ? 0 : s.winner() == t ? 1 : -1;
        return new Hud(true, m.mode.name(), (s.ticksLeft() + 19) / 20, phase, m.teamNames[0], m.teamNames[1], s.standing(0), s.standing(1),
                s.score(0), s.score(1), s.rules().score(), s.livesOf(player), s.isOut(player), result);
    }

    static void sendHud(ServerPlayer p, Match m) {
        if (talks(p)) PacketDistributor.sendToPlayer(p, hudFor(m, p.getUUID()));
    }

    static void sendHudOff(ServerPlayer p) {
        if (talks(p)) PacketDistributor.sendToPlayer(p, Hud.OFF);
    }
}
