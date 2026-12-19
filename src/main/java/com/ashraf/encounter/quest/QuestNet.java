package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.party.ActionLimiter;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Quest board and log networking (D120, D121, D123). The server trusts nothing from the client: a board action needs the board within
 * {@link #REACH} blocks and the quest on that board; actions are rate-limited. While a screen is open its player is a viewer and gets a
 * fresh {@link QuestPayloads.View} whenever their quests (or their party's) change.
 */
public final class QuestNet {
    private QuestNet() {}

    public static volatile Consumer<CustomPacketPayload> clientSink = p -> {};
    public static final double REACH = 8.0;
    private static final ActionLimiter LIMIT = new ActionLimiter(10, 5);

    /** What a viewer has open: the log (board null) or a board. */
    private record Viewing(BlockPos board, String boardId) {}
    private static final Map<UUID, Viewing> VIEWERS = new ConcurrentHashMap<>();

    static void register(IEventBus modBus) {
        modBus.addListener(QuestNet::payloads);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            LIMIT.forget(e.getEntity().getUUID());
            VIEWERS.remove(e.getEntity().getUUID());
        });
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(QuestPayloads.Action.TYPE, QuestPayloads.Action.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) onAction(sp, p);
        }));
        r.playToClient(QuestPayloads.View.TYPE, QuestPayloads.View.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToClient(QuestPayloads.Hud.TYPE, QuestPayloads.Hud.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToClient(QuestPayloads.Notice.TYPE, QuestPayloads.Notice.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
    }

    /** Opens the log on a client. False if its client cannot (the caller then prints the list). */
    public static boolean openLog(ServerPlayer sp) {
        if (!talks(sp)) return false;
        VIEWERS.put(sp.getUUID(), new Viewing(null, ""));
        send(sp, true);
        return true;
    }

    /** Opens a board's screen (from using the block). Without the mod on the client, the list goes to chat. */
    public static void openBoard(ServerPlayer sp, BlockPos pos, String boardId) {
        if (!talks(sp)) {
            for (QuestLines.Line l : QuestLines.board(sp, boardId))
                sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(l.title() + (l.note().isEmpty() ? "" : " (" + l.note() + ")")));
            return;
        }
        VIEWERS.put(sp.getUUID(), new Viewing(pos.immutable(), boardId));
        send(sp, true);
    }

    private static void send(ServerPlayer sp, boolean open) {
        Viewing v = VIEWERS.get(sp.getUUID());
        if (v == null) return;
        QuestPayloads.View view = v.board == null
                ? new QuestPayloads.View(open, false, BlockPos.ZERO, "", QuestLines.log(sp))
                : new QuestPayloads.View(open, true, v.board, v.boardId, QuestLines.board(sp, v.boardId));
        PacketDistributor.sendToPlayer(sp, view);
    }

    /** Sends the tracker's lines to one player (D131). */
    public static void sendHud(ServerPlayer sp) {
        if (talks(sp)) PacketDistributor.sendToPlayer(sp, new QuestPayloads.Hud(QuestLines.hud(sp)));
    }

    /** After a change: re-sends the tracker of {@code actor} and their party's online members, and their open screens. */
    public static void refresh(MinecraftServer server, ServerPlayer actor, UUID party) {
        if (server == null) return;
        Set<UUID> who = new HashSet<>();
        if (actor != null) who.add(actor.getUUID());
        PartyBook.Party p = party == null ? null : Parties.book(server).byId(party);
        if (p != null) who.addAll(p.members());
        for (UUID u : who) {
            ServerPlayer sp = Parties.player(server, u);
            if (sp == null) continue;
            sendHud(sp);
            if (VIEWERS.containsKey(u)) send(sp, false);
        }
    }

    /** One intent from a client screen. Public so GameTests drive the exact server path. */
    public static void onAction(ServerPlayer sp, QuestPayloads.Action a) {
        if (a.kind() == QuestPayloads.Action.CLOSE) {   // never rate-limited, like the party screen
            VIEWERS.remove(sp.getUUID());
            return;
        }
        if (a.kind() == QuestPayloads.Action.OPEN_LOG) {
            openLog(sp);
            return;
        }
        if (!LIMIT.tryAcquire(sp.getUUID(), System.currentTimeMillis())) {
            notice(sp, false, "Slow down.");
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(QuestPayloads.clamp(a.quest(), QuestPayloads.ID_TEXT));
        switch (a.kind()) {
            case QuestPayloads.Action.OPEN_BOARD -> {
                QuestBoardBlockEntity be = board(sp, a.pos());
                if (be != null) openBoard(sp, a.pos(), be.board());
            }
            case QuestPayloads.Action.ACCEPT -> {
                QuestBoardBlockEntity be = board(sp, a.pos());
                QuestDef def = id == null ? null : QuestRegistry.get(id).orElse(null);
                if (be == null) notice(sp, false, "Stand at the board.");
                else if (def == null || !def.boards().contains(be.board())) notice(sp, false, "That quest is not on this board.");
                else {
                    String why = Quests.accept(sp, id, true);
                    notice(sp, why == null, why == null ? "Accepted: " + def.title() : capital(why));
                }
            }
            case QuestPayloads.Action.DELIVER -> {
                if (board(sp, a.pos()) == null || id == null) notice(sp, false, "Stand at the board.");
                else {
                    String line = QuestTriggers.deliver(sp, id);
                    notice(sp, line.startsWith("Handed"), line);
                }
            }
            case QuestPayloads.Action.TRACK -> {   // toggle (D130); only a quest the player has, own or party's
                PlayerQuests d = Quests.data(sp);
                String q = id == null ? "" : id.toString();
                boolean has = QuestLines.log(sp).stream().anyMatch(l -> l.id().equals(q) && l.state() == QuestLines.ACTIVE);
                if (d.tracked().contains(q)) Quests.setData(sp, d.untrack(q));
                else if (has) Quests.setData(sp, d.track(q));
                else notice(sp, false, "You do not have that quest.");
            }
            case QuestPayloads.Action.ABANDON -> {
                String why = id == null ? "No such quest." : Quests.abandon(sp, id);
                notice(sp, why == null, why == null ? "Abandoned." : capital(why));
            }
            default -> Encounter.LOG.warn("Quests: ignored an unknown screen action {} from {}", a.kind(), sp.getName().getString());
        }
        PartyBook.Party p = Quests.party(sp);
        refresh(sp.getServer(), sp, p == null ? null : p.id);   // includes sp when their screen is open
    }

    /** The board at {@code pos} if {@code sp} is close enough to use it, else null. */
    private static QuestBoardBlockEntity board(ServerPlayer sp, BlockPos pos) {
        if (pos == null || sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REACH * REACH) return null;
        if (!sp.level().isLoaded(pos)) return null;
        return sp.level().getBlockEntity(pos) instanceof QuestBoardBlockEntity be ? be : null;
    }

    /** True if this player's client has the quest screens (false for vanilla clients and for fake players, which have no channel). */
    private static boolean talks(ServerPlayer sp) {
        return !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer) && sp.connection.hasChannel(QuestPayloads.View.TYPE);
    }

    private static String capital(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1) + "."; }

    private static void notice(ServerPlayer sp, boolean ok, String text) {
        if (talks(sp)) PacketDistributor.sendToPlayer(sp, new QuestPayloads.Notice(ok, text));
    }
}
