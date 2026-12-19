package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.pvp.Match;
import com.ashraf.encounter.pvp.Matches;
import com.ashraf.encounter.pvp.Pvp;
import com.ashraf.encounter.pvp.PvpNet;
import com.ashraf.encounter.pvp.PvpRewards;
import com.ashraf.encounter.pvp.Snapshot;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * DEV ONLY: the two-player PvP step of {@link DevMpPair} (0.9, D150 to D160). With real chat commands and real attacks:
 * <ol>
 *   <li>a kit duel: Dev challenges, Dev2 accepts on its own client, the countdown, Dev knocks Dev2 out with real sword hits; Dev2
 *   never dies, and both get their own things back; Dev gets +10 Light and Shadow and a win;</li>
 *   <li>a team match to a score of 2 with respawns: Dev alone against Dev2's party; Dev2 is knocked out twice and respawns between.</li>
 * </ol>
 * Each player's own client checks its HUD and that it never saw a death screen. Results: {@code [MP] RESULT} lines.
 */
final class DevMpPvp {
    private DevMpPvp() {}

    static final ResourceLocation TDM = Encounter.id("rig_tdm");
    private static final ResourceLocation LIGHT = Encounter.id("light_and_shadow");
    private static volatile int pointsBefore, winsBefore, deathsBefore;
    private static volatile GameType dev2ModeBefore = GameType.SURVIVAL;
    private static volatile boolean sawSpectator, guestSawDeath, guestSawCountdown, guestSawFight, guestSawScore;
    private static volatile int bestScore;

