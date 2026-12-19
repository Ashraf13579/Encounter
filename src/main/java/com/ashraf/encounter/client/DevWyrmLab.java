package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * DEV ONLY: Vaelith's fight run for the 0.7 fight video ({@code -DencounterScenes=wyrm}; not part of {@code all}), run by
 * {@link DevShots}. The shipped boss file with her own ability choice switched off ({@link DevBossTechLab#calm}), so every move
 * happens on cue while a tracking camera (a fixed three-quarter spot, turning to follow her) films it: perched, the fight starts and
 * she takes off; a dive through a target; a landing (the ground gust forced with {@code land}) and the gust; she takes off again;
 * a crash dive; on the ground the player climbs her back with the real keys (jump, use, forward), lets go, and strikes the open core
 * (3x) and the chest (1x) from the front; she takes off; killed in the air, the air death falls. Log lines {@code [Wyrm] RESULT}.
 */
final class DevWyrmLab {
    private DevWyrmLab() {}

    private static final ResourceLocation WYRM = Encounter.id("storm_wyrm");
    private static Marker camera;
    private static volatile double ground;
    private static volatile int bossId = -1;
    private static volatile boolean tracking, below;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                level.setDayTime(6000);
                ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 8);
                p.setGameMode(GameType.CREATIVE);   // not a target yet: she perches until the fight starts on cue
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_SWORD));
                p.teleportTo(level, 0.5, ground, 0.5, 0f, 5f);
                BossEntity b = EncounterEntities.BOSS.get().create(level);
                b.moveTo(0.5, ground, 16.5, 180f, 0);
                b.setDefinition(WYRM, DevBossTechLab.calm(BossRegistry.get(WYRM).orElseThrow()));
                b.setHome(b.blockPosition());
                level.addFreshEntity(b);
                bossId = b.getId();
                Encounter.LOG.info("[Wyrm] Vaelith {} at ground {}", b.getId(), ground);
            });
        });
        DevShots.at(s + 5, () -> {
            mc.gameRenderer.setRenderHand(false);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            mc.options.hideGui = true;
            tracking = true;
        });
        int end = s + 1080;
        for (int k = s + 5; k < end; k++) DevShots.at(k, () -> { if (tracking) track(mc); });

        // perched, then the fight starts: the take-off (40 ticks: crouch, launch at a third, first beats)
        DevShots.at(s + 30, () -> check(mc, (b, p) -> result("perched before the fight", !b.flight().flying(), "")));
        DevShots.at(s + 50, () -> check(mc, (b, p) -> {
            p.setGameMode(GameType.SURVIVAL);
            b.fight().engage();
        }));
        DevShots.at(s + 60, () -> check(mc, (b, p) -> result("take-off clip on the ground", b.action().clip().equals("takeoff") && !b.flight().flying(), b.action().toString())));
        DevShots.at(s + 100, () -> check(mc, (b, p) -> result("airborne after the take-off", b.flight().flying(), "dy " + fmt(b.getY() - ground))));
        // the players' view of a flyer: from the ground, straight up at her hovering (C160)
        DevShots.at(s + 102, () -> below = true);
        DevShots.at(s + 146, () -> below = false);
        // a dive through a target in front of the player
        DevShots.at(s + 150, () -> force(mc, a -> a.type().equals("dive") && !a.land(), 0.5, 7.5, false));
        DevShots.at(s + 178, () -> check(mc, (b, p) -> result("diving", b.flight().diving(), b.action().toString())));
        // a landing: the ground gust forced with land, so she glides down, touches, then beats the gust on the ground
        DevShots.at(s + 260, () -> force(mc, a -> a.type().equals("gust") && "ground".equals(a.when()), 0.5, 4.5, true));
        DevShots.at(s + 270, () -> check(mc, (b, p) -> result("landing move first (the gust waits)", b.flight().busy() && b.action().clip().equals("land")
                && b.fight().activeAbility() == null, b.action().toString())));
        DevShots.at(s + 310, () -> check(mc, (b, p) -> result("on the ground for the gust", !b.flight().flying(), b.action().toString())));
        // grounded land_ticks (7.5 s), then she takes off by herself; the crash dive at a target near the player. Night for the
        // grounded wait and the take-off: the value contrast and the glow at night (C160)
        DevShots.at(s + 330, () -> DevShots.server(mc, (level, p) -> level.setDayTime(18000)));
        DevShots.at(s + 565, () -> DevShots.server(mc, (level, p) -> level.setDayTime(6000)));
        DevShots.at(s + 560, () -> check(mc, (b, p) -> result("in the air again", b.flight().flying(), "dy " + fmt(b.getY() - ground))));
        DevShots.at(s + 570, () -> force(mc, a -> a.type().equals("dive") && a.land(), 0.5, 9.5, false));
        DevShots.at(s + 615, () -> check(mc, (b, p) -> result("crashed and grounded", !b.flight().flying() && b.flight().groundedFor() > 60,
                "grounded " + b.flight().groundedFor())));
        // the climb, with the player's own keys, once the crash's roar is over (it rears up: the back grip is out of reach)
        int c = s + 665;
        DevShots.at(c, () -> {
            tracking = false;
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            check(mc, (b, p) -> b.flight().ground(200));   // long enough for the climb and the strikes
        });
        DevShots.at(c + 8, () -> standBehind(mc));   // just before the jump: the grips move as the crash settles
        DevShots.at(c + 10, () -> mc.options.keyJump.setDown(true));
        DevShots.at(c + 12, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {13, 15, 17, 19}) DevShots.at(c + k, () -> {   // like a player pressing use on the way up
            Vec3 g = ClientBossTech.nearestGrip(mc.player.position().add(0, 1.5, 0), 4.0);
            Encounter.LOG.info("[Wyrm] use: onGround {}, dy {}, nearest grip {}", mc.player.onGround(), fmt(mc.player.getY() - ground),
                    g == null ? "none" : fmt(g.distanceTo(mc.player.position().add(0, 1.5, 0))));
            KeyMapping.click(mc.options.keyUse.getKey());
        });
        DevShots.at(c + 26, () -> check(mc, (b, p) -> result("grabbed a grip on her back", p.getVehicle() == b, "grip " + b.climb().gripOf(p))));
        DevShots.at(c + 45, () -> mc.options.keyUp.setDown(true));
        DevShots.at(c + 49, () -> mc.options.keyUp.setDown(false));
        DevShots.at(c + 70, () -> check(mc, (b, p) -> result("hopped up her back", p.getVehicle() == b, "grip " + b.climb().gripOf(p))));
        DevShots.at(c + 95, () -> mc.options.keyShift.setDown(true));
        DevShots.at(c + 100, () -> mc.options.keyShift.setDown(false));
        // the weak point: the open core, struck from the front
        DevShots.at(c + 112, () -> check(mc, (b, p) -> {
            Vec3 front = b.position().add(b.getLookAngle().multiply(1, 0, 1).normalize().scale(3.6));
            p.teleportTo(p.serverLevel(), front.x, ground, front.z, b.getYRot() + 180f, -20f);
        }));
        for (int k = 0; k < 3; k++) DevShots.at(c + 120 + 14 * k, () -> strike(mc, "core"));
        DevShots.at(c + 165, () -> strike(mc, "chest"));
        // she takes off again when the grounding ends, then dies in the air
        DevShots.at(c + 185, () -> {
            check(mc, (b, p) -> p.teleportTo(p.serverLevel(), 0.5, ground, 0.5, 0f, 5f));
            mc.gameRenderer.setRenderHand(false);
            mc.options.hideGui = true;
            tracking = true;
        });
        DevShots.at(c + 300, () -> check(mc, (b, p) -> result("flying before the air death", b.flight().flying(), "")));
        DevShots.at(c + 305, () -> check(mc, (b, p) -> b.hurt(p.serverLevel().damageSources().genericKill(), 100000)));
        DevShots.at(c + 320, () -> {
            Entity e = mc.level.getEntity(bossId);
            result("the air death plays", e instanceof BossEntity b && b.action().clip().equals("death_air"), e instanceof BossEntity b ? b.action().toString() : "gone");
        });
        DevShots.at(end - 5, () -> { tracking = false; DevShots.unlook(mc); mc.gameRenderer.setRenderHand(true); mc.options.hideGui = false; });
        DevShots.at(end - 4, () -> Encounter.LOG.info("[Wyrm] done"));
        return end;
    }

    /** A fixed spot three-quarters to her front right, turning to follow her (and higher when she flies). */
    private static void track(Minecraft mc) {
        Entity e = mc.level.getEntity(bossId);
        if (!(e instanceof BossEntity b)) return;
        Vec3 eye = new Vec3(20.5, ground + 7.0, -8.5);
        Vec3 at = b.position().add(0, 2.6, 0).scale(0.8).add(new Vec3(0.5, ground + 1.5, 4.5).scale(0.2));
        if (below) {   // on the ground a little in front of and beside her, looking up
            eye = new Vec3(b.getX() + 2.5, ground + 1.6, b.getZ() - 4.0);
            at = b.position().add(0, 1.0, 0);
        }
        if (camera == null) camera = new Marker(EntityType.MARKER, mc.level);
        Vec3 d = at.subtract(eye);
        camera.moveTo(eye.x, eye.y, eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.getCameraEntity() != camera) mc.setCameraEntity(camera);
    }

    /** Forces the first of her phase's abilities that matches, at an invisible stand placed at (x, ground, z). */
    private static void force(Minecraft mc, Predicate<AbilityDef> which, double x, double z, boolean land) {
        check(mc, (b, p) -> {
            BossDefinition def = BossRegistry.get(WYRM).orElseThrow();
            AbilityDef a = def.phases().get(b.phaseIndex()).abilities().stream().filter(which).findFirst().orElse(null);
            if (a == null) {
                result("found the ability to force", false, "");
                return;
            }
            if (land) a = a.withLand(true);
            ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
            stand.moveTo(x, ground, z);
            stand.setInvisible(true);
            p.serverLevel().addFreshEntity(stand);
            b.fight().force(a, stand, p.serverLevel());
            Encounter.LOG.info("[Wyrm] forced {} ({})", a.type(), a.animation());
        });
    }

    /** The player swings at a part (the server's own attack path, as a click on it would). */
    private static void strike(Minecraft mc, String part) {
        check(mc, (b, p) -> {
            BossDefinition def = b.definition();
            for (int i = 0; i < def.parts().size(); i++) {
                if (!def.parts().get(i).id().equals(part)) continue;
                Entity target = (Entity) b.getParts()[i];
                float before = b.getHealth();
                p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
                p.resetAttackStrengthTicker();
                p.attack(target);
                p.swing(InteractionHand.MAIN_HAND, true);
                result("struck the " + part, b.getHealth() < before, "damage " + fmt(before - b.getHealth()));
                return;
            }
            result("found the part " + part, false, "");
        });
    }

    private static void standBehind(Minecraft mc) {
        check(mc, (b, p) -> {
            Vec3 g = b.climb().gripWorld(0);
            Encounter.LOG.info("[Wyrm] climb from {}: grip back_low {}", b.action(), g == null ? "none" : "dy " + fmt(g.y - ground));
            if (g == null) return;
            Vec3 out = new Vec3(g.x - b.getX(), 0, g.z - b.getZ());
            out = out.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : out.normalize();
            Vec3 at = new Vec3(g.x, ground, g.z).add(out.scale(0.7));
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(out.x, -out.z)), -20f);
            p.setDeltaMovement(Vec3.ZERO);
        });
    }

    private interface Check { void run(BossEntity boss, ServerPlayer player); }

    private static void check(Minecraft mc, Check check) {
        int id = bossId;
        DevShots.server(mc, (level, p) -> {
            if (level.getEntity(id) instanceof BossEntity b) check.run(b, p);
            else Encounter.LOG.info("[Wyrm] no Vaelith on the server");
        });
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Wyrm] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
