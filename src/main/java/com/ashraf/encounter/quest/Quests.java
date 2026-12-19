package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.core.events.QuestEvent;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.ProgressionRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The quest service (0.8, D110 to D128): personal quests on the player, party quests on the party (D114), accepting, abandoning,
 * progress and stages (D111), completion and rewards (D115). Triggers (kills, bosses, items, places, flags) are in {@link QuestTriggers};
 * commands in {@link QuestCommands}; the board and the log in {@link QuestNet}.
 */
public final class Quests {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Encounter.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerQuests>> DATA = ATTACHMENTS.register("quests",
            () -> AttachmentType.builder(() -> PlayerQuests.EMPTY).serialize(PlayerQuests.CODEC).copyOnDeath().build());

    private Quests() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        QuestRegistry.register();
        QuestBlocks.register(modBus);
        QuestTriggers.register();
        QuestCommands.register();
        QuestNet.register(modBus);
    }

    // ---- where books live ----

    public static PlayerQuests data(ServerPlayer p) { return p.getData(DATA); }

    static void setData(ServerPlayer p, PlayerQuests d) { p.setData(DATA, d); }

    /** Test hook: change a player's flags or book directly. */
    public static void setDataForTest(ServerPlayer p, PlayerQuests d) { setData(p, d); }

    /** Test hook: what a login does with owed rewards. */
    public static void payOwedForTest(ServerPlayer p) { payOwed(p); }

    /** The party of {@code p}, or null. */
    public static PartyBook.Party party(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        return server == null ? null : Parties.book(server).partyOf(p.getUUID());
    }

    /** The book a quest of {@code def} lives in for this player: the party's (party quests) or their own. Null: party quest, no party. */
    static QuestBook bookFor(ServerPlayer p, QuestDef def) {
        if (!def.party()) return data(p).book();
        PartyBook.Party party = party(p);
        return party == null ? null : PartyQuestData.get(p.getServer()).book(party.id);
    }

    static void saveBook(ServerPlayer p, QuestDef def, QuestBook b) {
        if (!def.party()) {
            setData(p, data(p).withBook(b));
            return;
        }
        PartyBook.Party party = party(p);
        if (party != null) PartyQuestData.get(p.getServer()).put(party.id, b);
    }

    /** Online members of a party (or just the player for a personal quest). */
    static List<ServerPlayer> audience(MinecraftServer server, UUID party, ServerPlayer self) {
        if (party == null) return self == null ? List.of() : List.of(self);
        PartyBook.Party p = Parties.book(server).byId(party);
        if (p == null) return self == null ? List.of() : List.of(self);
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID m : p.members()) {
            ServerPlayer sp = Parties.player(server, m);
            if (sp != null) out.add(sp);
        }
        return out;
    }

    // ---- prerequisites (D113) ----

    /** Why {@code p} may not take quest {@code id} now, or null if they may. */
    public static String cannotAccept(ServerPlayer p, ResourceLocation id, QuestDef def) {
        PartyBook.Party party = party(p);
        if (def.party() && party == null) return "this is a party quest: make or join a party first";
        QuestBook book = bookFor(p, def);
        String why = book.cannotTake(id.toString(), def, System.currentTimeMillis());
        if (why != null) return (def.party() ? "your party: " : "") + why;
        return requirementsFail(p, def);
    }

    /** The first prerequisite that does not hold, or null. */
    public static String requirementsFail(ServerPlayer p, QuestDef def) {
        QuestDef.Requires r = def.requires();
        PartyBook.Party party = party(p);
        QuestBook partyBook = party == null ? QuestBook.EMPTY : PartyQuestData.get(p.getServer()).book(party.id);
        for (String q : r.quests())
            if (!data(p).book().everDone(q) && !partyBook.everDone(q)) {
                QuestDef need = QuestRegistry.get(ResourceLocation.tryParse(q)).orElse(null);
                return "first finish " + (need == null ? q : need.title());
            }
        for (QuestDef.FactionRange f : r.factions()) {
            ResourceLocation fid = ResourceLocation.tryParse(f.id());
            if (fid == null || !f.holds(Factions.points(p, fid))) return "your standing with " + f.id() + " does not fit";
        }
        if (r.partyLevel() > 0) {
            if (party == null) return "needs a party of level " + r.partyLevel();
            int level = ProgressionRegistry.current().levelFor(party.xp());
            if (level < r.partyLevel()) return "needs a party of level " + r.partyLevel() + " (yours is " + level + ")";
        }
        for (String f : r.flags()) if (!data(p).hasFlag(f)) return "not yet";
        return null;
    }

    // ---- for dialogue (D134, D135) ----

    /** The dialogue quest states (D134) that hold for {@code p} and quest {@code id} now; a quest that is not loaded is only not_done. */
    public static java.util.Set<String> states(ServerPlayer p, ResourceLocation id) {
        QuestDef def = id == null ? null : QuestRegistry.get(id).orElse(null);
        if (def == null) return java.util.Set.of("not_done");
        java.util.Set<String> out = new java.util.HashSet<>();
        String key = id.toString();
        PartyBook.Party party = party(p);
        QuestBook own = data(p).book(), partyBook = party == null ? QuestBook.EMPTY : PartyQuestData.get(p.getServer()).book(party.id);
        out.add(own.everDone(key) || partyBook.everDone(key) ? "done" : "not_done");
        QuestBook book = bookFor(p, def);
        QuestProgress prog = book == null ? null : book.active().get(key);
        if (prog != null) {
            out.add("active");
            if (prog.valid(def)) {
                List<QuestDef.Objective> obj = def.stages().get(prog.stage()).objectives();
                for (int k = 0; k < obj.size(); k++) {
                    QuestDef.Objective o = obj.get(k);
                    if (!o.type().equals("deliver") || prog.count(k) >= o.target()) continue;
                    ResourceLocation item = ResourceLocation.tryParse(o.item());
                    var it = item == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(item).orElse(null);
                    if (it != null && p.getInventory().countItem(it) > 0) out.add("turn_in");
                }
            }
        }
        if (cannotAccept(p, id, def) == null) out.add("available");
        return out;
    }

    /** Sets or clears a flag for {@code p} (a dialogue action, D135). Null when it worked, else why not. */
    public static String setFlag(ServerPlayer p, String raw, boolean on) {
        String f = PlayerQuests.cleanFlag(raw);
        if (f == null) return "the flag " + raw + " is not a valid name";
        PlayerQuests d = data(p), now = on ? d.withFlag(f) : d.withoutFlag(f);
        if (on && now == d && !d.flags().contains(f)) return "too many flags";
        setData(p, now);
        if (on) QuestTriggers.recheck(p);
        return null;
    }

    // ---- accept, abandon ----

    /** Starts quest {@code id} for {@code p} (and their party for a party quest). Returns null when it worked, else why not. */
    public static String accept(ServerPlayer p, ResourceLocation id, boolean checkPrerequisites) {
        QuestDef def = QuestRegistry.get(id).orElse(null);
        if (def == null) return "no quest " + id;
        String why = checkPrerequisites ? cannotAccept(p, id, def) : (def.party() && party(p) == null ? "a party quest needs a party" : null);
        if (why != null) return why;
        QuestBook book = bookFor(p, def);
        if (book.isActive(id.toString())) return def.party() ? "your party already has it" : "already on it";
        saveBook(p, def, book.with(id.toString(), QuestProgress.start(def)));
        UUID partyId = def.party() ? party(p).id : null;
        for (ServerPlayer sp : audience(p.getServer(), partyId, p)) {
            setData(sp, data(sp).track(id.toString()));   // tracked at once on the HUD (D130), for every member online
            sp.sendSystemMessage(Component.literal((sp == p ? "Quest accepted: " : p.getName().getString() + " accepted a party quest: ") + def.title())
                    .withStyle(ChatFormatting.GOLD));
            String text = def.stages().get(0).text();
            if (!text.isBlank()) sp.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.GRAY));
        }
        NeoForge.EVENT_BUS.post(new QuestEvent.Accepted(id, p, partyId));
        QuestTriggers.recheck(p);   // a flag or an item already carried may finish an objective at once
        QuestNet.refresh(p.getServer(), p, partyId);
        return null;
    }

    /** Abandons a quest. A party quest only by the party leader. Returns null when it worked. */
    public static String abandon(ServerPlayer p, ResourceLocation id) {
        QuestDef def = QuestRegistry.get(id).orElse(null);
        String key = id.toString();
        if (def == null) {   // a missing quest (D124): drop it from the player's own book if it is there
            QuestBook b = data(p).book();
            if (!b.isActive(key)) return "you do not have that quest";
            setData(p, data(p).withBook(b.without(key)));
            return null;
        }
        QuestBook book = bookFor(p, def);
        if (book == null || !book.isActive(key)) return "you do not have that quest";
        PartyBook.Party party = def.party() ? party(p) : null;
        if (party != null && !party.leader().equals(p.getUUID())) return "only the party leader can abandon a party quest";
        saveBook(p, def, book.without(key));
        for (ServerPlayer sp : audience(p.getServer(), party == null ? null : party.id, p))
            sp.sendSystemMessage(Component.literal("Quest abandoned: " + def.title()).withStyle(ChatFormatting.GRAY));
        NeoForge.EVENT_BUS.post(new QuestEvent.Abandoned(id, p, party == null ? null : party.id));
        QuestNet.refresh(p.getServer(), p, party == null ? null : party.id);
        return null;
    }

    // ---- progress ----

    /**
     * Applies {@code f(objective, count) -> new count} to every active quest of {@code actor} (their own and their party's) whose
     * current stage has objectives of {@code type}, then moves finished stages on and completes finished quests (D111).
     */
    public static void progress(ServerPlayer actor, String type, BiFunction<QuestDef.Objective, Integer, Integer> f) {
        BiFunction<QuestDef.Objective, Integer, Integer> only = (o, c) -> o.type().equals(type) ? f.apply(o, c) : c;
        progressBook(actor, false, only);
        if (party(actor) != null) progressBook(actor, true, only);
    }

    /** Same as {@link #progress} on one book: the player's own ({@code party} false) or their party's. */
    static void progressBook(ServerPlayer actor, boolean party, BiFunction<QuestDef.Objective, Integer, Integer> f) {
        progressBook(actor, party, f, null);
    }

    /** {@code onlyQuest}: change only this quest (a turn-in), or null for every quest in the book. */
    static void progressBook(ServerPlayer actor, boolean party, BiFunction<QuestDef.Objective, Integer, Integer> f, String onlyQuest) {
        progressPerQuest(actor, party, def -> f, onlyQuest);
    }

    /** The general form: {@code perQuest} gives the update for each quest, for rules that depend on the quest (its party range). */
    static void progressPerQuest(ServerPlayer actor, boolean party, java.util.function.Function<QuestDef, BiFunction<QuestDef.Objective, Integer, Integer>> perQuest,
                                 String onlyQuest) {
        MinecraftServer server = actor.getServer();
        PartyBook.Party pt = party ? party(actor) : null;
        if (party && pt == null) return;
        QuestBook book = party ? PartyQuestData.get(server).book(pt.id) : data(actor).book();
        boolean changed = false;
        List<String> finished = new ArrayList<>();
        for (Map.Entry<String, QuestProgress> e : book.active().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            QuestDef def = id == null ? null : QuestRegistry.get(id).orElse(null);
            if (def == null || def.party() != party) continue;   // missing (D124), or the other kind of book
            if (onlyQuest != null && !onlyQuest.equals(e.getKey())) continue;
            QuestProgress old = e.getValue(), now = old.update(def, perQuest.apply(def));
            if (now == old) continue;
            changed = true;
            announceCounts(server, actor, pt, id, def, old, now);
            while (now != null && now.stageDone(def)) {
                NeoForge.EVENT_BUS.post(new QuestEvent.StageCompleted(id, actor, pt == null ? null : pt.id, now.stage()));
                QuestProgress next = now.nextStage(def);
                if (next == null) {
                    finished.add(e.getKey());
                    now = null;
                } else {
                    String text = def.stages().get(next.stage()).text();
                    for (ServerPlayer sp : audience(server, pt == null ? null : pt.id, actor))
                        sp.sendSystemMessage(Component.literal(def.title() + ": stage " + (next.stage() + 1) + " of " + def.stages().size()
                                + (text.isBlank() ? "" : ". " + text)).withStyle(ChatFormatting.YELLOW));
                    now = next;
                }
            }
            book = now == null ? book : book.with(e.getKey(), now);
        }
        if (!changed) return;
        if (party) PartyQuestData.get(server).put(pt.id, book);
        else setData(actor, data(actor).withBook(book));
        for (String q : finished) complete(actor, ResourceLocation.parse(q), party);
        if (!finished.isEmpty() || changed) QuestTriggers.recheckSoon(actor);   // a new stage may already be met (items, flags, places)
        QuestNet.refresh(server, actor, pt == null ? null : pt.id);
    }

    private static void announceCounts(MinecraftServer server, ServerPlayer actor, PartyBook.Party pt, ResourceLocation id, QuestDef def,
                                       QuestProgress old, QuestProgress now) {
        if (old.stage() != now.stage() || !now.valid(def)) return;
        List<QuestDef.Objective> obj = def.stages().get(now.stage()).objectives();
        for (int k = 0; k < obj.size(); k++) {
            if (old.count(k) == now.count(k)) continue;
            int target = obj.get(k).target();
            NeoForge.EVENT_BUS.post(new QuestEvent.Progress(id, actor, pt == null ? null : pt.id, now.stage(), k, now.count(k), target));
            Component line = Component.literal(def.title() + ": " + obj.get(k).label() + " " + Math.min(now.count(k), target) + "/" + target)
                    .withStyle(now.count(k) >= target ? ChatFormatting.GREEN : ChatFormatting.WHITE);
            for (ServerPlayer sp : audience(server, pt == null ? null : pt.id, actor)) sp.displayClientMessage(line, true);   // D122
        }
    }

    // ---- completion (D115) ----

    /** Finishes quest {@code id} now (rewards included). {@code party}: the party's book, else the player's own. */
    static void complete(ServerPlayer actor, ResourceLocation id, boolean party) {
        MinecraftServer server = actor.getServer();
        QuestDef def = QuestRegistry.get(id).orElse(null);
        if (def == null) return;
        long now = System.currentTimeMillis();
        if (!party) {
            setData(actor, data(actor).withBook(data(actor).book().complete(id.toString(), now)));
            actor.sendSystemMessage(Component.literal("Quest complete: " + def.title()).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            QuestRewards.give(actor, def);
            PartyBook.Party pt = party(actor);
            if (pt != null && def.rewards().partyXp() > 0) QuestRewards.partyXp(server, pt.id, def);
            NeoForge.EVENT_BUS.post(new QuestEvent.Completed(id, actor, null));
            return;
        }
        PartyBook.Party pt = party(actor);
        if (pt == null) return;
        PartyQuestData store = PartyQuestData.get(server);
        store.put(pt.id, store.book(pt.id).complete(id.toString(), now));
        QuestRewards.partyXp(server, pt.id, def);
        int range = def.rangeWith(com.ashraf.encounter.core.EncounterConfig.questPartyRange());
        for (UUID m : pt.members()) {
            ServerPlayer sp = Parties.player(server, m);
            if (sp == null) {
                if (range == 0) store.owe(m, id.toString());   // paid at their next login; with a range, an absent member is out of it
                continue;
            }
            if (!inRange(sp, actor, range)) {
                sp.sendSystemMessage(Component.literal("Your party finished " + def.title() + ", but you were too far away to share in it.")
                        .withStyle(ChatFormatting.GRAY));
                continue;
            }
            sp.sendSystemMessage(Component.literal("Party quest complete: " + def.title()).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            QuestRewards.give(sp, def);
        }
        NeoForge.EVENT_BUS.post(new QuestEvent.Completed(id, actor, pt.id));
    }

    /** True when {@code range} is 0 (no limit) or {@code a} is in {@code b}'s dimension within {@code range} blocks (D127). */
    static boolean inRange(ServerPlayer a, ServerPlayer b, int range) {
        return range <= 0 || a == b || a.level() == b.level() && a.distanceToSqr(b) <= (double) range * range;
    }

    /** {@code /encounter quest complete}: finish it now wherever it is (starting it first if needed). */
    public static String forceComplete(ServerPlayer p, ResourceLocation id) {
        QuestDef def = QuestRegistry.get(id).orElse(null);
        if (def == null) return "no quest " + id;
        QuestBook book = bookFor(p, def);
        if (book == null) return "a party quest needs a party";
        if (!book.isActive(id.toString())) saveBook(p, def, book.with(id.toString(), QuestProgress.start(def)));
        complete(p, id, def.party());
        QuestNet.refresh(p.getServer(), p, def.party() && party(p) != null ? party(p).id : null);
        return null;
    }

    /** Rewards a member was owed while offline (D115), paid at login. */
    static void payOwed(ServerPlayer p) {
        for (String q : PartyQuestData.get(p.getServer()).takeOwed(p.getUUID())) {
            ResourceLocation id = ResourceLocation.tryParse(q);
            QuestDef def = id == null ? null : QuestRegistry.get(id).orElse(null);
            if (def == null) continue;
            p.sendSystemMessage(Component.literal("While you were away your party finished " + def.title() + ". Your share:").withStyle(ChatFormatting.GREEN));
            QuestRewards.give(p, def);
        }
    }
}
