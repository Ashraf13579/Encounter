package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.climb.Climbing;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * DEV ONLY: the boss tech lab ({@code -DencounterScenes=bosstech}, part of {@code all}), run by {@link DevShots}. On the shipped
 * {@code test_knight} (its abilities kept from firing by themselves, its walk speed 0, so every step is the lab's): the real slam
 * ability's windup and release clips with the hitbox parts following the bones, the glowmask by day and by night, the phase enter clip,
 * then a real climb with the player's own keys (jump, use to grab, forward to hop up, the stamina bar, an unbraced shake_off throw, a
 * braced one held, sneak to let go) and the death clip keeping the body. Shots {@code encounter_tech_*.png}; log lines
 * {@code [Tech] RESULT}.
 */
final class DevBossTechLab {
    private DevBossTechLab() {}

    private static final ResourceLocation KNIGHT = Encounter.id("test_knight");
    private static Marker camera;
    private static volatile int hopFrom = -1;
    private static volatile float yawAtGrab;
    private static volatile double ground;
    private static volatile int bossId = -1;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            back(mc);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                level.setDayTime(6000);
                ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 8);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
                p.teleportTo(level, 0.5, ground, -2.5, 0f, 10f);
                BossEntity b = EncounterEntities.BOSS.get().create(level);
                b.moveTo(0.5, ground, 8.5, 180f, 0);
                b.setDefinition(KNIGHT, calm(BossRegistry.get(KNIGHT).orElseThrow()));
                b.setHome(b.blockPosition());
                b.setYBodyRot(180f);
                b.setYHeadRot(180f);
                level.addFreshEntity(b);
                b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                bossId = b.getId();
                Encounter.LOG.info("[Tech] knight {} at ground {}", b.getId(), ground);
            });
        });
        // ---- clips and bone hitboxes (side view) ----
        DevShots.at(s + 30, () -> side(mc));
        DevShots.at(s + 40, () -> { logParts(mc, "idle"); DevShots.shot(mc, "tech_idle"); });
        DevShots.at(s + 45, () -> forceAbility(mc, "aoe_circle"));
        DevShots.at(s + 60, () -> {
            double y = clientPartY(mc, "sword");
            result("windup clip raises the sword part over the head (client hitbox follows the bone)", y > 3.6, "sword part y " + fmt(y));
            serverCheck(mc, (b, p) -> result("server plays slam_windup", b.action().clip().equals("slam_windup"), b.action().toString()));
            logParts(mc, "windup");
            DevShots.shot(mc, "tech_windup");
        });
        DevShots.at(s + 70, () -> {
            double y = clientPartY(mc, "sword");
            result("release clip brings the sword part down to the ground", y < 1.8, "sword part y " + fmt(y));
            logParts(mc, "release");
            DevShots.shot(mc, "tech_release");
        });
        DevShots.at(s + 100, () -> DevShots.shot(mc, "tech_after"));
        // ---- glow by night ----
        DevShots.at(s + 105, () -> DevShots.server(mc, (level, p) -> level.setDayTime(18000)));
        DevShots.at(s + 120, () -> { front(mc); mc.getEntityRenderDispatcher().setRenderHitBoxes(false); });
        DevShots.at(s + 125, () -> {
            result("the knight's glowmask is found (glow layer draws)", ClientBossTech.hasGlowmask(Encounter.id("textures/entity/knight.png")), "");
            DevShots.shot(mc, "tech_night");
        });
        DevShots.at(s + 130, () -> DevShots.server(mc, (level, p) -> level.setDayTime(6000)));
        DevShots.at(s + 155, () -> DevShots.shot(mc, "tech_day_front"));   // the client's sky follows the time packet, sent once a second
        DevShots.at(s + 158, () -> { mc.getEntityRenderDispatcher().setRenderHitBoxes(true); side(mc); });
        // ---- phase enter clip ----
        DevShots.at(s + 162, () -> serverCheck(mc, (b, p) -> b.setHealth(b.getMaxHealth() * 0.55F)));
        DevShots.at(s + 174, () -> {
            serverCheck(mc, (b, p) -> result("phase court plays phase_enter and is invulnerable meanwhile",
                    b.phaseIndex() == 1 && b.action().clip().equals("phase_enter") && b.fight().invulnerableTicks() > 0,
                    "phase " + b.phaseIndex() + ", " + b.action() + ", invulnerable " + b.fight().invulnerableTicks()));
            DevShots.shot(mc, "tech_phase_enter");
        });
        // ---- climbing with the player's own keys ----
        int c = s + 200;
        DevShots.at(c, () -> {
            back(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        DevShots.at(c + 7, () -> standBehind(mc, 0));   // just before the jump: the knight turns toward a player standing behind it
        c = grab(mc, c + 10, "first grab");
        DevShots.at(c + 5, () -> {
            DevShots.shot(mc, "tech_climb_grab");
            serverCheck(mc, (b, p) -> yawAtGrab = b.yBodyRot);
        });
        DevShots.at(c + 44, () -> serverCheck(mc, (b, p) -> result("the boss does not turn round to its own climber",
                Math.abs(net.minecraft.util.Mth.wrapDegrees(b.yBodyRot - yawAtGrab)) < 20, "turned " + fmt(net.minecraft.util.Mth.wrapDegrees(b.yBodyRot - yawAtGrab)) + " degrees in 2 s")));
        DevShots.at(c + 45, () -> {
            result("the stamina bar drains while holding", ClientBossTech.hudState() == 1 && ClientBossTech.stamina() < 0.99F,
                    "client stamina " + fmt(ClientBossTech.stamina()) + ", state " + ClientBossTech.hudState());
            DevShots.shot(mc, "tech_climb_hold");
        });
        DevShots.at(c + 48, () -> serverCheck(mc, (b, p) -> hopFrom = b.climb().gripOf(p)));
        DevShots.at(c + 50, () -> mc.options.keyUp.setDown(true));   // forward = up the body (D44)
        DevShots.at(c + 54, () -> mc.options.keyUp.setDown(false));
        DevShots.at(c + 64, () -> {
            serverCheck(mc, (b, p) -> {
                int now = b.climb().gripOf(p);
                boolean up = hopFrom >= 0 && now >= 0 && now != hopFrom && b.climb().gripWorld(now).y > b.climb().gripWorld(hopFrom).y;
                result("forward hops to a grip above", up, "from " + (hopFrom < 0 ? "none" : b.definition().climb().points().get(hopFrom).id()) + " to " + gripName(b, p));
            });
            DevShots.shot(mc, "tech_climb_hop");
        });
        DevShots.at(c + 66, () -> side(mc));
        DevShots.at(c + 68, () -> DevShots.shot(mc, "tech_climb_side"));
        DevShots.at(c + 70, () -> { back(mc); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); });
        // unbraced shake_off: thrown
        DevShots.at(c + 75, () -> forceAbility(mc, "shake_off"));
        DevShots.at(c + 90, () -> {
            result("the bar says to hold on while the boss shakes", ClientBossTech.hudState() == 2, "state " + ClientBossTech.hudState());
            DevShots.shot(mc, "tech_climb_shaking");
        });
        DevShots.at(c + 109, () -> {
            serverCheck(mc, (b, p) -> result("shake_off throws a climber who does not brace", p.getVehicle() == null,
                    "vehicle " + p.getVehicle() + ", speed " + fmt(p.getDeltaMovement().length())));
            DevShots.shot(mc, "tech_climb_thrown");
        });
        DevShots.at(c + 140, () -> {
            serverCheck(mc, (b, p) -> result("the thrown climber is back on the ground", p.onGround() && p.getVehicle() == null, "y " + fmt(p.getY() - ground)));
        });
        // braced shake_off: held, pays stamina
        int r = c + 150;
        DevShots.at(r, () -> serverCheck(mc, (b, p) -> Climbing.setStamina(p, b.definition().climb(), 100)));
        DevShots.at(r + 7, () -> standBehind(mc, 0));
        int r2 = grab(mc, r + 10, "second grab");
        DevShots.at(r2 + 5, () -> forceAbility(mc, "shake_off"));
        DevShots.at(r2 + 8, () -> mc.options.keyJump.setDown(true));   // brace: hold jump through the shake (D45)
        DevShots.at(r2 + 22, () -> DevShots.shot(mc, "tech_climb_brace"));
        DevShots.at(r2 + 40, () -> {
            serverCheck(mc, (b, p) -> result("a braced climber holds on and pays stamina", p.getVehicle() == b && Climbing.staminaFraction(p) < 0.85,
                    "riding " + (p.getVehicle() == b) + ", stamina " + fmt(Climbing.staminaFraction(p))));
        });
        DevShots.at(r2 + 42, () -> mc.options.keyJump.setDown(false));
        DevShots.at(r2 + 50, () -> mc.options.keyShift.setDown(true));   // sneak lets go
        DevShots.at(r2 + 56, () -> mc.options.keyShift.setDown(false));
        DevShots.at(r2 + 66, () -> serverCheck(mc, (b, p) -> result("sneak lets go", p.getVehicle() == null, "vehicle " + p.getVehicle())));
        // ---- death clip keeps the body ----
        int d = r2 + 75;
        DevShots.at(d, () -> side(mc));
        DevShots.at(d + 5, () -> serverCheck(mc, (b, p) -> {
            b.hurt(p.serverLevel().damageSources().genericKill(), 100000);
        }));
        DevShots.at(d + 25, () -> DevShots.shot(mc, "tech_death_1"));
        DevShots.at(d + 55, () -> {
            Entity e = mc.level.getEntity(bossId);
            result("the body stays while the death clip plays (vanilla removes it at 20 ticks)", e instanceof BossEntity b && b.isDeadOrDying(), "entity " + e);
            DevShots.shot(mc, "tech_death_2");
        });
        DevShots.at(d + 130, () -> {
            Entity e = mc.level.getEntity(bossId);
            result("the body is gone after the clip", e == null || e.isRemoved(), "entity " + e);
            back(mc);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        return d + 140;
    }

    /** The knight as shipped, but its own abilities are one harmless heal of 0, so the lab decides what happens (it forces the real ones). */
    static BossDefinition calm(BossDefinition d) {
        JsonElement json = BossDefinition.CODEC.encodeStart(JsonOps.INSTANCE, d).getOrThrow();
        for (JsonElement ph : json.getAsJsonObject().getAsJsonArray("phases")) {
            ((JsonObject) ph).addProperty("ability_delay", 6000);
            // a phase change restarts abilities after its short pause whatever the delay, so the boss's own choice is a harmless one:
            // an empty command, which shows nothing (C137: a heal of 0 did, its telegraph's heart particles above every boss on film)
            com.google.gson.JsonArray only = new com.google.gson.JsonArray();
            only.add(com.google.gson.JsonParser.parseString("{\"type\":\"command\",\"command\":\"\",\"telegraph\":5,\"cooldown\":6000}"));
            ((JsonObject) ph).add("abilities", only);
        }
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    /** Jump, then press use while in the air: the real key path (the client asks, the server decides). Returns the tick after. */
    private static int grab(Minecraft mc, int t, String what) {
        DevShots.at(t, () -> mc.options.keyJump.setDown(true));
        DevShots.at(t + 2, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {4, 8}) {   // like a player pressing use twice on the way up
            DevShots.at(t + k, () -> {
                Vec3 hands = mc.player.position().add(0, 1.5, 0);
                Vec3 g = ClientBossTech.nearestGrip(hands, 3.0);
                Encounter.LOG.info("[Tech] use pressed: client onGround {}, y {}, passenger {}, nearest grip {}", mc.player.onGround(),
                        fmt(mc.player.getY() - ground), mc.player.isPassenger(), g == null ? "none" : fmt(g.distanceTo(hands)));
                KeyMapping.click(mc.options.keyUse.getKey());
            });
            DevShots.at(t + k + 1, () -> serverCheck(mc, (b, p) -> Encounter.LOG.info("[Tech] server after use: onGround {}, y {}, riding {}, stamina {}",
                    p.onGround(), fmt(p.getY() - ground), p.getVehicle() == b, fmt(Climbing.staminaFraction(p)))));
        }
        DevShots.at(t + 15, () -> serverCheck(mc, (b, p) -> result(what + ": jump + use grabs a grip", p.getVehicle() == b && b.climb().gripOf(p) >= 0,
                "grip " + gripName(b, p) + ", player y " + fmt(p.getY() - ground))));
        return t + 15;
    }

    /** Puts the player on the ground behind the knight under its lowest back grip, facing it. */
    private static void standBehind(Minecraft mc, int grip) {
        serverCheck(mc, (b, p) -> {
            Vec3 g = b.climb().gripWorld(grip);
            if (g == null) return;
            Vec3 out = new Vec3(g.x - b.getX(), 0, g.z - b.getZ());
            out = out.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : out.normalize();
            Vec3 at = new Vec3(g.x, ground, g.z).add(out.scale(0.7));
            float yaw = (float) Math.toDegrees(Math.atan2(out.x, -out.z));   // facing back toward the boss
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, yaw, -20f);
            p.setDeltaMovement(Vec3.ZERO);
            Encounter.LOG.info("[Tech] standing under grip {} at {} (grip y {})", grip, p.position(), fmt(g.y - ground));
        });
    }

    private static void forceAbility(Minecraft mc, String type) {
        serverCheck(mc, (b, p) -> {
            AbilityDef a = BossRegistry.get(KNIGHT).orElseThrow().phases().get(b.phaseIndex()).abilities().stream().filter(x -> x.type().equals(type)).findFirst().orElse(null);
            if (a == null) {
                result("the knight has a " + type + " ability", false, "");
                return;
            }
            Entity target = p;
            if (!type.equals("shake_off")) {   // the slam aims at a stand in front, so the player watching is not part of it
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                stand.moveTo(0.5, ground, 4.5);
                stand.setInvisible(true);
                p.serverLevel().addFreshEntity(stand);
                target = stand;
            }
            b.fight().force(a, (net.minecraft.world.entity.LivingEntity) target, p.serverLevel());
            Encounter.LOG.info("[Tech] forced {}", type);
        });
    }

    /** Camera beside the knight, looking at its side, so clips and the part boxes read clearly. */
    private static void side(Minecraft mc) {
        view(mc, new Vec3(9.5, ground + 3.5, 8.5), new Vec3(0.5, ground + 3.2, 8.5));
    }

    /** Back to the player's own view (third person, hand drawn again). */
    private static void back(Minecraft mc) {
        DevShots.unlook(mc);
        mc.gameRenderer.setRenderHand(true);
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    /** Camera in front of the knight's face, for the glow by night and by day. */
    private static void front(Minecraft mc) {
        view(mc, new Vec3(0.5, ground + 4.2, 4.0), new Vec3(0.5, ground + 3.6, 8.5));
    }

    private static void view(Minecraft mc, Vec3 eye, Vec3 target) {
        if (camera == null) camera = new Marker(EntityType.MARKER, mc.level);
        mc.gameRenderer.setRenderHand(false);
        Vec3 d = target.subtract(eye);
        camera.moveTo(eye.x, eye.y, eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }

    private static double clientPartY(Minecraft mc, String part) {
        Entity e = mc.level.getEntity(bossId);
        BossDefinition def = BossRegistry.get(KNIGHT).orElse(null);   // the client entity has no definition; one JVM, so the registry is here
        if (!(e instanceof BossEntity b) || def == null) return Double.NaN;
        for (int i = 0; i < def.parts().size(); i++) {
            if (def.parts().get(i).id().equals(part)) {
                BossPart bp = (BossPart) b.getParts()[i];
                return bp.getY() + bp.getBbHeight() / 2 - b.getY();
            }
        }
        return Double.NaN;
    }

    private static void logParts(Minecraft mc, String tag) {
        Entity e = mc.level.getEntity(bossId);
        BossDefinition def = BossRegistry.get(KNIGHT).orElse(null);
        if (!(e instanceof BossEntity b) || def == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < def.parts().size(); i++) {
            BossPart bp = (BossPart) b.getParts()[i];
            Vec3 c = bp.getBoundingBox().getCenter().subtract(b.position());
            sb.append(String.format(" %s(%.2f,%.2f,%.2f)", def.parts().get(i).id(), c.x, c.y, c.z));
        }
        Encounter.LOG.info("[Tech] client parts {} action={}:{}", tag, b.action(), sb);
    }

    private static String gripName(BossEntity b, ServerPlayer p) {
        int g = b.climb().gripOf(p);
        return g < 0 ? "none" : b.definition().climb().points().get(g).id();
    }

    private interface Check { void run(BossEntity boss, ServerPlayer player); }

    private static void serverCheck(Minecraft mc, Check check) {
        int id = bossId;
        DevShots.server(mc, (level, p) -> {
            if (level.getEntity(id) instanceof BossEntity b) check.run(b, p);
            else Encounter.LOG.info("[Tech] no knight on the server");
        });
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Tech] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
