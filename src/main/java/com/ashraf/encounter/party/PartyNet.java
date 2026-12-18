package com.ashraf.encounter.party;

import com.ashraf.encounter.Encounter;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Party screen networking (0.3, D13). The server trusts nothing from the client: an unknown action is dropped, actions are
 * rate-limited per player, names and UUIDs are checked here and every rule is {@link PartyBook}'s through {@link PartyActions}.
 * Payloads for the client are handed to {@link #clientSink}, which the client package sets; the server never loads client classes.
 */
public final class PartyNet {
    private PartyNet() {}

    /** Set by the client package (ClientParty) at client setup. On a dedicated server it stays a no-op and is never called. */
    public static volatile Consumer<CustomPacketPayload> clientSink = p -> {};

    /** 10 actions at once, then 5 per second (D21): far above clicking, far below a flood. */
    private static final ActionLimiter LIMIT = new ActionLimiter(10, 5);

    static void register(IEventBus modBus) {
        modBus.addListener(PartyNet::payloads);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> LIMIT.forget(e.getEntity().getUUID()));
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(PartyPayloads.Action.TYPE, PartyPayloads.Action.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) onAction(sp, p);
        }));
        r.playToClient(PartyPayloads.Snapshot.TYPE, PartyPayloads.Snapshot.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToClient(PartyPayloads.Notice.TYPE, PartyPayloads.Notice.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToClient(PartyPayloads.Open.TYPE, PartyPayloads.Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
    }

    /** Tells a client to open its party screen. False if its client cannot (then the caller prints the text list). */
    public static boolean openScreen(ServerPlayer sp) {
        if (!sp.connection.hasChannel(PartyPayloads.Open.TYPE)) return false;
        PacketDistributor.sendToPlayer(sp, PartyPayloads.Open.INSTANCE);
        return true;
    }

    /** One intent from a client's party screen. Public so tests and tools can drive the exact server path. */
    public static void onAction(ServerPlayer sp, PartyPayloads.Action a) {
        MinecraftServer server = sp.getServer();
        PartyActions.Kind kind = PartyActions.Kind.of(a.kind());
        if (server == null || kind == null) {
            Encounter.LOG.warn("Party: ignored an unknown screen action {} from {}", a.kind(), sp.getName().getString());
            return;
        }
        if (kind == PartyActions.Kind.CLOSE) {   // never rate-limited: a dropped CLOSE would keep the player a viewer (review C29)
            PartySync.close(sp.getUUID());
            return;
        }
        if (kind == PartyActions.Kind.OPEN) {    // not rate-limited either: it changes nothing and answers with one snapshot
            PartySync.open(sp.getUUID());
            PartySync.push(server, java.util.List.of(sp.getUUID()));
            return;
        }
        if (!LIMIT.tryAcquire(sp.getUUID(), System.currentTimeMillis())) {
            notice(sp, false, "Slow down.");
            return;
        }
        String text = PartyPayloads.clamp(a.text(), PartyPayloads.ACTION_TEXT).strip();
        UUID target = null;
        String targetName = "";
        switch (kind) {
            case INVITE -> {
                ServerPlayer t = text.isEmpty() || text.length() > PartyPayloads.PLAYER_TEXT ? null : server.getPlayerList().getPlayerByName(text);
                if (t == null) {
                    notice(sp, false, text.isEmpty() ? "Type a player's name first." : "No player named " + PartyPayloads.clamp(text, PartyPayloads.PLAYER_TEXT) + " is online.");
                    return;
                }
                target = t.getUUID();
                targetName = t.getName().getString();
            }
            case KICK, PROMOTE -> {
                try {
                    target = UUID.fromString(text);
                } catch (IllegalArgumentException bad) {
                    notice(sp, false, Parties.explain(PartyBook.Status.TARGET_NOT_IN_YOUR_PARTY));
                    return;
                }
                targetName = Parties.nameOf(server, target);
            }
            default -> { }
        }
        PartyActions.Result r = PartyActions.perform(server, sp, kind, target, targetName, text);
        notice(sp, r.ok(), r.message());
        if (!r.message().isEmpty()) sp.sendSystemMessage(Component.literal(r.message()).withStyle(r.ok() ? ChatFormatting.GREEN : ChatFormatting.RED));
        if (!r.ok()) PartySync.push(server, java.util.List.of(sp.getUUID()));   // a refused action may mean the screen is out of date
    }

    private static void notice(ServerPlayer sp, boolean ok, String text) {
        if (sp.connection.hasChannel(PartyPayloads.Notice.TYPE)) PacketDistributor.sendToPlayer(sp, new PartyPayloads.Notice(ok, text));
    }
}
