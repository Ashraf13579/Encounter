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
        int v = brawl(mc, server, u + 380);
        return queueInABox(mc, server, v);
    }

    static final ResourceLocation BRAWL = Encounter.id("rig_brawl"), QDUEL = Encounter.id("rig_qduel"), BOX = Encounter.id("rig_box");
    private static volatile int bossDeathX, bossDeathY, bossDeathZ;
    private static volatile int duelWinsBefore, brawlDraws;
    private static volatile int scaleBefore = 2, winW = 960, winH = 540;
    static final ResourceLocation RIG_QUEST = Encounter.id("rig_pvp_quest");

    /**
     * Boss-assisted (D157) with real players: Dev alone against Dev2's party, the Ash Warg in the middle. The host's screen goes to GUI
     * scale 4 with the boss bar, the quest tracker and the fight panel all showing; none may overlap (C255). Dev lands the warg's
     * last hit with real attacks: Dev's team gets the boon, Dev2's does not, and the warg leaves nothing behind.
     */
    private static int brawl(Minecraft mc, MinecraftServer server, int v) {
        DevMpPair.at(v, () -> DevMpPair.both(server, (a, b) -> {
            Pvp.MODES.putForTest(BRAWL, Pvp.MODES.parse(JsonParser.parseString("{\"name\":\"Rig Brawl\",\"type\":\"boss_assisted\","
                    + "\"team_size\":2,\"countdown\":3,\"lives\":3,\"respawn_seconds\":2,\"time_limit\":120,\"field_radius\":14,"
                    + "\"kit\":[{\"id\":\"minecraft:netherite_sword\"}],\"boss\":{\"id\":\"encounter:ash_warg\",\"boon_by\":\"last_hit\","
                    + "\"boon\":[{\"effect\":\"minecraft:strength\",\"seconds\":60}]}}")));
            a.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 0.5, 0f, 0f);
            b.teleportTo(a.serverLevel(), 40.5, DevMpPair.groundY, 10.5, 180f, 0f);
            // a personal quest, so Dev's quest tracker shows (Dev left the party with the King's quests in the team step)
            com.ashraf.encounter.quest.QuestRegistry.putForTest(RIG_QUEST, com.ashraf.encounter.quest.QuestDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                    JsonParser.parseString("{\"title\":\"Prove yourself in the arena\",\"stages\":[{\"objectives\":[{\"type\":\"talk\","
                            + "\"npc\":\"encounter:test_npc\",\"node\":\"lore\"}]}]}")).getOrThrow(IllegalStateException::new));
            String why = com.ashraf.encounter.quest.Quests.accept(a, RIG_QUEST, false);
            if (why != null) Encounter.LOG.info("[MP] rig quest not accepted: {}", why);
        }));
        DevMpPair.at(v + 6, () -> mc.player.connection.sendCommand("pvp challenge Dev2 " + BRAWL));
        DevMpPair.at(v + 12, () -> DevMpPair.both(server, (a, b) -> b.sendSystemMessage(Component.literal("[rig] pvp accept"))));
        DevMpPair.at(v + 100, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            var boss = m == null ? null : m.boss();
            DevMpPair.result("a boss brawl starts from a challenge: Dev against Dev2's party, the Ash Warg in the middle, a match boss",
                    m != null && boss != null && boss.matchBoss() && "encounter:ash_warg".equals(boss.definitionId()) && m == Matches.of(b.getUUID()),
                    m == null ? "no match" : "boss " + (boss == null ? "none" : boss.definitionId()));
        }));
        // GUI scale 4 is only allowed on a window of at least 1280x960 (320x240 GUI units, the narrowest Minecraft has): the worst case
        DevMpPair.at(v + 100, () -> {
            winW = mc.getWindow().getWidth();
            winH = mc.getWindow().getHeight();
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 960);
        });
        DevMpPair.at(v + 104, () -> {
            scaleBefore = mc.options.guiScale().get();
            mc.options.guiScale().set(4);
            mc.resizeDisplay();
        });
        DevMpPair.at(v + 112, () -> {
            HudLayout.Rect boss = HudLayout.lastBoss, tracker = HudLayout.lastTracker, panel = HudLayout.lastPanel;
            boolean all = boss != null && tracker != null && panel != null;
            boolean apart = all && !boss.intersects(tracker) && !boss.intersects(panel) && !tracker.intersects(panel);
            boolean onScreen = panel != null && panel.bottom() <= mc.getWindow().getGuiScaledHeight();
            DevMpPair.result("GUI scale 4: the boss bar, the quest tracker and the fight panel all show and none overlaps",
                    all && apart && onScreen && mc.getWindow().getGuiScale() == 4,
                    "scale " + mc.getWindow().getGuiScale() + ", gui " + mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight()
                            + ", boss " + boss + ", tracker " + tracker + ", panel " + panel);
            DevMpPair.shot(mc, "host_pvp_brawl_scale4");
        });
        DevMpPair.at(v + 118, () -> {
            mc.options.guiScale().set(scaleBefore);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), winW, winH);
            mc.resizeDisplay();
        });
        // the warg is worn down on the server; Dev's real hits finish it
        DevMpPair.at(v + 120, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            if (m != null && m.boss() != null) m.boss().setNoAi(true);   // held still, so the rig's aim is sure; the boon path is what is tested
        }));
        DevMpPair.at(v + 120, () -> mc.player.connection.send(new ServerboundSetCarriedItemPacket(swordSlot(mc))));
        DevMpPair.at(v + 120, () -> mc.player.getInventory().selected = swordSlot(mc));
        for (int k = 0; k < 10; k++) strikeBoss(mc, server, v + 122 + k * 13);
        DevMpPair.at(v + 265, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            var box = new net.minecraft.world.phys.AABB(bossDeathX, bossDeathY, bossDeathZ, bossDeathX + 1, bossDeathY + 1, bossDeathZ + 1).inflate(10);
            int drops = a.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).size()
                    + a.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, box).size();
            boolean dead = m != null && m.boss() == null;
            DevMpPair.result("Dev lands the warg's last hit with real attacks: Dev's team gets the boon, Dev2's does not, nothing dropped",
                    dead && a.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && !b.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && drops == 0,
                    "boss dead " + dead + ", Dev strength " + a.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) + ", Dev2 strength "
                            + b.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) + ", drops " + drops);
            brawlDraws = PvpRewards.stat(a, "boss_assisted", "draw") + PvpRewards.stat(b, "boss_assisted", "draw");
            if (m != null) Matches.stop(m.id());
        }));
        DevMpPair.at(v + 275, () -> DevMpPair.both(server, (a, b) -> {
            int draws = PvpRewards.stat(a, "boss_assisted", "draw") + PvpRewards.stat(b, "boss_assisted", "draw");
            DevMpPair.result("an operator stop ends the brawl, counts for nothing (no draw) and gives both their own things back",
                    Matches.of(a.getUUID()) == null && !Snapshot.has(a) && !Snapshot.has(b) && a.getInventory().countItem(Items.NETHERITE_SWORD) == 0
                            && !a.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST) && draws == brawlDraws, "draws " + draws + " (was " + brawlDraws + ")");
            Pvp.MODES.removeForTest(BRAWL);
            com.ashraf.encounter.quest.Quests.abandon(a, RIG_QUEST);
        }));
        return v + 285;
    }

    /** One real attack on the match boss: the server stands Dev in front of it; Dev's client aims at its middle and swings. */
    private static void strikeBoss(Minecraft mc, MinecraftServer server, int tick) {
        DevMpPair.at(tick, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            var boss = m == null ? null : m.boss();
            if (boss == null) return;
            bossDeathX = boss.getBlockX();
            bossDeathY = boss.getBlockY();
            bossDeathZ = boss.getBlockZ();
            if (a.isSpectator()) return;
            if (boss.getHealth() > 4f) boss.setHealth(4f);   // worn down at the first strike, so only Dev's hit can finish it
            double reach = boss.getBbWidth() / 2 + 1.5;
            a.teleportTo(a.serverLevel(), boss.getX(), boss.getY(), boss.getZ() - reach, 0f, 0f);
        }));
        DevMpPair.at(tick + 2, () -> {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof com.ashraf.encounter.boss.BossEntity bo && bo.isAlive()) {
                    DevMpPair.look(mc, bo.getBoundingBox().getCenter());
                    break;
                }
            }
        });
        DevMpPair.at(tick + 3, () -> DevMpPair.attackCrosshair(mc));
    }

    /**
     * A real {@code /pvp queue} into a box arena (D151, D155): both players queue for a duel only the box hosts; the queue pairs them
     * there. Dev, put outside the box, is put back. Dev wins with real hits; both are restored.
     */
    private static int queueInABox(Minecraft mc, MinecraftServer server, int w) {
        DevMpPair.at(w, () -> DevMpPair.both(server, (a, b) -> {
            int g = DevMpPair.groundY;
            Pvp.MODES.putForTest(QDUEL, Pvp.MODES.parse(JsonParser.parseString("{\"name\":\"Box Duel\",\"type\":\"duel\",\"countdown\":2,"
                    + "\"time_limit\":60,\"kit\":[{\"id\":\"minecraft:stone_sword\"}]}")));
            Pvp.ARENAS.putForTest(BOX, Pvp.ARENAS.parse(JsonParser.parseString("{\"name\":\"Rig Box\",\"shape\":{\"type\":\"box\",\"min\":[72,"
                    + (g - 1) + ",-8],\"max\":[88," + (g + 12) + ",8]},\"spawns\":[{\"team\":0,\"pos\":[80," + g + ",-5]},{\"team\":1,\"pos\":[80,"
                    + g + ",5]}],\"modes\":[\"" + QDUEL + "\"]}")));
            a.teleportTo(a.serverLevel(), 40.5, g, 0.5, 0f, 0f);
            b.teleportTo(a.serverLevel(), 40.5, g, 10.5, 180f, 0f);
            duelWinsBefore = PvpRewards.stat(a, "duel", "win");
            b.sendSystemMessage(Component.literal("[rig] pvp watch"));
        }));
        DevMpPair.at(w + 6, () -> mc.player.connection.sendCommand("pvp queue " + QDUEL));
        DevMpPair.at(w + 8, () -> DevMpPair.both(server, (a, b) -> b.sendSystemMessage(Component.literal("[rig] pvp cmd pvp queue " + QDUEL))));
        DevMpPair.at(w + 45, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            boolean box = m != null && BOX.equals(m.arenaId()) && !m.bounds().dome();
            DevMpPair.result("/pvp queue pairs the two players into the free box arena that hosts the mode",
                    box && m == Matches.of(b.getUUID()) && m.bounds().contains(a.getX(), a.getY(), a.getZ(), 0) && m.bounds().contains(b.getX(), b.getY(), b.getZ(), 0),
                    m == null ? "no match" : "arena " + m.arenaId() + ", at " + a.blockPosition().toShortString());
            if (m != null) a.teleportTo(a.serverLevel(), 95.5, DevMpPair.groundY, 0.5, 90f, 0f);   // out of the box
        }));
        DevMpPair.at(w + 55, () -> DevMpPair.both(server, (a, b) -> {
            Match m = Matches.of(a.getUUID());
            DevMpPair.result("a player who leaves the box is put back inside", m != null && m.bounds().contains(a.getX(), a.getY(), a.getZ(), 0),
                    "at " + a.blockPosition().toShortString());
        }));
        DevMpPair.at(w + 57, () -> {   // look at the box's north edge, 3 blocks away, to see its particle line
            mc.player.setYRot(180f);
            mc.player.setXRot(35f);
        });
        DevMpPair.at(w + 62, () -> DevMpPair.shot(mc, "host_pvp_box"));
        DevMpPair.at(w + 64, () -> mc.player.connection.send(new ServerboundSetCarriedItemPacket(swordSlot(mc))));
        DevMpPair.at(w + 64, () -> mc.player.getInventory().selected = swordSlot(mc));
        for (int k = 0; k < 14; k++) strike(mc, server, w + 66 + k * 13, false);
        DevMpPair.at(w + 300, () -> DevMpPair.both(server, (a, b) -> {
            DevMpPair.result("Dev wins the queued box duel with real hits; both get their own things back",
                    PvpRewards.stat(a, "duel", "win") == duelWinsBefore + 1 && Matches.of(a.getUUID()) == null && !Snapshot.has(a) && !Snapshot.has(b)
                            && a.getInventory().countItem(Items.STONE_SWORD) == 0,
                    "wins " + PvpRewards.stat(a, "duel", "win") + " (was " + duelWinsBefore + ")");
            b.sendSystemMessage(Component.literal("[rig] pvp queue over"));
            Pvp.ARENAS.removeForTest(BOX);
            Pvp.MODES.removeForTest(QDUEL);
        }));
        return w + 320;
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
        guestSawCountdown = guestSawFight = guestSawDeath = false;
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

    static void guestQueueOver(Minecraft mc) {
        DevMpPair.result("guest's own client: the queued box duel's HUD showed the countdown and the fight, no death screen, HUD gone",
                guestSawCountdown && guestSawFight && !guestSawDeath && !PvpHud.current().on(),
                "countdown " + guestSawCountdown + ", fight " + guestSawFight + ", death " + guestSawDeath);
    }

    static void guestTeamOver(Minecraft mc) {
        DevMpPair.result("guest's own client: the HUD showed the other side's score, still no death screen",
                guestSawScore && !guestSawDeath, "score seen " + guestSawScore + ", death " + guestSawDeath);
    }
}
