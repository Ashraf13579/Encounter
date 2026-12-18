package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.Allies;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * DEV ONLY. Active with {@code -Dencounter.shots=true} (see tools/shots.init.gradle). It creates a flat world and then, depending on
 * {@code -Dencounter.scenes} ({@code all}, {@code bosses} or {@code abilities}):
 * <ul>
 * <li>bosses: spawns the sample bosses, pushes the warden through its phases and saves screenshots with hitboxes shown;</li>
 * <li>abilities: the ability lab. It forces each of the 13 abilities on a lab boss, one at a time, photographs the warning, the hit
 * and the aftermath from the side, and checks the effect itself ({@code [Abilities] RESULT <type> PASS|FAIL ...}).</li>
 * </ul>
 * Screenshots go to {@code screenshots/encounter_*.png}; {@code [Shots]} and {@code [Abilities]} lines log what server and client see. Then it quits.
 */
final class DevShots {
    private DevShots() {}

    static final boolean ENABLED = Boolean.getBoolean("encounter.shots");
    private static final String SCENES = System.getProperty("encounter.scenes", "all");
    private static final int WARMUP = 100;

    private record Step(int tick, Runnable action) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static int clock = -1, next;
    private static boolean planned, creating;
    private static volatile int groundY = 0;
    private static Marker camera;

    static void register() {
        NeoForge.EVENT_BUS.addListener(DevShots::onTick);
        NeoForge.EVENT_BUS.addListener(DevShots::onDamage);
        Encounter.LOG.info("[Shots] enabled, scenes={}", SCENES);
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
            mc.options.onboardAccessibility = false;   // first run of a fresh game folder: skip it
            mc.setScreen(new TitleScreen());
            return;
        }
        if (mc.level == null && mc.screen instanceof TitleScreen && !creating) {
            creating = true;
            createWorld(mc);
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        if (clock < 0) {
            if (mc.screen != null) return;
            mc.options.pauseOnLostFocus = false;
            clock = 0;
        }
        clock++;
        if (!planned && clock >= WARMUP) plan(mc);
        while (next < STEPS.size() && STEPS.get(next).tick <= clock) STEPS.get(next++).action.run();
    }

    private static void createWorld(Minecraft mc) {
        String name = "EncounterShots_" + (System.currentTimeMillis() / 1000);
        Encounter.LOG.info("[Shots] creating flat world {}", name);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                reg -> reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
    }

