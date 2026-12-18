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
 * {@value #PORT} (no dedicated server, so no EULA); {@code -Dencounter.mp=guest} joins it as "Dev2". Then, with real chat commands
 * and real attacks: invite and accept, friendly fire off then on, the boss scales for 2 players, a kill by one shares loot and
 * faction points with the party member, leader handover. Results: {@code [MP] RESULT} lines in the host's log.
 */
final class DevMpPair {
    private DevMpPair() {}

    static final String ROLE = System.getProperty("encounter.mp", "");
    static final boolean ENABLED = !ROLE.isEmpty();
    static final int PORT = 25599;

    private record Step(int tick, Runnable action) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static int clock, next, joinedAt = -1;
    private static boolean creating, opened, planned, wasInGame;
    private static volatile int groundY;
    private static final AtomicInteger ATTEMPTS = new AtomicInteger();

    static void register() {
        NeoForge.EVENT_BUS.addListener(DevMpPair::onTick);
        if (ROLE.equals("guest")) NeoForge.EVENT_BUS.addListener(DevMpPair::onChat);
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
        if (text.contains("invites you to their party")) {
            Encounter.LOG.info("[MP] guest got the invite: {}", text);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                shot(mc, "guest_invite");
                if (mc.player != null) mc.player.connection.sendCommand("party accept");
            });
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
        if (ROLE.equals("guest")) {
            if (mc.level != null) wasInGame = true;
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
            LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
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
        at(t + 20, () -> mc.player.connection.sendCommand("party invite Dev2"));
        at(t + 70, () -> both(server, (a, b) -> {
            var book = Parties.book(server);
            boolean same = book.sameParty(a.getUUID(), b.getUUID());
            result("invite and accept between two real players", same, "party size " + (book.partyOf(a.getUUID()) == null ? 0 : book.partyOf(a.getUUID()).size()));
        }));
        at(t + 72, () -> shot(mc, "host_party"));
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
        // boss: scaled for 2, killed by Dev, Dev2 shares loot and points
        at(t + 150, () -> both(server, (a, b) -> {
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
        at(t + 180, () -> aimAtBossPart(mc, 1, 0.65));
        at(t + 185, () -> attackCrosshair(mc));
        at(t + 210, () -> both(server, (a, b) -> {
            int diamonds = b.getInventory().countItem(Items.DIAMOND);
            int pb = Factions.points(b, faction), pa = Factions.points(a, faction);
            result("party member who never hit the boss shares the kill", diamonds >= 2 && pb == 100 && pa == 100,
                    "Dev2 diamonds " + diamonds + ", Dev2 points " + pb + ", Dev points " + pa);
        }));
        at(t + 212, () -> shot(mc, "host_after_boss"));
        at(t + 220, () -> mc.player.connection.sendCommand("party leave"));
        at(t + 240, () -> both(server, (a, b) -> {
            var book = Parties.book(server);
            var p = book.partyOf(b.getUUID());
            result("the leader leaves and the other player leads", book.partyOf(a.getUUID()) == null && p != null && p.leader().equals(b.getUUID()), "");
        }));
        at(t + 260, () -> {
            Encounter.LOG.info("[MP] done, quitting");
            mc.stop();
        });
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[MP] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }

    private interface Pair { void run(ServerPlayer host, ServerPlayer guest); }

    private static void both(MinecraftServer server, Pair action) {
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

    private static void look(Minecraft mc, Vec3 target) {
        Vec3 d = target.subtract(mc.player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    private static void attackCrosshair(Minecraft mc) {
        Entity picked = mc.crosshairPickEntity;
        Encounter.LOG.info("[MP] host crosshair on {}", picked == null ? "nothing" : picked.getName().getString());
        if (picked != null) {
            mc.gameMode.attack(mc.player, picked);
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    private static void shot(Minecraft mc, String name) {
        String file = "encounter_mp_" + name + ".png";
        Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), msg -> Encounter.LOG.info("[MP] shot {}", file));
    }

    private static void at(int tick, Runnable action) {
        int i = next;
        while (i < STEPS.size() && STEPS.get(i).tick <= tick) i++;
        STEPS.add(i, new Step(tick, action));
    }
}
