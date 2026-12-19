package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.Parties;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * DEV ONLY: two real players (tools/mp_pair.py). {@code -Dencounter.mp=host} makes a flat world and opens it to LAN on port
 * {@value #PORT} (no dedicated server, so no EULA); {@code -Dencounter.mp=guest} joins it as "Dev2". Then, with real attacks, real
 * chat commands and (0.3) the party screen: Dev opens the screen with {@code /party}, types Dev2 and clicks Invite; Dev2's screen
 * shows the invite and Dev2 clicks Accept; both screens' data is checked against the server; friendly fire off then on; a hostile
 * mob killed with Dev2 near gives party XP; the boss scales for 2 players, a kill by one shares loot, faction points and party XP;
 * leader handover; (0.5) the Hollow King in his throne hall, Dev2 on his crown while Dev fights below ({@link DevMpKing}). Results: {@code [MP] RESULT} lines in both logs (the guest checks its own screen data).
 */
final class DevMpPair {
    private DevMpPair() {}

    static final String ROLE = System.getProperty("encounter.mp", "");
    static final boolean ENABLED = !ROLE.isEmpty();
    static final int PORT = 25599;

    private record Step(int tick, Runnable action) {}

    private static final List<Step> STEPS = new ArrayList<>();
    static int clock;
    private static int next, joinedAt = -1;
    private static boolean creating, opened, planned, wasInGame;
    static volatile int groundY;
    private static final AtomicInteger ATTEMPTS = new AtomicInteger();
    /** Party XP events seen by the host's server (reason and amount). */
    private static final List<com.ashraf.encounter.core.events.PartyXpEvent> XP = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static boolean guestClickedAccept, guestJoined, toastsQuiet;
    private static int guestCloseAt = -1;

    static void register() {
        NeoForge.EVENT_BUS.addListener(DevMpPair::onTick);
        if (ROLE.equals("guest")) NeoForge.EVENT_BUS.addListener(DevMpPair::onChat);
        if (ROLE.equals("host")) NeoForge.EVENT_BUS.addListener((com.ashraf.encounter.core.events.PartyXpEvent e) -> {
            XP.add(e);
            Encounter.LOG.info("[MP] party XP +{} ({}), now {}", e.getAmount(), e.getReason(), e.getNewXp());
        });
        if (ROLE.equals("host")) DevMpKing.register();
        if (ROLE.equals("host")) NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer v && e.getSource().getEntity() instanceof ServerPlayer a && v != a) {
                ATTEMPTS.incrementAndGet();
                Encounter.LOG.info("[MP] {} attacks {} for {}", a.getName().getString(), v.getName().getString(), e.getAmount());
            }
        });
        Encounter.LOG.info("[MP] enabled as {}", ROLE);
    }

    // ---- guest ----

    private static void onChat(ClientChatReceivedEvent e) {
        String text = e.getMessage().getString();
        Minecraft mc = Minecraft.getInstance();
        if (text.contains("invites you to their party")) {
            Encounter.LOG.info("[MP] guest got the invite: {}", text);
            mc.execute(() -> mc.setScreen(new PartyScreen()));   // 0.3: accept through the screen, not the chat command
        } else if (text.startsWith("[rig] check ")) {
            mc.execute(() -> checkOwnSnapshot("guest", text.substring("[rig] check ".length())));
        } else if (text.equals("[rig] climb")) {
            mc.execute(() -> guestClimb(mc));
        } else if (text.equals("[rig] climbing?")) {
            mc.execute(() -> {
                boolean on = mc.player.getVehicle() instanceof BossEntity;
                result("guest's own client: on the boss, grip bar shown and draining", on && ClientBossTech.hudState() == 1 && ClientBossTech.stamina() < 0.99F,
                        "passenger " + on + ", bar state " + ClientBossTech.hudState() + ", stamina " + String.format("%.2f", ClientBossTech.stamina()));
                shot(mc, "guest_climbing");
            });
        } else if (text.equals("[rig] up")) {
            mc.execute(() -> DevMpKing.guestHop(mc));   // 0.5: the King's climb, one forward hop per message
        } else if (text.equals("[rig] hit crown")) {
            mc.execute(() -> DevMpKing.guestHitCrown(mc));
        } else if (text.equals("[rig] questlog")) {
            mc.execute(() -> DevMpQuest.guestLog(mc));   // 0.8: the party quest in Dev2's own quest log
        } else if (text.startsWith("[rig] herald ")) {
            int id = Integer.parseInt(text.substring("[rig] herald ".length()).trim());
            mc.execute(() -> DevMpHerald.guestTalk(mc, id));   // 0.8: Dev2 talks to the herald on its own client
        } else if (text.equals("[rig] pvp accept")) {
            mc.execute(() -> DevMpPvp.guestAccept(mc));   // 0.9: Dev2 accepts the challenge with its own command
        } else if (text.equals("[rig] pvp watch")) {
            mc.execute(() -> DevMpPvp.guestWatch(mc));
        } else if (text.equals("[rig] pvp duel over")) {
            mc.execute(() -> DevMpPvp.guestDuelOver(mc));
        } else if (text.startsWith("[rig] pvp cmd ")) {
            mc.execute(() -> mc.player.connection.sendCommand(text.substring("[rig] pvp cmd ".length())));
        } else if (text.equals("[rig] pvp queue over")) {
            mc.execute(() -> DevMpPvp.guestQueueOver(mc));
        } else if (text.equals("[rig] pvp team over")) {
            mc.execute(() -> DevMpPvp.guestTeamOver(mc));
        } else if (text.equals("[rig] let go")) {
            mc.execute(() -> {
                at(clock + 1, () -> mc.options.keyShift.setDown(true));
                at(clock + 7, () -> mc.options.keyShift.setDown(false));
            });
        }
    }

    /**
     * Compares this client's party snapshot with what the server says ({@code members=N xp=N level=N leader=Name}), so each player's
     * screen data is checked on the player's own client.
     */
    private static void checkOwnSnapshot(String who, String expected) {
        var snap = ClientParty.snapshot();
        String leader = snap.members().stream().filter(m -> m.id().equals(snap.leader())).map(com.ashraf.encounter.party.PartyPayloads.Member::name).findFirst().orElse("?");
        String mine = "members=" + snap.members().size() + " xp=" + snap.xp() + " level=" + snap.level() + " leader=" + leader;
        result(who + "'s party screen data matches the server", snap.inParty() && mine.equals(expected), "client " + mine + ", server " + expected);
    }

    /** The server's view of the host's party, in the form {@link #checkOwnSnapshot} compares. */
    private static String serverView(MinecraftServer server, ServerPlayer p) {
        var party = Parties.book(server).partyOf(p.getUUID());
        if (party == null) return "no party";
        var prog = com.ashraf.encounter.party.ProgressionRegistry.current();
        String leader = server.getPlayerList().getPlayer(party.leader()) == null ? "?" : server.getPlayerList().getPlayer(party.leader()).getName().getString();
        return "members=" + party.size() + " xp=" + party.xp() + " level=" + prog.levelFor(party.xp()) + " leader=" + leader;
    }

    /**
     * 0.4: the guest climbs with its own keys, as a player would: jump, then use twice on the way up (the client asks, the host's
     * server decides), third-person camera so the shot shows the climber.
     */
    private static void guestClimb(Minecraft mc) {
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        at(clock + 1, () -> mc.options.keyJump.setDown(true));
        at(clock + 3, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {5, 9}) at(clock + k, () -> net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey()));
    }

    /** Guest side of the screen invite: click Accept when the invite shows, then report and close. */
    private static void guestScreen(Minecraft mc) {
        if (!(mc.screen instanceof PartyScreen)) return;
        var snap = ClientParty.snapshot();
        if (!guestClickedAccept && !snap.inviter().isEmpty()) {
            guestClickedAccept = true;
            shot(mc, "guest_invite");
            DevPartyLab.click(mc, "Accept");
        }
        if (guestClickedAccept && !guestJoined && snap.inParty()) {
            guestJoined = true;
            result("guest accepted the invite through the party screen", snap.members().size() == 2,
                    "members " + snap.members().stream().map(com.ashraf.encounter.party.PartyPayloads.Member::name).toList());
            shot(mc, "guest_party");
            guestCloseAt = clock + 10;
        }
        if (guestCloseAt > 0 && clock >= guestCloseAt) {
            guestCloseAt = -1;
            mc.screen.onClose();
        }
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
            mc.options.onboardAccessibility = false;
            mc.setScreen(new TitleScreen());
            return;
        }
        clock++;
        if (!toastsQuiet && mc.level != null && mc.player != null) {
            toastsQuiet = true;
            DevPartyLab.quietToasts(mc);
        }
        if (ROLE.equals("guest")) {
            if (mc.level != null) wasInGame = true;
            guestScreen(mc);
            while (next < STEPS.size() && STEPS.get(next).tick <= clock) STEPS.get(next++).action.run();   // the guest's own key steps (0.4)
            if ((wasInGame && mc.level == null && (mc.screen instanceof DisconnectedScreen || mc.screen instanceof TitleScreen)) || clock > 20 * 600) {
                Encounter.LOG.info("[MP] guest done, quitting");
                mc.stop();
            }
            return;
        }
        // host
        if (mc.level == null && mc.screen instanceof TitleScreen && !creating) {
            creating = true;
            String name = "EncounterMp_" + (System.currentTimeMillis() / 1000);
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);   // C256: no slimes from the first seconds (one killed Dev once)
            LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4242L, false, false),
                    reg -> reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || server == null) return;
        mc.options.pauseOnLostFocus = false;
        if (!opened && clock > 200) {
            opened = true;
            server.setUsesAuthentication(false);   // offline dev accounts
            boolean ok = server.publishServer(GameType.SURVIVAL, true, PORT);
            Encounter.LOG.info("[MP] lan open on {}: {}", PORT, ok);
            server.execute(() -> {
                ServerLevel level = server.overworld();
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                level.setDayTime(6000);
                groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                for (Entity e : level.getAllEntities()) if (e instanceof net.minecraft.world.entity.monster.Slime) e.discard();
            });
        }
        if (opened && joinedAt < 0 && server.getPlayerCount() >= 2) {
            joinedAt = clock;
            Encounter.LOG.info("[MP] both players are in");
        }
        if (joinedAt >= 0 && !planned) {
            planned = true;
            plan(mc, server, joinedAt + 60);
        }
        if (opened && joinedAt < 0 && clock > 20 * 400) {
            Encounter.LOG.info("[MP] RESULT guest never joined FAIL");
            mc.stop();
        }
        while (next < STEPS.size() && STEPS.get(next).tick <= clock) STEPS.get(next++).action.run();
    }

    // ---- host scenario ----

    private static void plan(Minecraft mc, MinecraftServer server, int t) {
        ResourceLocation faction = Encounter.id("light_and_shadow");
        at(t, () -> both(server, (a, b) -> {
            ServerLevel level = a.serverLevel();
            for (ServerPlayer p : List.of(a, b)) {
                p.setGameMode(GameType.SURVIVAL);
                p.removeAllEffects();
                p.setHealth(p.getMaxHealth());
                Factions.set(p, faction, 0);
            }
            a.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
            b.teleportTo(level, 0.5, groundY, 2.5, 180f, 0f);
            Encounter.LOG.info("[MP] stage set: {} and {}", a.getName().getString(), b.getName().getString());
        }));
        at(t + 5, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        at(t + 15, () -> mc.player.connection.sendCommand("party"));   // 0.3: the screen, opened by the command
        at(t + 30, () -> DevPartyLab.type(mc, "Dev2"));
        at(t + 32, () -> DevPartyLab.click(mc, "Invite"));
        at(t + 70, () -> both(server, (a, b) -> {
            var book = Parties.book(server);
            boolean same = book.sameParty(a.getUUID(), b.getUUID());
            result("invite (host's screen) and accept (guest's screen) between two real players", same,
                    "party size " + (book.partyOf(a.getUUID()) == null ? 0 : book.partyOf(a.getUUID()).size()));
        }));
        at(t + 71, () -> {
            var snap = ClientParty.snapshot();
            var names = snap.members().stream().map(com.ashraf.encounter.party.PartyPayloads.Member::name).toList();
            result("host's party screen shows both players", snap.inParty() && names.contains("Dev") && names.contains("Dev2") && PartyScreen.isOpen(), "members " + names);
            shot(mc, "host_party");
        });
        at(t + 74, () -> { if (mc.screen != null) mc.screen.onClose(); });
        // friendly fire off: the attack arrives but is blocked
        at(t + 80, () -> { ATTEMPTS.set(0); aimAtOtherPlayer(mc); });
        at(t + 85, () -> attackCrosshair(mc));
        at(t + 100, () -> both(server, (a, b) -> result("friendly fire OFF blocks a party member's hit",
                ATTEMPTS.get() > 0 && b.getHealth() == b.getMaxHealth(), "attempts " + ATTEMPTS.get() + ", Dev2 health " + b.getHealth())));
        at(t + 105, () -> mc.player.connection.sendCommand("party ff on"));
        at(t + 120, () -> { ATTEMPTS.set(0); aimAtOtherPlayer(mc); });
        at(t + 125, () -> attackCrosshair(mc));
        at(t + 140, () -> both(server, (a, b) -> {
            result("friendly fire ON lets the hit through", ATTEMPTS.get() > 0 && b.getHealth() < b.getMaxHealth(), "attempts " + ATTEMPTS.get() + ", Dev2 health " + b.getHealth());
            b.setHealth(b.getMaxHealth());
        }));
        // a hostile mob killed with the party member near: party XP (0.3, D14). A husk: it does not burn in daylight.
        at(t + 145, () -> both(server, (a, b) -> {
            XP.clear();
            a.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));   // bare hands do 1, the husk's armour leaves it alive
            a.getInventory().selected = 0;
            var husk = net.minecraft.world.entity.EntityType.HUSK.create(a.serverLevel());
            husk.moveTo(-1.0, groundY, 1.8, 0f, 0f);
            husk.setNoAi(true);
            husk.setHealth(1);
            a.serverLevel().addFreshEntity(husk);
        }));
        at(t + 155, () -> aimAt(mc, net.minecraft.world.entity.monster.Husk.class));
        at(t + 160, () -> attackCrosshair(mc));
        at(t + 175, () -> both(server, (a, b) -> {
            long kill = XP.stream().filter(e -> e.getReason().equals("kill")).mapToLong(com.ashraf.encounter.core.events.PartyXpEvent::getAmount).sum();
            long want = com.ashraf.encounter.party.ProgressionRegistry.current().xp().kill();
            result("party XP from a hostile mob killed with the party member near", kill == want, "kill XP " + kill + ", expected " + want);
            b.sendSystemMessage(net.minecraft.network.chat.Component.literal("[rig] check " + serverView(server, a)));
        }));
        // boss: scaled for 2, killed by Dev, Dev2 shares loot and points
        at(t + 190, () -> both(server, (a, b) -> {
            ServerLevel level = a.serverLevel();
            for (ServerPlayer p : List.of(a, b)) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
            a.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(Items.DIAMOND_SWORD));
            a.getInventory().selected = 0;
            b.teleportTo(level, 4.5, groundY, 0.5, 0f, 0f);
            BossEntity boss = EncounterEntities.BOSS.get().create(level);
            boss.moveTo(0.5, groundY, 2.6, 180f, 0);
            boss.setDefinition(Encounter.id("test_warden"));
            boss.setHome(boss.blockPosition());
            boss.setNoAi(true);
            boss.setYBodyRot(180f);
            boss.setYHeadRot(180f);
            level.addFreshEntity(boss);
            boss.fight().engage();
            result("boss scales for 2 real players", boss.fight().scaledPlayers() == 2 && boss.getMaxHealth() == 450,
                    "players " + boss.fight().scaledPlayers() + ", max health " + boss.getMaxHealth() + " (300 x 1.5)");
            boss.setHealth(1);
        }));
        at(t + 220, () -> aimAtBossPart(mc, 1, 0.65));
        at(t + 225, () -> attackCrosshair(mc));
        at(t + 250, () -> both(server, (a, b) -> {
            int diamonds = b.getInventory().countItem(Items.DIAMOND);
            int pb = Factions.points(b, faction), pa = Factions.points(a, faction);
            result("party member who never hit the boss shares the kill", diamonds >= 2 && pb == 100 && pa == 100,
                    "Dev2 diamonds " + diamonds + ", Dev2 points " + pb + ", Dev points " + pa);
        }));
        at(t + 251, () -> both(server, (a, b) -> {
            long boss = XP.stream().filter(e -> e.getReason().equals("boss")).mapToLong(com.ashraf.encounter.core.events.PartyXpEvent::getAmount).sum();
            var rules = com.ashraf.encounter.party.ProgressionRegistry.current().xp();
            long want = com.ashraf.encounter.party.PartyXp.bossXp(rules, 2, 300);
            result("party XP from the boss both players took part in", boss == want, "boss XP " + boss + ", expected " + want + " (base " + rules.bossBase() + " + per health x 300)");
            String view = serverView(server, a);
            b.sendSystemMessage(net.minecraft.network.chat.Component.literal("[rig] check " + view));
            Minecraft.getInstance().execute(() -> checkOwnSnapshot("host", view));
        }));
        at(t + 252, () -> shot(mc, "host_after_boss"));
        at(t + 260, () -> mc.player.connection.sendCommand("party leave"));
        at(t + 280, () -> both(server, (a, b) -> {
            var book = Parties.book(server);
            var p = book.partyOf(b.getUUID());
            result("the leader leaves and the other player leads", book.partyOf(a.getUUID()) == null && p != null && p.leader().equals(b.getUUID()), "");
        }));
        climbWhileTheOtherFights(mc, server, t + 290);
        int end = DevMpKing.fight(mc, server, t + 385);   // 0.5: the Hollow King, one on his crown, one on the ground
        end = DevMpQuest.run(mc, server, end);   // 0.8: a party quest at a real board, in both players' logs, done by both
        end = DevMpHerald.run(mc, server, end);   // 0.8: both players talk to the Hollow Herald; the party's state is shared
        end = DevMpPvp.run(mc, server, end);   // 0.9: a kit duel and a team match with respawns, real challenges and real hits
        at(end, () -> {
            Encounter.LOG.info("[MP] done, quitting");
            mc.stop();
        });
    }

    /**
     * 0.4 (D44): Dev2 climbs the knight's back with its own keys while Dev fights it from the ground. Checked: the host's server has
     * Dev2 on a grip; the host's client draws Dev2 at that grip; the boss keeps Dev as its target (not its climber) and Dev's hits land
     * while Dev2 holds on; Dev2's own client shows the grip bar; sneak on Dev2's client lets go.
     */
    private static void climbWhileTheOtherFights(Minecraft mc, MinecraftServer server, int t) {
        ResourceLocation knight = Encounter.id("test_knight");
        at(t, () -> both(server, (a, b) -> {
            ServerLevel level = a.serverLevel();
            BossEntity boss = EncounterEntities.BOSS.get().create(level);
            boss.moveTo(0.5, groundY, 8.5, 180f, 0);
            boss.setDefinition(knight, DevBossTechLab.calm(com.ashraf.encounter.boss.BossRegistry.get(knight).orElseThrow()));
            boss.setHome(boss.blockPosition());
            boss.setYBodyRot(180f);
            boss.setYHeadRot(180f);
            level.addFreshEntity(boss);
            boss.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
            a.teleportTo(level, 0.5, groundY, 5.6, 0f, 0f);   // within reach of the torso
        }));
        at(t + 5, () -> both(server, (a, b) -> {   // grips have world positions once the boss has ticked
            ServerLevel level = a.serverLevel();
            BossEntity boss = knight(level);
            Vec3 g = boss == null ? null : boss.climb().gripWorld(0);
            if (g == null) {
                result("the knight has its grips posed", false, "");
                return;
            }
            Vec3 out = new Vec3(g.x - boss.getX(), 0, g.z - boss.getZ()).normalize();
            Vec3 at = new Vec3(g.x, groundY, g.z).add(out.scale(0.7));
            b.teleportTo(level, at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(out.x, -out.z)), -20f);
            Encounter.LOG.info("[MP] knight up; Dev2 under its back grip");
        }));
        at(t + 15, () -> both(server, (a, b) -> b.sendSystemMessage(net.minecraft.network.chat.Component.literal("[rig] climb"))));
        at(t + 35, () -> both(server, (a, b) -> {
            BossEntity boss = knight(a.serverLevel());
            int grip = boss == null ? -1 : boss.climb().gripOf(b);
            result("Dev2 climbs the boss with its own jump + use", boss != null && b.getVehicle() == boss && grip >= 0, "grip " + grip);
        }));
        at(t + 37, () -> {
            Player dev2 = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElse(null);
            BossEntity boss = mc.level.getEntitiesOfClass(BossEntity.class, mc.player.getBoundingBox().inflate(30)).stream().findFirst().orElse(null);
            double gap = 99;
            if (dev2 != null && boss != null) {
                for (int i = 0; i < boss.climb().gripCount(); i++) {
                    Vec3 hang = boss.climb().hangPosition(i, 1.5);
                    if (hang != null) gap = Math.min(gap, hang.distanceTo(dev2.position()));
                }
            }
            result("Dev's client draws Dev2 hanging at a grip", dev2 != null && dev2.getVehicle() == boss && gap < 0.6, "distance to the nearest hang spot " + String.format("%.2f", gap));
            aimAtBossPart(mc, 2, 0);   // the torso, facing Dev
        });
        at(t + 40, () -> shot(mc, "host_sees_climber"));
        at(t + 42, () -> both(server, (a, b) -> {
            BossEntity boss = knight(a.serverLevel());
            if (boss != null) startHp = boss.getHealth();
        }));
        at(t + 43, () -> aimAtBossPart(mc, 2, 0));   // again: the boss sways in its idle
        at(t + 44, () -> attackCrosshair(mc));
        at(t + 54, () -> both(server, (a, b) -> {
            BossEntity boss = knight(a.serverLevel());
            boolean hit = boss != null && boss.getHealth() < startHp;
            result("Dev's hits land while Dev2 holds on, and the boss targets Dev, not its climber",
                    hit && b.getVehicle() == boss && boss.getTarget() == a, "health " + (boss == null ? "?" : boss.getHealth()) + " from " + startHp
                            + ", Dev2 riding " + (boss != null && b.getVehicle() == boss) + ", target " + (boss == null || boss.getTarget() == null ? "none" : boss.getTarget().getName().getString()));
            b.sendSystemMessage(net.minecraft.network.chat.Component.literal("[rig] climbing?"));
        }));
        at(t + 64, () -> both(server, (a, b) -> b.sendSystemMessage(net.minecraft.network.chat.Component.literal("[rig] let go"))));
        at(t + 84, () -> both(server, (a, b) -> {
            result("sneak on Dev2's client lets go", b.getVehicle() == null, "vehicle " + b.getVehicle());
            BossEntity boss = knight(a.serverLevel());
            if (boss != null) boss.discard();
        }));
    }

    private static volatile float startHp;

    private static BossEntity knight(ServerLevel level) {
        for (Entity e : level.getAllEntities()) if (e instanceof BossEntity b && b.isAlive() && "encounter:test_knight".equals(b.definitionId())) return b;
        return null;
    }

    static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[MP] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }

    interface Pair { void run(ServerPlayer host, ServerPlayer guest); }

    static void both(MinecraftServer server, Pair action) {
        server.execute(() -> {
            ServerPlayer a = server.getPlayerList().getPlayerByName("Dev");
            ServerPlayer b = server.getPlayerList().getPlayerByName("Dev2");
            if (a == null || b == null) {
                Encounter.LOG.info("[MP] RESULT a player is missing FAIL (Dev {}, Dev2 {})", a != null, b != null);
                return;
            }
            action.run(a, b);
        });
    }

    private static void aimAt(Minecraft mc, Class<? extends Entity> type) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (type.isInstance(e)) {
                look(mc, e.getBoundingBox().getCenter());
                return;
            }
        }
        Encounter.LOG.info("[MP] no {} to aim at", type.getSimpleName());
    }

    private static void aimAtOtherPlayer(Minecraft mc) {
        for (Player p : mc.level.players()) {
            if (p != mc.player) {
                look(mc, p.getBoundingBox().getCenter());
                return;
            }
        }
    }

    private static void aimAtBossPart(Minecraft mc, int slot, double up) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof BossEntity b && b.getParts()[slot] instanceof com.ashraf.encounter.boss.BossPart part && part.isActive()) {
                look(mc, part.getBoundingBox().getCenter().add(0, up, 0));
                return;
            }
        }
    }

    static void look(Minecraft mc, Vec3 target) {
        Vec3 d = target.subtract(mc.player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    static void attackCrosshair(Minecraft mc) {
        Entity picked = mc.crosshairPickEntity;
        Encounter.LOG.info("[MP] host crosshair on {}", picked == null ? "nothing" : picked.getName().getString());
        if (picked != null) {
            mc.gameMode.attack(mc.player, picked);
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    static void shot(Minecraft mc, String name) {
        String file = "encounter_mp_" + name + ".png";
        Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), msg -> Encounter.LOG.info("[MP] shot {}", file));
    }

    static void at(int tick, Runnable action) {
        int i = next;
        while (i < STEPS.size() && STEPS.get(i).tick <= tick) i++;
        STEPS.add(i, new Step(tick, action));
    }
}
