package com.ashraf.encounter.music;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.PhaseDef;
import com.ashraf.encounter.core.events.AlignmentChangedEvent;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.core.events.PartyLevelEvent;
import com.ashraf.encounter.faction.FactionDef;
import com.ashraf.encounter.faction.FactionRegistry;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Boss music (0.4, D39, D50 to D59): built-in tracks per boss and phase, and the optional Music Triggers bridge. One registration call
 * from {@code Encounter}. Driven only by the fight, party and alignment events, so it never edits the boss classes.
 * Commands: {@code /encounter music errors | list} (op); {@code /encounter errors} lists the music errors too (C97).
 */
public final class BossMusic {
    private BossMusic() {}

    public static void register(IEventBus modBus, ModContainer container) {
        MusicConfig.register(container);
        modBus.addListener(MusicNet::payloads);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((AddReloadListenerEvent e) -> e.addListener(new BossMusicRegistry()));
        bus.addListener(FightMusic::onStart);
        bus.addListener(FightMusic::onPhase);
        bus.addListener(FightMusic::onDefeated);
        bus.addListener(FightMusic::onWiped);
        bus.addListener((ServerTickEvent.Post e) -> FightMusic.tick(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> FightMusic.clear());
        bus.addListener((ServerStartedEvent e) -> registerNames(e.getServer(), "server start"));
        bus.addListener((OnDatapackSyncEvent e) -> {   // after /reload (player == null): new bosses, phases or tiers get listed too
            if (e.getPlayer() == null) registerNames(e.getPlayerList().getServer(), "reload");
        });
        bus.addListener(BossMusic::onPartyLevel);
        bus.addListener(BossMusic::onAlignment);
        bus.addListener((RegisterCommandsEvent e) -> commands(e.getDispatcher()));
    }

    // ---- Music Triggers: names and the party / alignment events ----

    /** Every name Encounter can fire with the data loaded now (bosses, their phases, faction tiers), sorted. */
    public static Set<String> allNames() {
        Set<String> out = new TreeSet<>(MusicNames.fixed());
        for (ResourceLocation id : BossRegistry.ids()) {
            List<String> phases = BossRegistry.get(id).map(d -> d.phases().stream().map(PhaseDef::id).toList()).orElse(List.of());
            out.addAll(MusicNames.forBoss(MusicNames.key(id.getNamespace(), id.getPath()), phases));
        }
        for (Map.Entry<ResourceLocation, FactionDef> f : FactionRegistry.all().entrySet()) {
            String key = MusicNames.key(f.getKey().getNamespace(), f.getKey().getPath());
            for (FactionDef.Tier t : f.getValue().tiers()) out.add(MusicNames.tier(key, t.name()));
        }
        return out;
    }

    private static void registerNames(MinecraftServer server, String why) {
        if (!MusicTriggersBridge.live()) return;
        Set<String> names = allNames();
        MusicTriggersBridge.register(names);
        Encounter.LOG.info("Music Triggers: {} Encounter music events registered ({})", names.size(), why);
    }

    private static void onPartyLevel(PartyLevelEvent e) {
        if (e.getNewLevel() <= e.getOldLevel()) return;
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        PartyBook book = server == null ? null : Parties.book(server);
        PartyBook.Party party = book == null ? null : book.byId(e.getParty());
        if (party == null) return;
        List<UUID> online = new ArrayList<>();
        for (UUID m : party.members()) if (Parties.player(server, m) != null) online.add(m);
        MusicTriggersBridge.fireFor(server.overworld(), MusicNames.PARTY_LEVEL_UP, null, online);
    }

    private static void onAlignment(AlignmentChangedEvent e) {
        if (!e.tierChanged()) return;
        ServerPlayer p = e.getPlayer();
        String faction = MusicNames.key(e.getFaction().getNamespace(), e.getFaction().getPath());
        MusicTriggersBridge.fireFor(p.serverLevel(), MusicNames.tier(faction, e.getNewTier()), null, List.of(p.getUUID()));
    }

    // ---- commands ----

    private static void commands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("encounter").then(Commands.literal("music").requires(s -> s.hasPermission(2))
                .then(Commands.literal("errors").executes(c -> {
                    var errs = BossMusicRegistry.errors();
                    if (errs.isEmpty()) c.getSource().sendSuccess(() -> Component.literal("No boss music file has a problem."), false);
                    errs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("boss music " + id + ": " + why)));
                    return errs.size();
                }))
                .then(Commands.literal("list").executes(c -> {
                    var all = BossMusicRegistry.all();
                    c.getSource().sendSuccess(() -> Component.literal(all.isEmpty() ? "No boss music loaded."
                            : "Boss music: " + String.join(", ", all.keySet().stream().map(ResourceLocation::toString).sorted().toList())
                            + (MusicTriggersBridge.live() ? " (Music Triggers found: events are sent)" : " (Music Triggers not installed)")), false);
                    return all.size();
                }))));
    }
}