    static int run(Minecraft mc, MinecraftServer server, int t) {
        // ---- a kit duel ----
        DevMpPair.at(t, () -> DevMpPair.both(server, (a, b) -> {
            a.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 0.5, 0f, 0f);
            b.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 10.5, 180f, 0f);
            a.getInventory().add(new ItemStack(Items.DIAMOND, 3));
            b.getInventory().add(new ItemStack(Items.EMERALD, 4));
            pointsBefore = Factions.points(a, LIGHT);
            winsBefore = PvpRewards.stat(a, "duel", "win");
            deathsBefore = b.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
            dev2ModeBefore = b.gameMode.getGameModeForPlayer();
        }));
        DevMpPair.at(t + 6, () -> mc.player.connection.sendCommand("pvp challenge Dev2 encounter:duel_kit"));
        DevMpPair.at(t + 12, () -> DevMpPair.both(server, (a, b) -> b.sendSystemMessage(Component.literal("[rig] pvp accept"))));
        DevMpPair.at(t + 30, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            boolean kit = a.getInventory().countItem(Items.IRON_SWORD) == 1 && a.getInventory().countItem(Items.DIAMOND) == 0
                    && a.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE);
            DevMpPair.result("a kit duel starts from a real challenge and accept: both saved, the kit worn, adventure mode",
                    m != null && m == Matches.of(b.getUUID()) && Snapshot.has(a) && Snapshot.has(b) && kit && b.gameMode.getGameModeForPlayer() == GameType.ADVENTURE,
                    "match " + (m == null ? "none" : m.modeId()) + ", kit " + kit);
            b.sendSystemMessage(Component.literal("[rig] pvp watch"));
        }));
        DevMpPair.at(t + 40, () -> DevMpPair.shot(mc, "host_pvp_countdown"));
        // the countdown is 5 s; then Dev steps up to Dev2 and strikes with the kit's sword, a real attack each 13 ticks
        DevMpPair.at(t + 128, () -> mc.player.connection.send(new ServerboundSetCarriedItemPacket(swordSlot(mc))));
        DevMpPair.at(t + 128, () -> mc.player.getInventory().selected = swordSlot(mc));
        for (int k = 0; k < 16; k++) strike(mc, server, t + 130 + k * 13, false);
        DevMpPair.at(t + 160, () -> DevMpPair.shot(mc, "host_pvp_fight"));
        DevMpPair.at(t + 345, () -> DevMpPair.both(server, (a, b) -> {
            int deaths = b.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
            DevMpPair.result("Dev knocks Dev2 out with real hits and wins the duel; Dev2 never died",
                    PvpRewards.stat(a, "duel", "win") == winsBefore + 1 && deaths == deathsBefore && b.isAlive(),
                    "wins " + PvpRewards.stat(a, "duel", "win") + " (was " + winsBefore + "), deaths " + deaths + " (was " + deathsBefore + ")");
            boolean back = Matches.of(a.getUUID()) == null && !Snapshot.has(a) && !Snapshot.has(b)
                    && a.getInventory().countItem(Items.DIAMOND) >= 3 && a.getInventory().countItem(Items.IRON_SWORD) == 0
                    && b.getInventory().countItem(Items.EMERALD) >= 4 && b.gameMode.getGameModeForPlayer() == dev2ModeBefore;
            DevMpPair.result("after the duel both have their own things back and Dev has +10 Light and Shadow",
                    back && Factions.points(a, LIGHT) == Math.min(1000, pointsBefore + 10),
                    "back " + back + ", points " + Factions.points(a, LIGHT) + " (was " + pointsBefore + ")");
            b.sendSystemMessage(Component.literal("[rig] pvp duel over"));
        }));

        // ---- a team match to a score of 2, with respawns ----
        int u = t + 370;
        DevMpPair.at(u, () -> {
            Pvp.MODES.putForTest(TDM, Pvp.MODES.parse(JsonParser.parseString("{\"name\":\"Rig Deathmatch\",\"type\":\"team\",\"team_size\":2,"
                    + "\"countdown\":3,\"lives\":0,\"win\":\"score\",\"score_to_win\":2,\"respawn_seconds\":2,\"field_radius\":10,"
                    + "\"kit\":[{\"id\":\"minecraft:netherite_sword\"}]}")));
            mc.player.connection.sendCommand("party leave");   // Dev on its own; Dev2 leads its party
        });
        DevMpPair.at(u + 6, () -> DevMpPair.both(server, (a, b) -> {
            a.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 0.5, 0f, 0f);
            b.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 10.5, 180f, 0f);
            if (com.ashraf.encounter.party.Parties.book(server).partyOf(b.getUUID()) == null)
                com.ashraf.encounter.party.Parties.book(server).create(b.getUUID(), System.currentTimeMillis());
        }));
        DevMpPair.at(u + 12, () -> mc.player.connection.sendCommand("pvp challenge Dev2 " + TDM));
        DevMpPair.at(u + 18, () -> DevMpPair.both(server, (a, b) -> b.sendSystemMessage(Component.literal("[rig] pvp accept"))));
        DevMpPair.at(u + 30, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            DevMpPair.result("a team match starts: Dev alone against Dev2's party, named after the party",
                    m != null && m.teamNames[0].equals("Dev") && m.teamNames[1].contains("Dev2") && m.state().rules().score(),
                    m == null ? "no match" : m.teamNames[0] + " vs " + m.teamNames[1]);
            b.sendSystemMessage(Component.literal("[rig] pvp watch"));
        }));
        DevMpPair.at(u + 88, () -> mc.player.connection.send(new ServerboundSetCarriedItemPacket(swordSlot(mc))));
        DevMpPair.at(u + 88, () -> mc.player.getInventory().selected = swordSlot(mc));
        for (int k = 0; k < 20; k++) strike(mc, server, u + 90 + k * 13, true);
        DevMpPair.at(u + 360, () -> DevMpPair.both(server, (a, b) -> {
            DevMpPair.result("Dev2 is knocked out, watches, respawns, and the second knock-out wins at 2",
                    sawSpectator && bestScore >= 2 && PvpRewards.stat(a, "team", "win") >= 1,
                    "spectator seen " + sawSpectator + ", best score " + bestScore + ", team wins " + PvpRewards.stat(a, "team", "win"));
            DevMpPair.result("after the team match both are restored",
                    Matches.of(a.getUUID()) == null && !Snapshot.has(a) && !Snapshot.has(b) && a.getInventory().countItem(Items.NETHERITE_SWORD) == 0,
                    "");
            b.sendSystemMessage(Component.literal("[rig] pvp team over"));
            Pvp.MODES.removeForTest(TDM);
        }));
        return u + 380;
    }

    private static int swordSlot(Minecraft mc) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.is(Items.IRON_SWORD) || s.is(Items.NETHERITE_SWORD)) return i;
        }
        return mc.player.getInventory().selected;
    }

    /** One real attack: the server puts Dev beside Dev2 if needed (a respawn moved Dev2 away); next tick Dev's client aims and swings. */
    private static void strike(Minecraft mc, MinecraftServer server, int tick, boolean team) {
        DevMpPair.at(tick, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            if (m == null) return;
            if (team) bestScore = Math.max(bestScore, m.state().score(0));   // also once ended: the winning point
            if (m.ended()) return;
            if (b.isSpectator()) sawSpectator = true;
            if (!b.isSpectator() && a.distanceTo(b) > 2.5) a.teleportTo(a.serverLevel(), b.getX(), b.getY(), b.getZ() - 1.8, 0f, 0f);
        }));
        DevMpPair.at(tick + 2, () -> {
            for (Player p : mc.level.players()) {
                if (p != mc.player && !p.isSpectator()) {
                    DevMpPair.look(mc, p.getBoundingBox().getCenter());
                    break;
                }
            }
        });
        DevMpPair.at(tick + 3, () -> DevMpPair.attackCrosshair(mc));
    }

    // ---- guest ----

    static void guestAccept(Minecraft mc) {
        mc.player.connection.sendCommand("pvp accept");
    }

    /** Dev2 watches its own HUD and screen from now until told the match is over. */
    static void guestWatch(Minecraft mc) {
        for (int k = 0; k < 40; k++) {
            DevMpPair.at(DevMpPair.clock + k * 10, () -> {
                PvpNet.Hud h = PvpHud.current();
                if (h.on() && h.phase() == 0) guestSawCountdown = true;
                if (h.on() && h.phase() == 1 && h.nameA().equals("Dev")) guestSawFight = true;
                if (h.on() && h.scoreMode() && h.scoreA() >= 1) guestSawScore = true;
                if (mc.screen instanceof DeathScreen || mc.player.isDeadOrDying()) guestSawDeath = true;
            });
        }
        DevMpPair.at(DevMpPair.clock + 25, () -> DevMpPair.shot(mc, "guest_pvp_hud"));
    }

    static void guestDuelOver(Minecraft mc) {
        DevMpPair.result("guest's own client: the HUD showed the countdown and the fight, no death screen, its own things back, HUD gone",
                guestSawCountdown && guestSawFight && !guestSawDeath && !PvpHud.current().on() && mc.player.getInventory().countItem(Items.EMERALD) >= 4,
                "countdown " + guestSawCountdown + ", fight " + guestSawFight + ", death " + guestSawDeath + ", hud " + PvpHud.current().on());
    }

    static void guestTeamOver(Minecraft mc) {
        DevMpPair.result("guest's own client: the HUD showed the other side's score, still no death screen",
                guestSawScore && !guestSawDeath, "score seen " + guestSawScore + ", death " + guestSawDeath);
    }
}
