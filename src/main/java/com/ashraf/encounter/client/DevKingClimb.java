package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.climb.Climbing;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * DEV ONLY: the parts of {@link DevKingLab} that use the King's body with real keys: the climb up his back to the crown and a crown hit,
 * a pauldron broken by a real hit in the court, and the torso against the open heart in the hollow. Log lines {@code [King] RESULT}.
 */
final class DevKingClimb {
    private DevKingClimb() {}

    private static volatile int gripBefore = -1;
    private static volatile String gripName = "none";

    /** A real climb (jump + use, forward hops) to the crown grip, a crown hit from there, and sneak to let go. */
    static int run(Minecraft mc, int t) {
        DevShots.at(t, () -> DevKingLab.king(mc, (b, p) -> {
            DevKingLab.placeKing(b, 0.5, 24.5);
            // square him up: a guard still held, or a turn toward the player, moves the back grip off the spot we jump from
            b.animator().stop();
            b.setYRot(0f); b.setYBodyRot(0f); b.setYHeadRot(0f);
            Climbing.setStamina(p, b.definition().climb(), 100);
        }));
        DevShots.at(t + 6, () -> DevKingLab.king(mc, (b, p) -> { b.setYRot(0f); b.setYBodyRot(0f); b.setYHeadRot(0f); }));
        DevShots.at(t + 2, () -> DevKingLab.back(mc));
        DevShots.at(t + 10, () -> standBehind(mc));
        DevShots.at(t + 12, () -> mc.options.keyJump.setDown(true));
        DevShots.at(t + 14, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {16, 20}) DevShots.at(t + k, () -> KeyMapping.click(mc.options.keyUse.getKey()));
        DevShots.at(t + 27, () -> DevKingLab.king(mc, (b, p) -> {
            DevKingLab.result("climb: jump + use grabs the King's back", p.getVehicle() == b && b.climb().gripOf(p) >= 0, "grip " + grip(b, p));
        }));
        DevShots.at(t + 28, () -> DevShots.shot(mc, "king_climb_grab"));
        int h = t + 32;
        for (int i = 0; i < 6; i++) {   // forward hops up: back_low, back_mid, back_high, a shoulder, the crown
            int at = h + 14 * i;
            DevShots.at(at, () -> DevKingLab.king(mc, (b, p) -> gripName = grip(b, p)));
            DevShots.at(at + 1, () -> {
                if (!gripName.equals("crown")) mc.options.keyUp.setDown(true);
            });
            DevShots.at(at + 5, () -> mc.options.keyUp.setDown(false));
            if (i == 2) DevShots.at(at + 12, () -> DevShots.shot(mc, "king_climb_back"));
        }
        int c = h + 14 * 6;
        DevShots.at(c, () -> DevKingLab.king(mc, (b, p) -> {
            gripName = grip(b, p);
            DevKingLab.result("climb: forward hops reach the crown grip", gripName.equals("crown"), "grip " + gripName + ", stamina " + DevKingLab.fmt(Climbing.staminaFraction(p)));
        }));
        DevShots.at(c + 2, () -> DevShots.shot(mc, "king_climb_crown"));
        DevShots.at(c + 4, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        DevShots.at(c + 8, () -> DevKingLab.attack(mc, "crown", 0, "crown hit"));
        DevShots.at(c + 9, () -> DevShots.shot(mc, "king_crown_hit"));
        DevShots.at(c + 14, () -> {
            float got = DevKingLab.kingHits().isEmpty() ? 0 : DevKingLab.kingHits().get(0);
            // a diamond sword's 7 times the crown's 2.5: the event sees the amount after the part multiplier
            Encounter.LOG.info("[King] crown hit amounts {}", DevKingLab.kingHits());
            DevKingLab.king(mc, (b, p) -> DevKingLab.result("the crown takes a real hit from a climber", !DevKingLab.kingHits().isEmpty() && b.getHealth() < b.getMaxHealth(),
                    "hits " + DevKingLab.kingHits() + ", health " + DevKingLab.fmt(b.getHealth()) + "/" + DevKingLab.fmt(b.getMaxHealth()) + ", first " + got));
        });
        DevShots.at(c + 16, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        DevShots.at(c + 20, () -> mc.options.keyShift.setDown(true));
        DevShots.at(c + 26, () -> mc.options.keyShift.setDown(false));
        DevShots.at(c + 40, () -> DevKingLab.king(mc, (b, p) -> {
            DevKingLab.result("sneak lets go of the King", p.getVehicle() == null, "vehicle " + p.getVehicle());
            b.setHealth(b.getMaxHealth());
        }));
        return c + 45;
    }

    /** Court: a pauldron worn down on the server to 5 hp short of breaking, then broken by a real hit from the ground at his side. */
    static int pauldron(Minecraft mc, int t) {
        DevShots.at(t, () -> DevKingLab.king(mc, (b, p) -> {
            DevKingLab.placeKing(b, 0.5, 24.5);
            b.setYRot(0);
            b.setYBodyRot(0);
            b.setYHeadRot(0);
            p.teleportTo(p.serverLevel(), -3.3, DevKingLab.ground(), 24.5, -90f, -35f);   // at his right side: from the front his forearm covers the pauldron
            BossPart part = serverPart(b, "right_pauldron");
            if (part != null) {
                part.hurt(p.damageSources().magic(), 85F);
                b.invulnerableTime = 0;
            }
        }));
        DevShots.at(t + 2, () -> DevKingLab.back(mc));
        DevShots.at(t + 4, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        // he turns his head and body toward a player at his side within a second, and then his forearm covers the pauldron: hold him
        for (int k = 1; k < 20; k++) DevShots.at(t + k, () -> DevKingLab.king(mc, (b, p) -> { b.setYRot(0); b.setYBodyRot(0); b.setYHeadRot(0); }));
        DevShots.at(t + 20, () -> DevKingLab.attack(mc, "right_pauldron", 0.2, "pauldron hit"));
        DevShots.at(t + 22, () -> DevShots.shot(mc, "king_pauldron_break"));
        DevShots.at(t + 26, () -> DevKingLab.king(mc, (b, p) -> {
            int slot = slot(b, "right_pauldron");
            var slow = b.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Encounter.id("part_break_slow"));
            DevKingLab.result("a real hit breaks the right pauldron and slows him", slot >= 0 && b.partBroken(slot) && slow != null,
                    "broken " + (slot >= 0 && b.partBroken(slot)) + ", slow " + (slow == null ? "none" : DevKingLab.fmt(slow.amount())) + ", hits " + DevKingLab.kingHits());
        }));
        DevShots.at(t + 28, () -> DevKingLab.view(mc, new Vec3(-6.5, DevKingLab.ground() + 5, 30), new Vec3(0.5, DevKingLab.ground() + 3.5, 24.5)));
        DevShots.at(t + 34, () -> DevShots.shot(mc, "king_pauldron_broken"));
        DevShots.at(t + 36, () -> DevKingLab.back(mc));
        return t + 40;
    }

    /** Hollow: a real torso hit, then a real heart hit, both from the front; the heart is worth three times the torso. */
    static int heart(Minecraft mc, int t) {
        float[] hp = new float[3];   // health before the torso hit, torso loss, health before the heart hit
        DevShots.at(t, () -> DevKingLab.king(mc, (b, p) -> {
            DevKingLab.placeKing(b, 0.5, 24.5);
            b.setYRot(0);
            b.setYBodyRot(0);
            b.setYHeadRot(0);
            p.teleportTo(p.serverLevel(), 0.5, DevKingLab.ground(), 27.3, 180f, -30f);
            hp[0] = b.getHealth();
        }));
        DevShots.at(t + 2, () -> DevKingLab.back(mc));
        DevShots.at(t + 4, () -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        DevShots.at(t + 20, () -> DevKingLab.attack(mc, "torso", -0.3, "torso hit"));
        DevShots.at(t + 24, () -> DevKingLab.king(mc, (b, p) -> {
            hp[1] = hp[0] - b.getHealth();
            b.invulnerableTime = 0;
        }));
        DevShots.at(t + 45, () -> DevKingLab.king(mc, (b, p) -> hp[2] = b.getHealth()));
        DevShots.at(t + 46, () -> DevKingLab.attack(mc, "heart", 0, "heart hit"));
        DevShots.at(t + 47, () -> DevShots.shot(mc, "king_heart_hit"));
        DevShots.at(t + 50, () -> DevKingLab.king(mc, (b, p) -> {
            float torsoLoss = hp[1];
            float heartLoss = hp[2] - b.getHealth();
            // armour 8 makes damage less than linear, so ask for at least twice the torso, not exactly three times
            DevKingLab.result("hollow: the open heart takes far more than the torso", torsoLoss > 0 && heartLoss > 2 * torsoLoss,
                    "torso " + DevKingLab.fmt(torsoLoss) + ", heart " + DevKingLab.fmt(heartLoss));
        }));
        DevShots.at(t + 52, () -> DevKingLab.view(mc, new Vec3(4.5, DevKingLab.ground() + 3.5, 28.5), new Vec3(0.5, DevKingLab.ground() + 2.8, 24.5)));
        DevShots.at(t + 56, () -> DevShots.shot(mc, "king_heart_open"));
        DevShots.at(t + 58, () -> DevKingLab.back(mc));
        return t + 62;
    }

    /** Puts the player on the ground behind the King under his lowest back grip, facing him. */
    private static void standBehind(Minecraft mc) {
        DevKingLab.king(mc, (b, p) -> {
            Vec3 g = b.climb().gripWorld(0);
            if (g == null) return;
            Vec3 out = new Vec3(g.x - b.getX(), 0, g.z - b.getZ());
            out = out.lengthSqr() < 1e-4 ? new Vec3(0, 0, -1) : out.normalize();
            Vec3 at = new Vec3(g.x, DevKingLab.ground(), g.z).add(out.scale(0.7));
            float yaw = (float) Math.toDegrees(Math.atan2(out.x, -out.z));
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, yaw, -20f);
            p.setDeltaMovement(Vec3.ZERO);
            Encounter.LOG.info("[King] standing under the back grip at {} (grip y {})", p.position(), DevKingLab.fmt(g.y - DevKingLab.ground()));
        });
    }

    private static String grip(BossEntity b, ServerPlayer p) {
        int g = b.climb().gripOf(p);
        return g < 0 ? "none" : b.definition().climb().points().get(g).id();
    }

    private static int slot(BossEntity b, String id) {
        BossDefinition d = b.definition();
        for (int i = 0; i < d.parts().size(); i++) if (d.parts().get(i).id().equals(id)) return i;
        return -1;
    }

    private static BossPart serverPart(BossEntity b, String id) {
        int s = slot(b, id);
        return s < 0 ? null : (BossPart) b.getParts()[s];
    }
}
