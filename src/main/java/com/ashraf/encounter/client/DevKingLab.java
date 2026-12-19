package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.Allies;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.core.EncounterItems;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.music.BossMusicRegistry;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * DEV ONLY: the Hollow King lab ({@code -DencounterScenes=king}, part of {@code all}), run by {@link DevShots}. Places the throne hall with
 * {@link Arenas} (as {@code /encounter arena} does), photographs it by day, walks the player in so the King engages and lights the braziers,
 * lets him fight for a few seconds on his own, then takes control (his own abilities calmed, the real ones forced) and walks through
 * all three phases: cleave hit and dodged by walking out (real keys), lunge, slam, guard, a real climb to the crown and a crown hit,
 * the court's summon, the beam in the open and behind a pillar, a pauldron broken by a real hit, the hollow's heart against the torso,
 * night shots in the hall, both combos, Kingsfall jumped (real jump key) and not, then the kill: per-player loot, +150 Light and
 * Shadow, the spawner waiting. Shots {@code encounter_king_*.png}; log lines {@code [King] RESULT}.
 */
final class DevKingLab {
    private DevKingLab() {}

    private static final ResourceLocation KING = Encounter.id("hollow_king");
    private static final ResourceLocation LIGHT = Encounter.id("light_and_shadow");
    private static Marker camera;
    private static volatile double g;   // the nave's standing height (top of the hall floor)
    private static volatile int kingId = -1;
    private static volatile BoundingBox hall;
    private static volatile BossSpawners.Spawner spawner;
    private static volatile int pointsBefore;
    private static final List<String> PLAYER_HITS = new CopyOnWriteArrayList<>();
    private static final List<Float> KING_HITS = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private static void onDamage(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer && e.getSource().getEntity() instanceof BossEntity)
            PLAYER_HITS.add(e.getSource().getMsgId() + " " + fmt(e.getAmount()));
        else if (e.getEntity() instanceof BossEntity && e.getSource().getEntity() instanceof ServerPlayer) KING_HITS.add(e.getAmount());
    }

    static int run(Minecraft mc, int t) {
        if (!listening) {
            NeoForge.EVENT_BUS.addListener(DevKingLab::onDamage);
            listening = true;
        }
        int s = t;
        // ---- the hall by day, the King on his throne, cold braziers ----
        DevShots.at(s, () -> {
            back(mc);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                level.setDayTime(6000);
                g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                p.setGameMode(GameType.SURVIVAL);
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
                p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
                p.getInventory().selected = 0;
                p.teleportTo(level, 0.5, g, 72.5, 180f, 0f);   // outside the King's sight (follow range 48)
                Arenas.Placed placed = Arenas.place(level, KING.withPath("throne_hall"), BlockPos.containing(-15, g - 1, 10), Rotation.NONE);
                hall = placed.box();
                spawner = placed.bosses().isEmpty() ? null : placed.bosses().get(0);
                BossEntity k = spawner == null ? null : (BossEntity) level.getEntity(spawner.liveBoss);
                kingId = k == null ? -1 : k.getId();
                pointsBefore = Factions.points(p, LIGHT);
                Encounter.LOG.info("[King] hall {} spawner {} king {} ground {}", hall, spawner == null ? null : spawner.pos, kingId, g);
                result("the throne hall is 31 x 14 x 40 and places one boss", hall.getXSpan() == 31 && hall.getYSpan() == 14 && hall.getZSpan() == 40
                        && placed.bosses().size() == 1, hall + ", bosses " + placed.bosses().size());
            });
        });
        DevShots.at(s + 30, () -> view(mc, new Vec3(26, g + 24, 78), new Vec3(0, g + 2, 30)));
        DevShots.at(s + 40, () -> DevShots.shot(mc, "king_hall_day_outside"));
        DevShots.at(s + 42, () -> view(mc, new Vec3(0.5, g + 5, 47), new Vec3(0.5, g + 3.5, 15.5)));
        DevShots.at(s + 50, () -> {
            DevShots.shot(mc, "king_hall_day_inside");
            king(mc, (b, p) -> {
                result("the King stands on his throne", b.position().distanceTo(new Vec3(0.5, g + 2, 15.5)) < 0.3 && !b.fight().engaged(), "at " + b.position());
                result("ten cold braziers before the fight", braziers(p.serverLevel(), false) == 10 && braziers(p.serverLevel(), true) == 0, "");
                result("the King's music file is loaded", BossMusicRegistry.get(KING).isPresent(), "errors " + BossMusicRegistry.errors());
            });
        });
        DevShots.at(s + 52, () -> view(mc, new Vec3(8.5, g + 6.5, 22), new Vec3(0.5, g + 4, 15.5)));
        DevShots.at(s + 58, () -> DevShots.shot(mc, "king_throne_day"));
        // ---- the player walks in: he engages and the braziers light ----
        DevShots.at(s + 60, () -> {
            back(mc);
            DevShots.server(mc, (level, p) -> p.teleportTo(level, 0.5, g, 33.5, 180f, 5f));
        });
        // D103: the player he sees in his hall is his target the same tick (vanilla's random target check took up to seconds)
        DevShots.at(s + 70, () -> king(mc, (b, p) -> result("walking in starts the fight within half a second and lights all ten braziers (on_enter)",
                b.fight().engaged() && braziers(p.serverLevel(), true) == 10, "engaged " + b.fight().engaged() + ", lit " + braziers(p.serverLevel(), true))));
        DevShots.at(s + 121, () -> view(mc, new Vec3(-9, g + 8, 40), new Vec3(1, g + 2, 22)));
        DevShots.at(s + 125, () -> DevShots.shot(mc, "king_braziers_lit"));
        DevShots.at(s + 127, () -> back(mc));
        for (int i = 0; i < 4; i++) {   // a few seconds of the real fight, his own choices
            int k = i;
            DevShots.at(s + 130 + 35 * i, () -> DevShots.shot(mc, "king_duel_live_" + (k + 1)));
        }
        DevShots.at(s + 275, () -> king(mc, (b, p) -> Encounter.LOG.info("[King] live duel: hits on the player {}", PLAYER_HITS)));
        // ---- take control: his own abilities calmed, he stands where he is put ----
        DevShots.at(s + 280, () -> king(mc, (b, p) -> {
            b.setDefinition(KING, DevBossTechLab.calm(BossRegistry.get(KING).orElseThrow()));
            b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            // the forced steps stand inside his swing reach: a plain swing landing on top of a forced ability muddies its check
            b.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
            placeKing(b, 0.5, 24.5);
            p.teleportTo(p.serverLevel(), 0.5, g, 28.0, 180f, 10f);
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, b.getBoundingBox().inflate(40), m -> Allies.isMinionOf(b, m))) m.discard();
        }));
        // a leap or lunge he started on his own may still be in flight: put him back once it has landed
        DevShots.at(s + 300, () -> king(mc, (b, p) -> placeKing(b, 0.5, 24.5)));
        int d = s + 305;
        // cleave, standing still in front: hit
        d = forced(mc, d, 0, "cleave", "king_cleave", 0.5, 28.0, true, false);
        // cleave, walking backward out of reach after a 0.25 s reaction: not hit (real keys)
        d = forced(mc, d, 0, "cleave", "king_cleave_dodge", 0.5, 27.6, false, true);
        d = forced(mc, d, 0, "dash", "king_lunge", 0.5, 33.0, true, false);
        DevShots.at(d, () -> king(mc, (b, p) -> placeKing(b, 0.5, 24.5)));
        d = forced(mc, d + 5, 0, "leap", "king_slam", 0.5, 30.0, true, false);
        DevShots.at(d, () -> king(mc, (b, p) -> placeKing(b, 0.5, 24.5)));
        DevShots.at(d + 5, () -> forceType(mc, 0, "shield", 0));
        DevShots.at(d + 18, () -> {
            king(mc, (b, p) -> result("guard: the shield is up", b.fight().shieldTicks() > 0, "shield ticks " + b.fight().shieldTicks()));
            DevShots.shot(mc, "king_guard");
        });
        d = DevKingClimb.run(mc, d + 30);   // a real climb to the crown and a crown hit
        // ---- phase 2: the court ----
        DevShots.at(d, () -> king(mc, (b, p) -> {
            placeKing(b, 0.5, 24.5);
            p.teleportTo(p.serverLevel(), 0.5, g, 31.0, 180f, 5f);
            b.setHealth(b.getMaxHealth() * 0.6F);
        }));
        DevShots.at(d + 2, () -> view(mc, new Vec3(9.5, g + 4.5, 26), new Vec3(0.5, g + 3, 24.5)));
        DevShots.at(d + 10, () -> {
            DevShots.shot(mc, "king_court_enter");
            king(mc, (b, p) -> result("court: phase enter clip and a window without damage", b.phaseId().equals("court") && b.fight().invulnerableTicks() > 0,
                    b.phaseId() + " " + b.action() + " invulnerable " + b.fight().invulnerableTicks()));
        });
        DevShots.at(d + 50, () -> forceType(mc, 1, "summon", 0));
        DevShots.at(d + 66, () -> DevShots.shot(mc, "king_summon_warning"));
        DevShots.at(d + 84, () -> {
            DevShots.shot(mc, "king_summon_court");
            king(mc, (b, p) -> {
                List<Mob> court = p.serverLevel().getEntitiesOfClass(Mob.class, b.getBoundingBox().inflate(10), m -> Allies.isMinionOf(b, m));
                result("summon: two wither skeletons of his court", court.size() == 2 && court.stream().allMatch(m -> m.getType() == EntityType.WITHER_SKELETON),
                        court.stream().map(m -> m.getType().toShortString()).toList().toString());
                court.forEach(Entity::discard);
            });
        });
        d += 90;
        // the beam: in the open (hit) and behind a pillar (not hit)
        DevShots.at(d, () -> king(mc, (b, p) -> placeKing(b, -6.5, 16.5)));
        d = forced(mc, d + 5, 1, "beam", "king_beam_open", 0.5, 27.5, true, false);
        d = forced(mc, d, 1, "beam", "king_beam_pillar", -6.5, 27.5, false, false);
        d = DevKingClimb.pauldron(mc, d);   // a pauldron broken by a real hit
        // ---- phase 3: the hollow ----
        DevShots.at(d, () -> king(mc, (b, p) -> {
            placeKing(b, 0.5, 24.5);
            p.teleportTo(p.serverLevel(), 0.5, g, 30.0, 180f, 5f);
            b.setHealth(b.getMaxHealth() * 0.25F);
        }));
        DevShots.at(d + 2, () -> view(mc, new Vec3(0.5, g + 3.5, 29.5), new Vec3(0.5, g + 3, 24.5)));
        DevShots.at(d + 12, () -> {
            DevShots.shot(mc, "king_hollow_enter");
            king(mc, (b, p) -> result("hollow: the phase starts with its haste (on_enter)", b.phaseId().equals("hollow")
                    && b.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Encounter.id("hollow_haste")) != null, b.phaseId()));
        });
        d = DevKingClimb.heart(mc, d + 70);   // torso, then the open heart, by real hits
        // night in the hall
        DevShots.at(d, () -> DevShots.server(mc, (level, p) -> level.setDayTime(18000)));
        DevShots.at(d + 25, () -> view(mc, new Vec3(0.5, g + 5, 47), new Vec3(0.5, g + 3, 20)));
        DevShots.at(d + 30, () -> DevShots.shot(mc, "king_night_hall"));
        DevShots.at(d + 32, () -> view(mc, new Vec3(0.5, g + 3.2, 28.5), new Vec3(0.5, g + 3, 24.5)));
        DevShots.at(d + 36, () -> DevShots.shot(mc, "king_night_front"));
        DevShots.at(d + 38, () -> back(mc));
        DevShots.at(d + 42, () -> DevShots.shot(mc, "king_night_player"));
        d += 50;
        // the combos and Kingsfall
        int tp = d;   // D101: a side view of the landing mark behind the player, mid-warning
        DevShots.at(tp + 18, () -> view(mc, new Vec3(-3.5, g + 4.5, 38.5), new Vec3(0.5, g, 31.5)));   // after the lab's own warning shot
        DevShots.at(tp + 20, () -> DevShots.shot(mc, "king_teleport_mark"));
        DevShots.at(tp + 21, () -> back(mc));
        d = forced(mc, d, 2, "teleport", "king_combo_teleport", 0.5, 30.0, true, false);
        DevShots.at(d, () -> king(mc, (b, p) -> placeKing(b, 0.5, 24.5)));
        d = forced(mc, d + 5, 2, "dash", "king_combo_lunge", 0.5, 33.0, true, false);
        DevShots.at(d, () -> king(mc, (b, p) -> placeKing(b, 0.5, 24.5)));
        d = forced(mc, d + 5, -1, "shockwave", "king_kingsfall", 0.5, 29.0, true, false);
        d = forced(mc, d, -1, "shockwave", "king_kingsfall_jumped", 0.5, 29.0, false, true);
        // ---- the kill: loot, points, the spawner waits ----
        DevShots.at(d, () -> view(mc, new Vec3(7.5, g + 3.5, 30), new Vec3(0.5, g + 2, 24.5)));
        DevShots.at(d + 3, () -> king(mc, (b, p) -> b.hurt(p.damageSources().playerAttack(p), 1_000_000F)));
        DevShots.at(d + 30, () -> DevShots.shot(mc, "king_death"));
        DevShots.at(d + 120, () -> DevShots.server(mc, (level, p) -> {
            int shards = p.getInventory().countItem(EncounterItems.CROWN_SHARD.get());
            result("per-player loot: a Crown Shard in the inventory", shards >= 1, shards + " shard(s), gold " + p.getInventory().countItem(Items.GOLD_INGOT));
            int pts = Factions.points(p, LIGHT);
            result("+150 Light and Shadow for the King", pts - pointsBefore == 150, pointsBefore + " -> " + pts);
            result("the placed King waits for his respawn", spawner != null && spawner.liveBoss == null, "");
            result("his braziers went out with him (on_death)", braziers(p.serverLevel(), true) == 0 && braziers(p.serverLevel(), false) == 10,
                    "lit " + braziers(p.serverLevel(), true) + ", cold " + braziers(p.serverLevel(), false));
            int slot = p.getInventory().findSlotMatchingItem(new ItemStack(EncounterItems.CROWN_SHARD.get()));
            if (slot >= 0 && slot < 9) p.getInventory().selected = slot;
            else if (slot >= 0) {
                p.getInventory().setItem(1, p.getInventory().getItem(slot).copy());
                p.getInventory().removeItemNoUpdate(slot);
                p.getInventory().selected = 1;
            }
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(p.getInventory().selected));
            p.containerMenu.broadcastChanges();
            level.setDayTime(6000);
        }));
        DevShots.at(d + 125, () -> {
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
        });
        DevShots.at(d + 150, () -> DevShots.shot(mc, "king_crown_shard"));
        return d + 160;
    }

    /**
     * Forces ability {@code type} of phase {@code phase} (-1: Kingsfall, the hollow combo's last follow-up) at the player standing at
     * ({@code px}, {@code pz}) facing the King, with shots at the warning and the hit. {@code expectHit}: the result line expects a hit
     * (true) or none (false). {@code dodge}: a cleave is walked out of (back key after 5 ticks) and Kingsfall jumped (jump key 8 ticks
     * before it lands), with the camera on the player so the client really moves it.
     */
    private static int forced(Minecraft mc, int t, int phase, String type, String shot, double px, double pz, boolean expectHit, boolean dodge) {
        AbilityDef a = ability(phase, type);
        int tele = a == null ? 20 : a.telegraph();
        int total = a == null ? 40 : tele + a.then().stream().mapToInt(f -> f.telegraph() + 2).sum() + (type.equals("leap") ? 25 : 0);   // a leap lands about 20 ticks after it jumps
        DevShots.at(t, () -> {
            if (dodge) back(mc);
            else view(mc, new Vec3(px + 9, g + 6, pz - 2), new Vec3(px - 2, g + 1, pz - 3));
            king(mc, (b, p) -> {
                p.teleportTo(p.serverLevel(), px, g, pz, yawTo(px, pz, b.getX(), b.getZ()), 10f);
                p.setDeltaMovement(Vec3.ZERO);
            });
        });
        DevShots.at(t + 8, () -> {
            PLAYER_HITS.clear();
            forceType(mc, phase, type, 0);
        });
        if (dodge && type.equals("cleave")) {
            DevShots.at(t + 14, () -> mc.options.keyDown.setDown(true));   // 0.25 s to react after the warning shows (t + 9)
            DevShots.at(t + 8 + tele + 4, () -> mc.options.keyDown.setDown(false));
        }
        if (dodge && type.equals("shockwave")) {
            DevShots.at(t + 8 + tele - 7, () -> mc.options.keyJump.setDown(true));
            DevShots.at(t + 8 + tele - 5, () -> mc.options.keyJump.setDown(false));
        }
        DevShots.at(t + 9 + tele / 2, () -> DevShots.shot(mc, shot + "_warning"));
        DevShots.at(t + 10 + tele, () -> DevShots.shot(mc, shot + "_hit"));
        if (total > tele) DevShots.at(t + 10 + total - 6, () -> DevShots.shot(mc, shot + "_end"));
        DevShots.at(t + 16 + total, () -> {
            boolean hit = !PLAYER_HITS.isEmpty();
            result(shot + (expectHit ? ": the player is hit" : ": the player is not hit"), hit == expectHit, "hits " + PLAYER_HITS);
        });
        return t + 30 + total;
    }

    static AbilityDef ability(int phase, String type) {
        BossDefinition d = BossRegistry.get(KING).orElseThrow();
        if (phase < 0) {   // Kingsfall: the last follow-up of the hollow's teleport combo
            for (AbilityDef a : d.phases().get(2).abilities()) if (!a.then().isEmpty()) return a.then().get(a.then().size() - 1);
            return null;
        }
        return d.phases().get(phase).abilities().stream().filter(x -> x.type().equals(type)).findFirst().orElse(null);
    }

    static void forceType(Minecraft mc, int phase, String type, int unused) {
        king(mc, (b, p) -> {
            AbilityDef a = ability(phase, type);
            if (a == null) {
                result("the King has a " + type + " in phase " + phase, false, "");
                return;
            }
            b.fight().force(a, p, p.serverLevel());
            Encounter.LOG.info("[King] forced {} (phase {})", type, phase);
        });
    }

    /** Puts the King at ({@code x}, {@code z}) on the nave floor, standing still. */
    static void placeKing(BossEntity b, double x, double z) {
        b.teleportTo(x, g, z);
        b.setDeltaMovement(Vec3.ZERO);
        b.getNavigation().stop();
    }

    static float yawTo(double fx, double fz, double tx, double tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - fx), tz - fz));
    }

    private static int braziers(ServerLevel level, boolean lit) {
        BoundingBox h = hall;
        if (h == null) return -1;
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(h.minX(), h.minY(), h.minZ(), h.maxX(), h.maxY(), h.maxZ())) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.SOUL_CAMPFIRE) && s.getValue(CampfireBlock.LIT) == lit) n++;
        }
        return n;
    }

    static double ground() { return g; }

    static List<Float> kingHits() { return KING_HITS; }

    static int kingId() { return kingId; }

    /** Camera at {@code eye} looking at {@code target} (the player is then not simulated: no moves while it is on). */
    static void view(Minecraft mc, Vec3 eye, Vec3 target) {
        if (camera == null || camera.level() != mc.level) camera = new Marker(EntityType.MARKER, mc.level);
        mc.gameRenderer.setRenderHand(false);
        Vec3 d = target.subtract(eye);
        camera.moveTo(eye.x, eye.y, eye.z, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }

    /** The player's own third-person view. */
    static void back(Minecraft mc) {
        DevShots.unlook(mc);
        mc.gameRenderer.setRenderHand(true);
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    interface Check { void run(BossEntity king, ServerPlayer player); }

    static void king(Minecraft mc, Check check) {
        int id = kingId;
        DevShots.server(mc, (level, p) -> {
            if (level.getEntity(id) instanceof BossEntity b) check.run(b, p);
            else Encounter.LOG.info("[King] no King on the server");
        });
    }

    /** The King's hitbox part {@code id} on the client, or null. */
    static BossPart clientPart(Minecraft mc, String id) {
        BossDefinition def = BossRegistry.get(KING).orElse(null);   // one JVM: the client can read the registry
        if (def == null || !(mc.level.getEntity(kingId) instanceof BossEntity b)) return null;
        for (int i = 0; i < def.parts().size(); i++) if (def.parts().get(i).id().equals(id)) return (BossPart) b.getParts()[i];
        return null;
    }

    /** Points the player's view at part {@code id} (centre plus {@code up}), as the mouse would; true when the crosshair then picks it. */
    static void aim(Minecraft mc, String id, double up) {
        BossPart part = clientPart(mc, id);
        if (part == null || mc.player == null) return;
        Vec3 c = part.getBoundingBox().getCenter().add(0, up, 0);
        Vec3 d = c.subtract(mc.player.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
        mc.player.setYHeadRot(yaw);
    }

    /** A real attack on part {@code id}: aim, check the crosshair picks it, attack; returns nothing, the damage arrives in {@link #kingHits}. */
    static void attack(Minecraft mc, String id, double up, String what) {
        aim(mc, id, up);
        mc.gameRenderer.pick(1.0F);
        Entity picked = mc.crosshairPickEntity;
        BossPart want = clientPart(mc, id);
        boolean ok = picked != null && picked == want;
        Encounter.LOG.info("[King] {}: crosshair on {}: {}", what, id, picked instanceof BossPart bp ? "part slot " + bp.slot : String.valueOf(picked));
        if (!ok) {
            result(what + ": the crosshair picks the " + id, false, "picked " + picked);
            return;
        }
        KING_HITS.clear();
        mc.gameMode.attack(mc.player, picked);
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    static AABB around(BossEntity b, double r) { return b.getBoundingBox().inflate(r); }

    static String fmt(double v) {
        return String.format("%.2f", v);
    }

    static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[King] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }

    static void press(KeyMapping key) { KeyMapping.click(key.getKey()); }
}
