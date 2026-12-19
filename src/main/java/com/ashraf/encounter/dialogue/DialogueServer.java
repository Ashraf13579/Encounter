package com.ashraf.encounter.dialogue;

import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.npc.Npcs;
import com.ashraf.encounter.npc.QuestGiverEntity;
import com.ashraf.encounter.party.ActionLimiter;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.ProgressionRegistry;
import com.ashraf.encounter.quest.QuestTriggers;
import com.ashraf.encounter.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Runs dialogues on the server (D136): each player's open talk (NPC, dialogue, node), the conditions (D134), the actions (D135), and
 * the {@code talk} objective (D137). The client only shows a node and says which choice it picked.
 */
public final class DialogueServer {
    private DialogueServer() {}

    public static volatile Consumer<CustomPacketPayload> clientSink = p -> {};
    public static final double REACH = 8.0;
    private static final ActionLimiter LIMIT = new ActionLimiter(10, 5);

    /** An open talk ({@code player}: who talks, dropped at logout). */
    public record Talk(ServerPlayer player, int npc, ResourceLocation dialogue, String node) {}
    private static final Map<UUID, Talk> TALKS = new ConcurrentHashMap<>();
    /** Test hook: the last view sent to each player (FakePlayers have no connection). */
    private static final Map<UUID, DialoguePayloads.View> LAST = new ConcurrentHashMap<>();