    private static void plan(Minecraft mc) {
        planned = true;
        int t = clock;
        at(t, () -> server(mc, (level, p) -> {
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
            level.setDayTime(6000);
            groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.setGameMode(GameType.SURVIVAL);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));   // takes no damage but can still be targeted
            p.teleportTo(level, 0.5, groundY, 0.5, 0f, 12f);
            clearWorld(level);
            Encounter.LOG.info("[Shots] player at ground y {}", groundY);
        }));
        at(t + 2, () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(true);
        });
        t += 10;
        if (SCENES.equals("all") || SCENES.equals("bosses")) t = bossScenes(mc, t);
        if (SCENES.equals("all") || SCENES.equals("abilities")) t = abilityLab(mc, t);
        at(t + 10, () -> {
            Encounter.LOG.info("[Shots] done, quitting");
            mc.stop();
        });
    }

    // ---- boss scenes ----

    private static int bossScenes(Minecraft mc, int t) {
        t = scene(mc, t, "encounter:test_warden", "warden_p1", 14, 12);
        at(t, () -> server(mc, (level, p) -> setHealthPercent(level, 0.55)));
        t += 10;
        t = scene(mc, t, null, "warden_p2", 14, 8);
        at(t, () -> server(mc, (level, p) -> setHealthPercent(level, 0.20)));
        t += 10;
        t = scene(mc, t, null, "warden_p3", 14, 8);
        at(t, () -> server(mc, (level, p) -> clearWorld(level)));
        t += 5;
        return scene(mc, t, "encounter:test_geo", "golem", 14, 8);
    }

    /** Optionally spawns a boss, then shoots every {@code gap} ticks, {@code shots} times, logging the state each time. */
    private static int scene(Minecraft mc, int t, String boss, String prefix, int gap, int shots) {
        if (boss != null) {
            ResourceLocation id = ResourceLocation.parse(boss);
            at(t, () -> server(mc, (level, p) -> {
                BossEntity b = EncounterEntities.BOSS.get().create(level);
                b.moveTo(0.5, groundY, 9.5, 180f, 0);
                b.setDefinition(id);
                b.setHome(b.blockPosition());
                level.addFreshEntity(b);
                Encounter.LOG.info("[Shots] spawned {}", id);
            }));
            t += 40;
        }
        for (int i = 0; i < shots; i++) {
            int n = i;
            at(t + n * gap, () -> {
                logClient(mc, prefix + "_" + n);
                server(mc, (level, p) -> logServer(level, prefix + "_" + n));
                shot(mc, prefix + "_" + String.format("%02d", n));
            });
        }
        return t + shots * gap;
    }

    private static void setHealthPercent(ServerLevel level, double fraction) {
        level.getAllEntities().forEach(e -> {
            if (e instanceof BossEntity b) b.setHealth((float) (b.getMaxHealth() * fraction));
        });
    }

    private static void logServer(ServerLevel level, String tag) {
        for (Entity e : level.getAllEntities()) {
            if (e instanceof BossEntity b) {
                Encounter.LOG.info("[Shots] server {} boss={} hp={}/{} phase={} ({}) bar={} pos={} target={} engaged={}", tag, b.getName().getString(),
                        (int) b.getHealth(), (int) b.getMaxHealth(), b.phaseIndex(), b.phaseId(), b.barColor(), b.blockPosition().toShortString(),
                        b.getTarget() == null ? "none" : b.getTarget().getName().getString(), b.fight().engaged());
            }
        }
    }

    private static void logClient(Minecraft mc, String tag) {
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof BossEntity b) {
                StringBuilder sb = new StringBuilder();
                for (var part : b.getParts()) {
                    var bp = (com.ashraf.encounter.boss.BossPart) part;
                    if (bp.isActive()) sb.append(String.format(" [slot%d %.1fx%.1f at %.1f,%.1f,%.1f id=%d]", bp.slot, bp.getBbWidth(), bp.getBbHeight(), bp.getX(), bp.getY(), bp.getZ(), bp.getId()));
                }
                Encounter.LOG.info("[Shots] client {} boss id={} model={} {} phase={} parts:{}", tag, b.getId(), b.modelType(), b.modelId(), b.phaseIndex(), sb);
            }
        }
    }

    // ---- the ability lab ----

    /** What the lab saw during one ability: damage events against players that came from the boss's side. */
    private static final List<String> HITS = new CopyOnWriteArrayList<>();
    private static volatile String labType = "";
    private static volatile Vec3 playerBefore = Vec3.ZERO, bossBefore = Vec3.ZERO;
    private static volatile float bossHpBefore;

    private static void onDamage(LivingIncomingDamageEvent e) {
        if (labType.isEmpty() || !(e.getEntity() instanceof ServerPlayer)) return;
        if (e.getSource().getEntity() instanceof BossEntity) HITS.add(String.format("%.1f", e.getAmount()));
    }

    private record Lab(String type, String json, int evalDelay, boolean playerCamera, java.util.function.Function<LabCtx, String> check) {}

    /** Camera on the player (third person): needed where the player is moved, because the client does not simulate the player while another entity is the camera. */
    private static final java.util.Set<String> PLAYER_CAMERA = java.util.Set.of("shockwave", "pull");

    private record LabCtx(ServerLevel level, ServerPlayer player, BossEntity boss) {}

    private static boolean hit(double amount) {
        return HITS.stream().anyMatch(h -> Math.abs(Double.parseDouble(h) - amount) < 0.11);
    }

    private static List<Lab> labs() {
        return List.of(
                new Lab("aoe_circle", "{\"type\":\"aoe_circle\",\"radius\":6,\"damage\":8,\"telegraph\":30,\"at_target\":true}", 70, PLAYER_CAMERA.contains("aoe_circle"),
                        c -> hit(8) ? null : "no 8 damage hit on the player, hits=" + HITS),
                new Lab("shockwave", "{\"type\":\"shockwave\",\"radius\":14,\"damage\":7,\"speed\":1.0,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("shockwave"),
                        c -> !hit(7) ? "no 7 damage hit, hits=" + HITS
                                : c.player().position().distanceTo(playerBefore) < 0.5 ? "hit but the player was not knocked back" : null),
                new Lab("projectile", "{\"type\":\"projectile\",\"count\":3,\"speed\":1.4,\"damage\":5,\"telegraph\":30,\"projectile\":{\"explode_radius\":2,\"particle\":\"minecraft:flame\"}}", 70, PLAYER_CAMERA.contains("projectile"),
                        c -> HITS.isEmpty() ? "no projectile hit the player" : null),
                new Lab("beam", "{\"type\":\"beam\",\"radius\":20,\"damage\":9,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("beam"),
                        c -> hit(9) ? null : "no 9 damage hit, hits=" + HITS),
                new Lab("pull", "{\"type\":\"pull\",\"radius\":14,\"speed\":0.9,\"damage\":3,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("pull"),
                        c -> !hit(3) ? "no 3 damage hit, hits=" + HITS
                                : c.player().position().distanceTo(c.boss().position()) > playerBefore.distanceTo(bossBefore) - 1.5 ? "player was not pulled closer" : null),
                new Lab("dash", "{\"type\":\"dash\",\"speed\":1.6,\"damage\":10,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("dash"),
                        c -> hit(10) ? null : "no 10 damage hit, hits=" + HITS),
                new Lab("leap", "{\"type\":\"leap\",\"radius\":6,\"damage\":12,\"speed\":1.2,\"telegraph\":30,\"at_target\":true}", 95, PLAYER_CAMERA.contains("leap"),
                        c -> !hit(12) ? "no slam hit on landing, hits=" + HITS + " boss moved " + String.format("%.1f", c.boss().position().distanceTo(bossBefore))
                                : null),
                new Lab("teleport", "{\"type\":\"teleport\",\"telegraph\":30}", 70, PLAYER_CAMERA.contains("teleport"),
                        c -> c.boss().position().distanceTo(c.player().position()) < 4.5 ? null
                                : "boss is " + String.format("%.1f", c.boss().position().distanceTo(c.player().position())) + " blocks from the player"),
                new Lab("heal", "{\"type\":\"heal\",\"amount\":0.2,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("heal"),
                        c -> c.boss().getHealth() > bossHpBefore + 1 ? null : "hp " + bossHpBefore + " -> " + c.boss().getHealth()),
                new Lab("shield", "{\"type\":\"shield\",\"duration\":200,\"amount\":0.7,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("shield"),
                        c -> c.boss().fight().shieldTicks() > 0 ? null : "no shield is up"),
                new Lab("effect", "{\"type\":\"effect\",\"radius\":14,\"telegraph\":30,\"effect\":{\"id\":\"minecraft:slowness\",\"duration\":200,\"amplifier\":1}}", 70, PLAYER_CAMERA.contains("effect"),
                        c -> c.player().hasEffect(MobEffects.MOVEMENT_SLOWDOWN) ? null : "the player has no slowness"),
                new Lab("summon", "{\"type\":\"summon\",\"mob\":\"minecraft:zombie\",\"count\":3,\"telegraph\":30}", 70, PLAYER_CAMERA.contains("summon"), c -> {
                    var z = c.level().getEntitiesOfClass(Zombie.class, new AABB(c.boss().blockPosition()).inflate(12));
                    long mine = z.stream().filter(m -> Allies.isMinionOf(c.boss(), m)).count();
                    return mine == 3 ? null : "expected 3 marked zombies, found " + mine + " of " + z.size();
                }),
                new Lab("command", "{\"type\":\"command\",\"command\":\"summon minecraft:pig ~ ~ ~\",\"telegraph\":10}", 50, PLAYER_CAMERA.contains("command"),
                        c -> c.level().getEntitiesOfClass(Pig.class, new AABB(c.boss().blockPosition()).inflate(6)).isEmpty() ? "no pig was summoned" : null));
    }

    private static final String LAB_BOSS = "{\"name\":\"Ability Lab\",\"health\":100000,\"speed\":0.05,\"bar\":{\"color\":\"white\"},"
            + "\"reset\":{\"radius\":200,\"grace_ticks\":72000},\"phases\":[{\"id\":\"lab\"}]}";

    private static int abilityLab(Minecraft mc, int t) {
        ResourceLocation labId = Encounter.id("ability_lab");
        BossDefinition labDef = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(LAB_BOSS)).getOrThrow(IllegalStateException::new);
        at(t, () -> {
            BossRegistry.putForTest(labId, labDef);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            Encounter.LOG.info("[Abilities] lab start: {} abilities", labs().size());
        });
        t += 5;
        for (Lab lab : labs()) {
            AbilityDef def = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(lab.json())).getOrThrow(IllegalStateException::new);
            int s = t;
            // set the stage: clean world, player and boss in place, camera from the side
            at(s, () -> {
                if (lab.playerCamera()) {
                    unlook(mc);
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else {
                    look(mc, new Vec3(13, groundY + 3.5, 5.0), new Vec3(0.5, groundY + 1.5, 5.0));
                }
                server(mc, (level, p) -> {
                    labType = "";
                    HITS.clear();
                    clearWorld(level);
                    p.removeAllEffects();
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
                    p.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
                    p.setDeltaMovement(Vec3.ZERO);
                    BossEntity b = EncounterEntities.BOSS.get().create(level);
                    b.moveTo(0.5, groundY, 9.5, 180f, 0);
                    b.setDefinition(labId);
                    b.setHome(b.blockPosition());
                    if (lab.type().equals("heal")) b.setHealth(b.getMaxHealth() * 0.5F);
                    level.addFreshEntity(b);
                });
            });
            // fire the ability
            at(s + 8, () -> server(mc, (level, p) -> {
                BossEntity b = firstBoss(level);
                if (b == null) return;
                playerBefore = p.position();
                bossBefore = b.position();
                bossHpBefore = b.getHealth();
                labType = lab.type();
                b.fight().force(def, p, level);
                Encounter.LOG.info("[Abilities] forced {}", lab.type());
            }));
            at(s + 8 + 12, () -> shot(mc, "ability_" + lab.type() + "_1warning"));
            at(s + 8 + 28, () -> shot(mc, "ability_" + lab.type() + "_2warning_end"));
            at(s + 8 + 35, () -> shot(mc, "ability_" + lab.type() + "_3hit"));
            at(s + 8 + 50, () -> shot(mc, "ability_" + lab.type() + "_4after"));
            at(s + 8 + lab.evalDelay(), () -> server(mc, (level, p) -> {
                BossEntity b = firstBoss(level);
                String fail = b == null ? "the lab boss is gone" : lab.check().apply(new LabCtx(level, p, b));
                Encounter.LOG.info("[Abilities] RESULT {} {}{} (hits on player: {})", lab.type(), fail == null ? "PASS" : "FAIL", fail == null ? "" : " - " + fail, HITS);
                labType = "";
            }));
            t = s + 8 + lab.evalDelay() + 12;
        }
        at(t, () -> {
            unlook(mc);
            Encounter.LOG.info("[Abilities] lab end");
        });
        return t + 5;
    }

    private static BossEntity firstBoss(ServerLevel level) {
        for (Entity e : level.getAllEntities()) if (e instanceof BossEntity b) return b;
        return null;
    }

    /** Removes everything except players (the flat world makes a few slimes, and scenes leave bosses, minions and shots behind). */
    private static void clearWorld(ServerLevel level) {
        List<Entity> gone = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (e != null && !(e instanceof ServerPlayer)) gone.add(e);
        gone.forEach(Entity::discard);
    }

    // ---- helpers ----

    private static void look(Minecraft mc, Vec3 eye, Vec3 target) {
        if (camera == null) camera = new Marker(EntityType.MARKER, mc.level);
        Vec3 d = target.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        camera.moveTo(eye.x, eye.y, eye.z, yaw, pitch);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }

    private static void unlook(Minecraft mc) {
        mc.setCameraEntity(mc.player);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void server(Minecraft mc, BiConsumer<ServerLevel, ServerPlayer> action) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        var uuid = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) action.accept(player.serverLevel(), player);
        });
    }

    private static void shot(Minecraft mc, String name) {
        String file = "encounter_" + name + ".png";
        Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), msg -> Encounter.LOG.info("[Shots] shot {}: {}", file, msg.getString()));
    }

    private static void at(int tick, Runnable action) {
        int i = next;
        while (i < STEPS.size() && STEPS.get(i).tick <= tick) i++;
        STEPS.add(i, new Step(tick, action));
    }
}
