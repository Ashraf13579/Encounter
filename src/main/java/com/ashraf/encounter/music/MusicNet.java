package com.ashraf.encounter.music;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Boss music networking: one server-to-client payload. The client package sets {@link #clientSink}; the server never loads client classes. */
public final class MusicNet {
    private MusicNet() {}

    /** Set by {@code client/ClientBossMusic} at client setup. On a dedicated server it stays a no-op. */
    public static volatile Consumer<MusicCue> clientSink = c -> {};

    static void payloads(RegisterPayloadHandlersEvent e) {
        // optional: a client without Encounter's music (or an old Encounter) can still join; it just hears nothing
        e.registrar("1").optional().playToClient(MusicPayload.TYPE, MusicPayload.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p.cue())));
    }

    static void send(ServerPlayer p, MusicCue c) {
        // a fake player (GameTests, other mods' machines) has no channel: hasChannel would throw (C203)
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || p.connection == null || !p.connection.hasChannel(MusicPayload.TYPE)) return;
        PacketDistributor.sendToPlayer(p, MusicPayload.of(c));
    }
}