    public static void register(IEventBus modBus) {
        modBus.addListener(DialogueServer::payloads);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            TALKS.remove(e.getEntity().getUUID());
            LAST.remove(e.getEntity().getUUID());
            LIMIT.forget(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener(DialogueServer::onTick);
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(DialoguePayloads.Choose.TYPE, DialoguePayloads.Choose.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) choose(sp, p);
        }));
        r.playToClient(DialoguePayloads.View.TYPE, DialoguePayloads.View.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
    }

    public static Talk talk(ServerPlayer sp) { return TALKS.get(sp.getUUID()); }
    public static DialoguePayloads.View lastView(ServerPlayer sp) { return LAST.get(sp.getUUID()); }

    /** The player used the NPC: start its dialogue at its start node (D133). */
    public static void open(ServerPlayer sp, QuestGiverEntity npc) {
        ResourceLocation id = ResourceLocation.tryParse(npc.dialogue());
        DialogueDef d = Npcs.DIALOGUES.get(id).orElse(null);
        if (d == null) {
            sp.sendSystemMessage(Component.literal(npc.displayName() + " has nothing to say."));
            return;
        }
        talked(sp, npc.preset(), null);
        go(sp, npc, id, d, d.start(), "");
    }

    /** Enters {@code node} (following its redirects), remembers it, counts it for talk objectives, and shows it. */
    private static void go(ServerPlayer sp, QuestGiverEntity npc, ResourceLocation id, DialogueDef d, String node, String notice) {
        DialogueLogic.Facts f = facts(sp);
        String at = DialogueLogic.enter(d, node, f);
        DialogueDef.Node n = d.nodes().get(at);
        TALKS.put(sp.getUUID(), new Talk(sp, npc.getId(), id, at));
        talked(sp, npc.preset(), at);
        String player = sp.getName().getString();
        List<String> pages = n.pages().stream().map(p -> DialogueLogic.fill(p, player)).toList();
        if (pages.isEmpty()) pages = List.of("...");
        List<Integer> ids = DialogueLogic.visibleChoices(n, f);
        List<String> texts = new ArrayList<>();
        for (int k : ids) texts.add(DialogueLogic.fill(n.choices().get(k).text(), player));
        send(sp, new DialoguePayloads.View(false, npc.getId(), npc.displayName(), n.speaker().isEmpty() ? npc.displayName() : n.speaker(), at,
                pages, ids, texts, notice));
    }

    /** The client picked a choice (or closed). Everything is checked again here (D136). */
    public static void choose(ServerPlayer sp, DialoguePayloads.Choose c) {
        Talk t = TALKS.get(sp.getUUID());
        if (c.choice() == DialoguePayloads.CLOSE) {
            TALKS.remove(sp.getUUID());
            return;
        }
        if (t == null) {
            send(sp, DialoguePayloads.View.closed(""));
            return;
        }
        if (!LIMIT.tryAcquire(sp.getUUID(), System.currentTimeMillis())) return;
        QuestGiverEntity npc = near(sp, t.npc());
        DialogueDef d = Npcs.DIALOGUES.get(t.dialogue()).orElse(null);
        DialogueDef.Node n = d == null ? null : d.nodes().get(t.node());
        if (npc == null || n == null) {
            end(sp, npc == null ? "You are too far away." : "");
            return;
        }
        if (c.npc() != t.npc() || !c.node().equals(t.node()) || !DialogueLogic.visibleChoices(n, facts(sp)).contains(c.choice())) {
            go(sp, npc, t.dialogue(), d, t.node(), "");   // stale or not offered: show where the talk really is
            return;
        }
        DialogueDef.Choice ch = n.choices().get(c.choice());
        for (DialogueDef.Action a : ch.actions()) {
            String why = run(sp, a);
            if (why != null) {   // D135: a failed action stops the choice; the player stays and sees why
                go(sp, npc, t.dialogue(), d, t.node(), why);
                return;
            }
        }
        if (ch.target().equals(DialogueDef.END)) end(sp, "");
        else go(sp, npc, t.dialogue(), d, ch.target(), "");
    }

    /** Runs one action. Null when it worked, else a sentence for the player. */
    static String run(ServerPlayer sp, DialogueDef.Action a) {
        return switch (a.type()) {
            case "accept" -> {
                String why = Quests.accept(sp, ResourceLocation.tryParse(a.quest()), true);
                yield why == null ? null : sentence(why);
            }
            case "turn_in" -> {
                QuestTriggers.Delivery dl = QuestTriggers.handIn(sp, ResourceLocation.tryParse(a.quest()));
                if (dl.items() > 0) sp.sendSystemMessage(Component.literal(dl.line()));
                yield dl.items() > 0 ? null : dl.line();
            }
            case "set_flag", "clear_flag" -> {
                String why = Quests.setFlag(sp, a.flag(), a.type().equals("set_flag"));
                yield why == null ? null : sentence(why);
            }
            default -> {
                MinecraftServer server = sp.getServer();
                if (server != null)
                    server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                            a.command().replace("{player}", sp.getGameProfile().getName()));
                yield null;
            }
        };
    }

    /** The talk objective (D137): opening an NPC's dialogue counts for objectives without a node; reaching a node for those naming it. */
    private static void talked(ServerPlayer sp, String preset, String node) {
        ResourceLocation who = ResourceLocation.tryParse(preset);
        if (who == null) return;
        Quests.progress(sp, "talk", (o, c) -> {
            if (c >= 1 || !who.equals(ResourceLocation.tryParse(o.npc()))) return c;
            return o.node().isEmpty() || o.node().equals(node) ? 1 : c;
        });
    }

    private static void end(ServerPlayer sp, String notice) {
        TALKS.remove(sp.getUUID());
        send(sp, DialoguePayloads.View.closed(notice));
    }

    /** The NPC of an open talk if it is still there and within reach, else null. */
    private static QuestGiverEntity near(ServerPlayer sp, int npc) {
        Entity e = sp.level().getEntity(npc);
        if (!(e instanceof QuestGiverEntity q) || !q.isAlive() || q.distanceToSqr(sp) > REACH * REACH) return null;
        return q;
    }

    private static void onTick(ServerTickEvent.Post e) {
        if (TALKS.isEmpty() || e.getServer().getTickCount() % 10 != 0) return;
        for (Map.Entry<UUID, Talk> t : List.copyOf(TALKS.entrySet())) {
            ServerPlayer sp = t.getValue().player();
            if (sp.isRemoved()) TALKS.remove(t.getKey());
            else if (near(sp, t.getValue().npc()) == null) end(sp, "You walked away.");   // D136
        }
    }

    /** What conditions may ask about {@code sp} (D134). */
    public static DialogueLogic.Facts facts(ServerPlayer sp) {
        return new DialogueLogic.Facts() {
            @Override public boolean hasFlag(String flag) { return Quests.data(sp).hasFlag(flag); }
            @Override public Set<String> questStates(String id) { return Quests.states(sp, ResourceLocation.tryParse(id)); }
            @Override public int factionPoints(String faction) {
                ResourceLocation id = ResourceLocation.tryParse(faction);
                return id == null ? 0 : Factions.points(sp, id);
            }
            @Override public int partyLevel() {
                PartyBook.Party p = Quests.party(sp);
                return p == null ? 0 : ProgressionRegistry.current().levelFor(p.xp());
            }
            @Override public boolean inParty() { return Quests.party(sp) != null; }
        };
    }

    private static void send(ServerPlayer sp, DialoguePayloads.View v) {
        LAST.put(sp.getUUID(), v);
        if (!(sp instanceof FakePlayer) && sp.connection != null && sp.connection.hasChannel(v)) PacketDistributor.sendToPlayer(sp, v);
    }

    private static String sentence(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1) + (s.endsWith(".") ? "" : ".");
    }
}
