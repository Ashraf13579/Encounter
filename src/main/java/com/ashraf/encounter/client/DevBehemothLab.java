package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.PhaseDef;
import com.ashraf.encounter.boss.climb.Climbing;
import com.ashraf.encounter.core.EncounterEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * DEV ONLY: the Ironhide Behemoth fight lab ({@code -DencounterScenes=behemoth}; not part of {@code all}), run by {@link DevShots},
 * made to be recorded (0.6). The shipped boss with its own choice of abilities turned off (the lab forces the real ones, from its
 * JSON, so the video shows each): siege (gore, stomp, tail sweep, charge), a real climb with the player's own keys (jump + use on
 * the flank, forward to hop up to the saddle), real attack clicks on a tower anchor until it tears, then rampage (its rear-and-roar
 * enter clip, a charge at run speed), unbound (its bucking enter clip, a shake-off, a roar) and the death. Log lines
 * {@code [Beast] RESULT}; shots {@code encounter_beast_*.png}.
 */
final class DevBehemothLab {
    private DevBehemothLab() {}

    private static final ResourceLocation BEAST = Encounter.id("ironhide_behemoth");
    private static Marker camera;
    private static volatile int bossId = -1;
    private static volatile double ground;
    private static int fovBefore = -1;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                level.setDayTime(6000);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, level.getServer());
                ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 12);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100000, 4, false, false));   // a real sword, a few strong hits
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_SWORD));
                p.teleportTo(level, 0.5, ground, -2.5, 0f, 5f);   // well in front: the beast faces the player, the camera sees it in three-quarter
                BossEntity b = EncounterEntities.BOSS.get().create(level);
                b.moveTo(0.5, ground, 12.5, 180f, 0);
                b.setDefinition(BEAST, DevBossTechLab.calm(BossRegistry.get(BEAST).orElseThrow()));
                b.setHome(b.blockPosition());
                b.setYBodyRot(180f);
                b.setYHeadRot(180f);
                level.addFreshEntity(b);
                b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
                bossId = b.getId();
                Encounter.LOG.info("[Beast] behemoth {} at ground {}", b.getId(), ground);
            });
        });
        // ---- siege: the attacks, from a wide three-quarter view ----
        DevShots.at(s + 20, () -> wide(mc));
        DevShots.at(s + 40, () -> DevShots.shot(mc, "beast_siege_idle"));
        int a = s + 50;
        a = attack(mc, a, "gore", 0.5, 7.0, 40);
        a = attack(mc, a, "stomp", 0.5, 7.0, 54);
        a = attack(mc, a, "tail_sweep", 0.5, 7.0, 54);
        a = attack(mc, a, "charge", 0.5, 2.0, 70);
        DevShots.at(a, () -> serverCheck(mc, (b, p) -> {   // back home after the charge, facing the camera's side again
            b.moveTo(0.5, ground, 12.5, 180f, 0);
            b.setYBodyRot(180f);
            b.setYHeadRot(180f);
        }));
        // ---- a pure side pass for the moves whose coil reads best from the side ----
        DevShots.at(a + 4, () -> side(mc));
        a = attack(mc, a + 10, "charge", 0.5, 2.0, 70);
        DevShots.at(a, () -> serverCheck(mc, (b, p) -> {
            b.moveTo(0.5, ground, 12.5, 180f, 0);
            b.setYBodyRot(180f);
            b.setYHeadRot(180f);
        }));
        a = attack(mc, a + 6, "stomp", 0.5, 7.0, 54);
        a = attack(mc, a, "tail_sweep", 0.5, 7.0, 54);
        // ---- climb: the player's own keys ----
        int c = a + 10;
        DevShots.at(c, () -> {   // the player's own camera: vanilla only feeds movement keys (jump, forward) to the camera entity
            mc.options.fov().set(70);
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.gameRenderer.setRenderHand(false);
        });
        DevShots.at(c + 8, () -> standUnder(mc, "left_flank_low"));   // just before the jump: the beast turns toward the player
        DevShots.at(c + 11, () -> standUnder(mc, "left_flank_low"));
        c = grab(mc, c + 12, "grab the flank");
        DevShots.at(c + 10, () -> DevShots.shot(mc, "beast_climb_grab"));
        for (int k = 0; k < 3; k++) {   // forward hops up the flank to the saddle
            int h = c + 14 + k * 16;
            DevShots.at(h, () -> mc.options.keyUp.setDown(true));
            DevShots.at(h + 3, () -> mc.options.keyUp.setDown(false));
            DevShots.at(h + 12, () -> serverCheck(mc, (b, p) -> Encounter.LOG.info("[Beast] hop: grip {}", gripName(b, p))));
        }
        int hit = c + 64;
        DevShots.at(hit, () -> serverCheck(mc, (b, p) -> result("the climber is up on the beast", p.getVehicle() == b && b.climb().gripOf(p) >= 0,
                "grip " + gripName(b, p) + ", y " + fmt(p.getY() - ground))));
        DevShots.at(hit + 2, () -> DevShots.shot(mc, "beast_climb_up"));
        // the clicks stay in third person: the camera entity is still the player, so the crosshair picks from the climber's eyes
        // (first person on the tower is a wall of hide at this distance)
        for (int k = 0; k < 6; k++) {   // real attack clicks at the nearest anchor (the sword's full cooldown between)
            int h = hit + 6 + k * 14;
            DevShots.at(h, () -> aimAtNearestAnchor(mc));
            DevShots.at(h + 1, () -> {
                Entity target = mc.crosshairPickEntity;
                Encounter.LOG.info("[Beast] attack click, crosshair on {}", target instanceof BossPart bp ? "part " + partName(bp) : String.valueOf(target));
                KeyMapping.click(mc.options.keyAttack.getKey());
            });
        }
        int broke = hit + 6 + 6 * 14 + 4;
        DevShots.at(broke, () -> serverCheck(mc, (b, p) -> {
            int n = 0;
            for (int i = 0; i < b.definition().parts().size(); i++) if (b.definition().parts().get(i).id().endsWith("_anchor") && b.partBroken(i)) n++;
            result("real hits from a climber tear a tower anchor", n >= 1, n + " anchor(s) torn, armour " + fmt(b.getAttribute(Attributes.ARMOR).getValue()));
        }));
        DevShots.at(broke + 2, () -> DevShots.shot(mc, "beast_anchor_torn"));
        DevShots.at(broke + 10, () -> mc.options.keyShift.setDown(true));   // sneak lets go
        DevShots.at(broke + 14, () -> mc.options.keyShift.setDown(false));
        DevShots.at(broke + 30, () -> serverCheck(mc, (b, p) -> p.teleportTo(p.serverLevel(), 0.5, ground, -2.5, 0f, 5f)));
        DevShots.at(broke + 31, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        // ---- rampage ----
        int r = broke + 36;
        DevShots.at(r, () -> wide(mc));
        DevShots.at(r + 4, () -> serverCheck(mc, (b, p) -> b.setHealth(b.getMaxHealth() * 0.58F)));
        DevShots.at(r + 30, () -> {
            serverCheck(mc, (b, p) -> result("rampage plays its rear-and-roar enter clip", b.phaseId().equals("rampage") && b.action().clip().equals("phase_enter_rampage"),
                    b.phaseId() + " " + b.action()));
            DevShots.shot(mc, "beast_rampage_enter");
        });
        int r2 = attack(mc, r + 60, "charge", 0.5, 0.0, 70);
        DevShots.at(r2, () -> serverCheck(mc, (b, p) -> {
            b.moveTo(0.5, ground, 12.5, 180f, 0);
            b.setYBodyRot(180f);
        }));
        r2 = attack(mc, r2 + 6, "roar", 0.5, 7.0, 56);
        // ---- unbound ----
        int u = r2 + 4;
        DevShots.at(u, () -> serverCheck(mc, (b, p) -> b.setHealth(b.getMaxHealth() * 0.22F)));
        DevShots.at(u + 30, () -> {
            serverCheck(mc, (b, p) -> result("unbound plays its bucking enter clip", b.phaseId().equals("unbound") && b.action().clip().equals("phase_enter_unbound"),
                    b.phaseId() + " " + b.action()));
            DevShots.shot(mc, "beast_unbound_enter");
        });
        int u2 = attack(mc, u + 64, "shake", 0.5, 7.0, 64);
        u2 = attack(mc, u2, "gore", 0.5, 7.0, 40);
        // ---- night: the brazier, the brand and the anchors' ember glow (the weak points must still read in the dark) ----
        DevShots.at(u2, () -> DevShots.server(mc, (level, p) -> level.setDayTime(18000)));
        DevShots.at(u2 + 2, () -> wide(mc));
        DevShots.at(u2 + 40, () -> DevShots.shot(mc, "beast_night"));
        u2 += 60;
        // ---- death ----
        DevShots.at(u2 + 4, () -> serverCheck(mc, (b, p) -> b.hurt(p.serverLevel().damageSources().genericKill(), 100000)));
        DevShots.at(u2 + 50, () -> {
            Entity e = mc.level.getEntity(bossId);
            result("the body stays while the death clip plays", e instanceof BossEntity b && b.isDeadOrDying(), "entity " + e);
            DevShots.shot(mc, "beast_death");
        });
        for (int k = u2 + 6; k < u2 + 150; k += 2) DevShots.at(k, () -> mc.getToasts().clear());   // the loot's advancement toasts would cover the death
        DevShots.at(u2 + 150, () -> {   // the whole death clip (4.6 s) and a beat after it, for the video
            if (fovBefore > 0) mc.options.fov().set(fovBefore);
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
        });
        return u2 + 156;
    }

    /** Forces the JSON's ability with this animation in the boss's current phase at a stand at (x, z); returns the tick after it. */
    private static int attack(Minecraft mc, int t, String animation, double x, double z, int length) {
        DevShots.at(t, () -> serverCheck(mc, (b, p) -> {
            PhaseDef ph = BossRegistry.get(BEAST).orElseThrow().phases().get(b.phaseIndex());
            AbilityDef ab = ph.abilities().stream().filter(q -> q.animation().equals(animation)).findFirst().orElse(null);
            if (ab == null) {
                result("phase " + ph.id() + " has " + animation, false, "");
                return;
            }
            ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
            stand.moveTo(x, ground, z);
            stand.setInvisible(true);
            p.serverLevel().addFreshEntity(stand);
            LivingEntity target = animation.equals("shake") ? p : stand;
            b.fight().force(ab, target, p.serverLevel());
            Encounter.LOG.info("[Beast] forced {} ({}) in {}", animation, ab.type(), ph.id());
        }));
        DevShots.at(t + Math.max(4, length / 3), () -> serverCheck(mc, (b, p) -> result(animation + ": the windup clip plays",
                b.action().clip().equals(animation + "_windup") || b.action().clip().equals(animation + "_release"), b.action().toString())));
        DevShots.at(t + length - 6, () -> DevShots.shot(mc, "beast_" + animation));
        DevShots.at(t + length, () -> serverCheck(mc, (b, p) -> p.serverLevel().getEntitiesOfClass(ArmorStand.class, b.getBoundingBox().inflate(30)).forEach(Entity::discard)));
        return t + length + 4;
    }

    private static void aimAtNearestAnchor(Minecraft mc) {
        Entity e = mc.level.getEntity(bossId);
        BossDefinition def = BossRegistry.get(BEAST).orElse(null);
        if (!(e instanceof BossEntity b) || def == null || mc.player == null) return;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 best = null;
        for (int i = 0; i < def.parts().size(); i++) {
            if (!def.parts().get(i).id().endsWith("_anchor")) continue;
            Vec3 c = b.getParts()[i].getBoundingBox().getCenter();
            if (best == null || c.distanceTo(eye) < best.distanceTo(eye)) best = c;
        }
        if (best != null) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, best);
    }

    /** Jump, then press use twice on the way up (the real key path). */
    private static int grab(Minecraft mc, int t, String what) {
        DevShots.at(t, () -> mc.options.keyJump.setDown(true));
        DevShots.at(t + 2, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {4, 8}) DevShots.at(t + k, () -> {
            Vec3 hands = mc.player.position().add(0, 1.5, 0);
            Vec3 g = ClientBossTech.nearestGrip(hands, 3.0);
            Encounter.LOG.info("[Beast] use pressed: onGround {}, y {}, nearest grip {}", mc.player.onGround(), fmt(mc.player.getY() - ground),
                    g == null ? "none" : fmt(g.distanceTo(hands)));
            KeyMapping.click(mc.options.keyUse.getKey());
        });
        DevShots.at(t + 15, () -> serverCheck(mc, (b, p) -> result(what + ": jump + use grabs a grip", p.getVehicle() == b && b.climb().gripOf(p) >= 0,
                "grip " + gripName(b, p) + ", player y " + fmt(p.getY() - ground))));
        return t + 15;
    }

    private static void standUnder(Minecraft mc, String grip) {
        serverCheck(mc, (b, p) -> {
            int i = -1;
            for (int k = 0; k < b.definition().climb().points().size(); k++) if (b.definition().climb().points().get(k).id().equals(grip)) i = k;
            Vec3 g = b.climb().gripWorld(i);
            Vec3 out = new Vec3(g.x - b.getX(), 0, g.z - b.getZ()).normalize();
            Vec3 at = new Vec3(g.x, ground, g.z).add(out.scale(0.8));
            float yaw = (float) Math.toDegrees(Math.atan2(out.x, -out.z));
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, yaw, -25f);
            p.setDeltaMovement(Vec3.ZERO);
            Encounter.LOG.info("[Beast] standing under {} at {} (grip {} , beast yaw {})", grip, p.position(), g, fmt(b.getYRot()));
        });
    }

    /** Three-quarter view of the beast from its front left, the player out of frame to the right; a long lens (fov 30) so the
     *  beast fills about two thirds of the frame without the camera crowding it. */
    private static void wide(Minecraft mc) {
        lens(mc);
        view(mc, new Vec3(-16.0, ground + 5.4, 0.5), new Vec3(0.5, ground + 3.0, 11.0));
    }

    /** Pure side view of the beast's left side (it faces the player, north), wide enough to follow the charge's first strides. */
    private static void side(Minecraft mc) {
        lens(mc);
        view(mc, new Vec3(-17.5, ground + 3.4, 9.5), new Vec3(0.5, ground + 3.1, 9.5));
    }

    private static void lens(Minecraft mc) {
        if (fovBefore < 0) fovBefore = mc.options.fov().get();
        mc.options.fov().set(30);
    }

    private static void view(Minecraft mc, Vec3 eye, Vec3 target) {
        if (camera == null) camera = new Marker(EntityType.MARKER, mc.level);
        mc.gameRenderer.setRenderHand(false);
        Vec3 d = target.subtract(eye);
        camera.moveTo(eye.x, eye.y, eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }

    private static String partName(BossPart bp) {
        BossDefinition def = BossRegistry.get(BEAST).orElse(null);
        Entity e = mc().level.getEntity(bossId);
        if (def == null || !(e instanceof BossEntity b)) return "?";
        for (int i = 0; i < def.parts().size(); i++) if (b.getParts()[i] == bp) return def.parts().get(i).id();
        return "?";
    }

    private static Minecraft mc() { return Minecraft.getInstance(); }

    private static String gripName(BossEntity b, ServerPlayer p) {
        int g = b.climb().gripOf(p);
        return g < 0 ? "none" : b.definition().climb().points().get(g).id();
    }

    private interface Check { void run(BossEntity boss, ServerPlayer player); }

    private static void serverCheck(Minecraft mc, Check check) {
        int id = bossId;
        DevShots.server(mc, (level, p) -> {
            if (level.getEntity(id) instanceof BossEntity b) check.run(b, p);
            else Encounter.LOG.info("[Beast] no behemoth on the server");
        });
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Beast] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
