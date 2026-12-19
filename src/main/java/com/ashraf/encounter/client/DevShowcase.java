package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.core.EncounterEntities;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * DEV ONLY: the 0.7 showcase ({@code -DencounterScenes=showcase}; not part of {@code all}), run by {@link DevShots} and made to be
 * recorded: all five bosses, each with an intro shot, its signature attacks forced on cue (their real JSON abilities, the boss's own
 * choice calmed), a phase change, and for the big three a weak point or a climb. Order: the Hollow King in his throne hall, the Ash
 * Warg and the Gravewarden at night (their glow, the night check), the Ironhide Behemoth with a real climb, then Vaelith, ending on
 * her air death.
 *
 * <p>The camera is a {@link Marker} moved every tick with its previous position and rotation kept as the "old" values, so the
 * renderer interpolates between ticks: dollies and orbits are smooth at any frame rate (the labs' {@code moveTo} snaps at 20 Hz).
 * Long lenses (fov 30 to 40), low angles. Every beat logs {@code [Show] CUE <name> <epoch ms>}; a 1 s black mark at the start
 * (the camera inside a box of black concrete) ties the log's clock to the recording. Log lines {@code [Show] RESULT}.
 */
final class DevShowcase {
    private DevShowcase() {}

    private static final ResourceLocation KING = Encounter.id("hollow_king");
    private static final ResourceLocation WARG = Encounter.id("ash_warg");
    private static final ResourceLocation WARDEN = Encounter.id("gravewarden");
    private static final ResourceLocation BEAST = Encounter.id("ironhide_behemoth");
    private static final ResourceLocation WYRM = Encounter.id("storm_wyrm");

    private static Marker cam;
    private static boolean cut = true;
    private static volatile int bossId = -1;
    private static volatile double g;         // the current site's ground (or the hall's floor)
    private static volatile double ox;        // the current site's x
    private static Shot shot;
    private static int shotStart;
    private static int fovBefore = -1;

    /** A camera move: the eye and the point it looks at, u in 0..1 over the shot (b = the boss on the client, may be null). */
    private interface Shot { Vec3[] at(double u, Entity b); }

    private static int shotLen = 1;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            fovBefore = mc.options.fov().get();
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            mc.gameRenderer.setRenderHand(false);
            mc.options.hideGui = true;
            Encounter.LOG.info("[Show] ready {}", System.currentTimeMillis());
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                level.setDayTime(6000);
                level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, level.getServer());
                gear(p);
                double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, -60) + 40;
                for (int dx = -2; dx <= 2; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
                    if (Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) == 2)
                        level.setBlockAndUpdate(BlockPos.containing(0.5 + dx, y + dy, -60.5 + dz), Blocks.BLACK_CONCRETE.defaultBlockState());
                g = y;
            });
        });
        int end = s + 3000;
        for (int k = s + 1; k < end; k++) {
            int tick = k;
            DevShots.at(k, () -> frame(mc, tick));
        }
        // ---- the mark: 1 s of black (the camera in the box), then the show ----
        DevShots.at(s + 1, () -> mc.options.gamma().set(1.0));   // "Bright": the night shots stay readable, the glow still shows
        DevShots.at(s + 60, () -> { lens(mc, 70); set(s + 60, 20, (u, b) -> new Vec3[] {new Vec3(0.5, g, -60.5), new Vec3(0.5, g, -61.5)}); cue("mark"); });
        DevShots.at(s + 80, () -> cue("mark_end"));
        int k0 = king(mc, s + 82);
        int w0 = warg(mc, k0);
        int g0 = warden(mc, w0);
        int b0 = behemoth(mc, g0);
        int v0 = wyrm(mc, b0);
        DevShots.at(v0, () -> {
            cue("end");
            shot = null;
            if (fovBefore > 0) mc.options.fov().set(fovBefore);
            mc.options.gamma().set(0.5);
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
            mc.options.hideGui = false;
        });
        return Math.max(v0 + 4, end);
    }

    /** {@code -DencounterScenes=nightcheck} (C139): the Ash Warg and the Gravewarden side by side at midnight, default brightness
     *  (gamma 0.5, what most players use), screenshots at 6 and 12 blocks, from the side and in three-quarter. */
    static int nightCheck(Minecraft mc, int t) {
        DevShots.at(t, () -> {
            fovBefore = mc.options.fov().get();
            mc.options.gamma().set(0.5);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            mc.gameRenderer.setRenderHand(false);
            mc.options.hideGui = true;
            DevShots.server(mc, (level, p) -> {
                site(level, p, 60, WARG, 12.5, -6.0, 18000);
                p.teleportTo(level, 63.0, g, -6.0, 0f, 5f);
                BossEntity w = EncounterEntities.BOSS.get().create(level);
                w.moveTo(64.5, g, 20.5, 180f, 0);   // behind the Warg and to its side: neither hides the other
                w.setDefinition(WARDEN, DevBossTechLab.calm(BossRegistry.get(WARDEN).orElseThrow()));
                w.setYBodyRot(180f);
                w.setYHeadRot(180f);
                level.addFreshEntity(w);
                w.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            });
        });
        int k = t + 40;
        String[] names = {"night_side_6", "night_side_12", "night_front_12"};
        Vec3[][] views = {{new Vec3(52.5, 0, 12.5), new Vec3(60, 2, 12.5)}, {new Vec3(46.5, 0, 12.5), new Vec3(60, 2, 12.5)},
                {new Vec3(66.5, 0, 2.0), new Vec3(58.5, 2, 12.5)}};
        for (int i = 0; i < names.length; i++) {
            int n = i;
            DevShots.at(k + 30 * n, () -> {
                lens(mc, 70);
                Vec3 e = views[n][0].add(0, g + 1.6, 0), at = views[n][1].add(0, g, 0);
                set(k + 30 * n, 30, (u, b) -> new Vec3[] {e, at});
            });
            DevShots.at(k + 30 * n + 20, () -> DevShots.shot(mc, names[n]));
        }
        for (int i = t + 1; i < k + 100; i++) {
            int tick = i;
            DevShots.at(i, () -> frame(mc, tick));
        }
        DevShots.at(k + 100, () -> {
            shot = null;
            if (fovBefore > 0) mc.options.fov().set(fovBefore);
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
            mc.options.hideGui = false;
        });
        return k + 104;
    }

    /** {@code -DencounterScenes=nightcheck2} (C140): the three flagships one at a time at midnight on open ground, default
     *  brightness, side at 6 and 12 blocks and front at 12 (from the boss's middle); then the King in his hall at night, engaged
     *  (on_enter lights the braziers) and calmed, from the nave. Shots {@code encounter_night2_<boss>_<view>.png}. */
    static int nightCheckFlagships(Minecraft mc, int t) {
        DevShots.at(t, () -> {
            fovBefore = mc.options.fov().get();
            mc.options.gamma().set(0.5);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            mc.gameRenderer.setRenderHand(false);
            mc.options.hideGui = true;
        });
        ResourceLocation[] ids = {BEAST, WYRM, KING};
        String[] tags = {"behemoth", "vaelith", "king"};
        int k = t + 2;
        for (int i = 0; i < ids.length; i++) {
            ResourceLocation id = ids[i];
            String tag = tags[i];
            double sx = 60 + 40 * i;
            DevShots.at(k, () -> DevShots.server(mc, (level, p) -> {
                site(level, p, sx, id, 12.5, -10.0, 18000);
                p.setGameMode(GameType.CREATIVE);   // not a target: they stand calm, Vaelith stays perched
                if (level.getEntity(bossId) instanceof BossEntity b) b.setNoAi(true);   // a still check: it keeps facing the front camera
            }));
            String[] views = {"side_6", "side_12", "front_12"};
            for (int v = 0; v < 3; v++) {
                int n = v, at0 = k + 40 + 30 * v;
                DevShots.at(at0, () -> {
                    lens(mc, 70);
                    Entity b = mc.level.getEntity(bossId);
                    double mid = b == null ? 1.5 : b.getBbHeight() * 0.5;
                    Vec3 c = new Vec3(sx + 0.5, g + mid, 12.5);
                    Vec3 e = n == 0 ? new Vec3(sx + 0.5 - 6, g + 1.6, 12.5) : n == 1 ? new Vec3(sx + 0.5 - 12, g + 1.6, 12.5)
                            : new Vec3(sx + 0.5, g + 1.6, 0.5);
                    set(at0, 30, (u, bb) -> new Vec3[] {e, c});
                });
                DevShots.at(at0 + 20, () -> DevShots.shot(mc, "night2_" + tag + "_" + views[n]));
            }
            k += 40 + 90 + 4;
        }
        // the King at home: his hall at night, engaged so the braziers burn, calmed so he stands
        int h = k;
        DevShots.at(h, () -> DevShots.server(mc, (level, p) -> {
            DevShots.clearWorld(level);
            level.setDayTime(18000);
            g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(level, 0.5, g, 40.5, 180f, 0f);
            Arenas.Placed placed = Arenas.place(level, KING.withPath("throne_hall"), BlockPos.containing(-15, g - 1, 10), Rotation.NONE);
            BossSpawners.Spawner sp = placed.bosses().isEmpty() ? null : placed.bosses().get(0);
            Entity e = sp == null || sp.liveBoss == null ? null : level.getEntity(sp.liveBoss);
            bossId = e == null ? -1 : e.getId();
            if (e instanceof BossEntity b) {
                b.fight().engage();
                b.setDefinition(KING, DevBossTechLab.calm(BossRegistry.get(KING).orElseThrow()));
                b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            }
            result("the King in his hall", e instanceof BossEntity, "id " + bossId);
        }));
        String[] hv = {"hall_nave_12", "hall_throne_6"};
        Vec3[][] hp = {{new Vec3(0.5, 1.6, 28), new Vec3(0.5, 4.0, 15.5)}, {new Vec3(3.5, 1.6, 21.5), new Vec3(0.5, 4.0, 15.5)}};
        for (int v = 0; v < 2; v++) {
            int n = v, at0 = h + 40 + 30 * v;
            DevShots.at(at0, () -> {
                lens(mc, 70);
                Vec3 e = hp[n][0].add(0, g, 0), c = hp[n][1].add(0, g, 0);
                set(at0, 30, (u, bb) -> new Vec3[] {e, c});
            });
            DevShots.at(at0 + 20, () -> DevShots.shot(mc, "night2_king_" + hv[n]));
        }
        int end = h + 40 + 60 + 4;
        for (int i = t + 1; i < end; i++) {
            int tick = i;
            DevShots.at(i, () -> frame(mc, tick));
        }
        DevShots.at(end, () -> {
            shot = null;
            if (fovBefore > 0) mc.options.fov().set(fovBefore);
            DevShots.unlook(mc);
            mc.gameRenderer.setRenderHand(true);
            mc.options.hideGui = false;
        });
        return end + 4;
    }

    // ================================================================ the Hollow King, in his throne hall
    private static int king(Minecraft mc, int k) {
        DevShots.at(k, () -> DevShots.server(mc, (level, p) -> {
            DevShots.clearWorld(level);
            level.setDayTime(6000);
            ox = 0;
            g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(level, 0.5, g, 72.5, 180f, 0f);   // outside his sight until the walk-in
            Arenas.Placed placed = Arenas.place(level, KING.withPath("throne_hall"), BlockPos.containing(-15, g - 1, 10), Rotation.NONE);
            BossSpawners.Spawner sp = placed.bosses().isEmpty() ? null : placed.bosses().get(0);
            Entity e = sp == null || sp.liveBoss == null ? null : level.getEntity(sp.liveBoss);
            bossId = e == null ? -1 : e.getId();
            result("the King is on his throne", e instanceof BossEntity, "id " + bossId);
        }));
        // intro: a low dolly up the nave to the throne, then a slow orbit of the seated King
        DevShots.at(k + 10, () -> {
            lens(mc, 34);
            set(k + 10, 110, (u, b) -> new Vec3[] {new Vec3(0.5, g + 1.6 + 0.4 * u, Mth.lerp(ease(u), 43, 30)), new Vec3(0.5, g + 5.5, 15.5)});
            cue("king_intro");
        });
        DevShots.at(k + 120, () -> set(k + 120, 70, (u, b) -> orbitS(new Vec3(0.5, g + 2.0, 15.5), 7.5, g + 2.2, -28 + 46 * ease(u), g + 5.6)));
        // the player walks in: he engages (D103), the braziers light; then he is ours (calmed, still) and forced
        DevShots.at(k + 190, () -> {
            onKing(mc, (b, p) -> p.teleportTo(p.serverLevel(), 0.5, g, 33.5, 180f, 5f));
            lens(mc, 36);
            set(k + 190, 50, (u, b) -> new Vec3[] {new Vec3(3.0, g + 1.1, 41.5 - 2 * u), new Vec3(0.5, g + 4.0, 20.0)});
            cue("king_engage");
        });
        DevShots.at(k + 238, () -> onKing(mc, (b, p) -> {
            b.setDefinition(KING, DevBossTechLab.calm(BossRegistry.get(KING).orElseThrow()));
            calmHere(b, 0.5, 24.5, 0f);
            p.teleportTo(p.serverLevel(), 0.5, g, 29.5, 180f, 5f);
        }));
        int a = k + 242;
        a = force(mc, a, KING, 0, x -> x.type().equals("cleave"), 52, "king_cleave",
                (u, b) -> new Vec3[] {new Vec3(4.2 - 0.8 * u, g + 1.2, 33.5), new Vec3(0.5, g + 3.8, 25.0)});
        DevShots.at(a, () -> onKing(mc, (b, p) -> calmHere(b, 0.5, 24.5, 0f)));
        a = force(mc, a + 2, KING, 0, x -> x.type().equals("leap"), 70, "king_slam",
                (u, b) -> new Vec3[] {new Vec3(-4.0, g + 0.9, 36.5 - u), new Vec3(0.5, g + 3.4, 26.0)});
        // the court: his phase entry, the beam
        int ct = a;
        DevShots.at(ct, () -> onKing(mc, (b, p) -> {
            calmHere(b, 0.5, 24.5, 0f);
            p.teleportTo(p.serverLevel(), 0.5, g, 31.5, 180f, 5f);
            b.setHealth(b.getMaxHealth() * 0.6F);
        }));
        DevShots.at(ct + 1, () -> {
            set(ct + 1, 66, (u, b) -> new Vec3[] {new Vec3(0.5 + 2 * u, g + 1.1, 32.5 - 3 * ease(u)), new Vec3(0.5, g + 5.2, 24.5)});
            cue("king_court");
        });
        int c0 = ct + 68;
        int c = force(mc, c0, KING, 1, x -> x.type().equals("beam"), 74, "king_beam",
                (u, b) -> new Vec3[] {new Vec3(4.5, g + 6.0, 19.0 + u), new Vec3(0.5, g + 2.0, 31.0)});
        // the hollow: the phase entry, the open heart struck, Kingsfall
        int hl = c;
        DevShots.at(hl, () -> onKing(mc, (b, p) -> {
            calmHere(b, 0.5, 24.5, 0f);
            b.setHealth(b.getMaxHealth() * 0.25F);
        }));
        DevShots.at(hl + 1, () -> {
            set(hl + 1, 70, (u, b) -> orbitS(new Vec3(0.5, g, 24.5), 6.5, g + 1.1, 30 - 50 * ease(u), g + 4.6));
            cue("king_hollow");
        });
        int h = hl + 72;
        DevShots.at(h, () -> {
            onKing(mc, (b, p) -> p.teleportTo(p.serverLevel(), 1.2, g, 27.0, 175f, -20f));
            lens(mc, 32);
            set(h, 56, (u, b) -> new Vec3[] {new Vec3(3.6 - u, g + 2.4, 28.6), new Vec3(0.5, g + 2.9, 24.5)});
            cue("king_heart");
        });
        for (int i = 0; i < 2; i++) DevShots.at(h + 12 + 20 * i, () -> onKing(mc, (b, p) -> strike(b, p, "heart")));
        int f = h + 58;
        DevShots.at(f, () -> onKing(mc, (b, p) -> {
            calmHere(b, 0.5, 24.5, 0f);
            p.teleportTo(p.serverLevel(), 0.5, g, 30.0, 180f, 5f);
        }));
        f = force(mc, f + 2, KING, -1, null, 84, "king_kingsfall",
                (u, b) -> new Vec3[] {new Vec3(3.8 - u, g + 0.8, 38.5), new Vec3(0.5, g + 3.2, 26.0)});
        return f;
    }

    // ================================================================ the Ash Warg, at night
    private static int warg(Minecraft mc, int w) {
        DevShots.at(w, () -> DevShots.server(mc, (level, p) -> site(level, p, 60, WARG, 12.5, 4.5, 18000)));
        DevShots.at(w + 40, () -> {
            lens(mc, 32);
            set(w + 40, 76, (u, b) -> orbit(new Vec3(ox + 0.5, g, 12.5), 4.6, g + 0.7, -45 + 55 * ease(u), g + 1.8));
            cue("warg_intro");
        });
        int a = force(mc, w + 118, WARG, 0, x -> x.type().equals("effect"), 70, "warg_howl",
                (u, b) -> new Vec3[] {new Vec3(ox - 4.5, g + 0.6, 9.0 + u), new Vec3(ox + 0.5, g + 2.0, 12.0)});
        DevShots.at(a, () -> boss(mc, (b, p) -> calmHere(b, ox + 0.5, 12.5, 180f)));
        a = force(mc, a + 2, WARG, 0, x -> x.type().equals("leap"), 52, "warg_pounce",
                (u, b) -> new Vec3[] {new Vec3(ox - 8.0, g + 1.2, 8.5), new Vec3(ox + 0.5, g + 1.2, 8.5)});
        int f = a;
        DevShots.at(f, () -> boss(mc, (b, p) -> {
            calmHere(b, ox + 0.5, 12.5, 180f);
            p.teleportTo(p.serverLevel(), ox + 3.0, g, 4.5, 0f, 5f);
            b.setHealth(b.getMaxHealth() * 0.35F);
        }));
        DevShots.at(f + 1, () -> {
            set(f + 1, 50, (u, b) -> new Vec3[] {new Vec3(ox - 1.5, g + 0.5, 7.0 + u), new Vec3(ox + 0.5, g + 1.6, 12.5)});
            cue("warg_frenzy");
        });
        int f2 = force(mc, f + 52, WARG, 1, x -> x.type().equals("leap"), 52, "warg_pounce2",
                (u, b) -> new Vec3[] {new Vec3(ox + 6.5, g + 0.9, 3.0), new Vec3(ox + 0.5, g + 1.2, 8.5)});
        return f2;
    }

    // ================================================================ the Gravewarden, at night
    private static int warden(Minecraft mc, int w) {
        DevShots.at(w, () -> DevShots.server(mc, (level, p) -> site(level, p, 100, WARDEN, 12.5, 7.0, 18000)));
        DevShots.at(w + 40, () -> {
            lens(mc, 34);
            set(w + 40, 76, (u, b) -> new Vec3[] {new Vec3(ox - 1.0 + 0.8 * u, g + 0.5 + 0.4 * u, Mth.lerp(ease(u), 3.5, 7.5)), new Vec3(ox + 0.5, g + 3.4, 12.5)});
            cue("warden_intro");
        });
        int a = force(mc, w + 118, WARDEN, 0, x -> x.type().equals("cleave"), 50, "warden_sweep",
                (u, b) -> new Vec3[] {new Vec3(ox - 6.5 + u, g + 1.2, 6.0), new Vec3(ox + 0.5, g + 2.3, 11.0)});   // C137: the far side; beside the player the sweep's particles filled the lens
        DevShots.at(a, () -> boss(mc, (b, p) -> calmHere(b, ox + 0.5, 12.5, 180f)));
        a = force(mc, a + 2, WARDEN, 0, x -> x.type().equals("shockwave"), 60, "warden_chop",
                (u, b) -> new Vec3[] {new Vec3(ox - 7.5, g + 1.2, 10.0 + 0.6 * u), new Vec3(ox + 0.5, g + 2.0, 10.5)});
        int f = a;
        DevShots.at(f, () -> boss(mc, (b, p) -> {
            calmHere(b, ox + 0.5, 12.5, 180f);
            b.setHealth(b.getMaxHealth() * 0.45F);
        }));
        DevShots.at(f + 1, () -> {
            set(f + 1, 46, (u, b) -> orbit(new Vec3(ox + 0.5, g, 12.5), 4.8, g + 0.8, -20 + 30 * u, g + 3.0));
            cue("warden_risen");
        });
        int f2 = force(mc, f + 48, WARDEN, 1, x -> x.type().equals("summon"), 66, "warden_raise",
                (u, b) -> new Vec3[] {new Vec3(ox + 7.0, g + 2.2, 4.0 - u), new Vec3(ox + 0.5, g + 1.5, 10.5)});
        return f2;
    }

    // ================================================================ the Ironhide Behemoth, by day, with a real climb
    private static int behemoth(Minecraft mc, int w) {
        DevShots.at(w, () -> DevShots.server(mc, (level, p) -> site(level, p, 140, BEAST, 12.5, -2.5, 6000)));
        DevShots.at(w + 40, () -> {
            lens(mc, 36);
            set(w + 40, 84, (u, b) -> orbit(new Vec3(ox + 0.5, g, 12.5), 12.5, g + 0.7, -55 + 45 * ease(u), g + 2.6));
            cue("beast_intro");
        });
        Shot wide = (u, b) -> new Vec3[] {new Vec3(ox - 14.5, g + 2.2, 1.5 + u), new Vec3(ox + 0.5, g + 2.6, 10.5)};
        int a = force(mc, w + 126, BEAST, 0, x -> x.animation().equals("gore"), 42, "beast_gore", wide);
        a = force(mc, a, BEAST, 0, x -> x.animation().equals("stomp"), 56, "beast_stomp",
                (u, b) -> new Vec3[] {new Vec3(ox + 7.0, g + 0.8, 0.5), new Vec3(ox + 0.5, g + 3.0, 12.0)});
        a = force(mc, a, BEAST, 0, x -> x.animation().equals("tail_sweep"), 56, "beast_tail", wide);
        a = force(mc, a, BEAST, 0, x -> x.animation().equals("charge"), 72, "beast_charge",
                (u, b) -> new Vec3[] {new Vec3(ox - 17.5, g + 2.0, 9.5 - 6 * u), new Vec3(ox + 0.5, g + 2.6, 9.5 - 6 * u)});
        int r = a;
        DevShots.at(r, () -> boss(mc, (b, p) -> {
            calmHere(b, ox + 0.5, 12.5, 180f);
            p.teleportTo(p.serverLevel(), ox + 0.5, g, -2.5, 0f, 5f);
            b.setHealth(b.getMaxHealth() * 0.58F);
        }));
        DevShots.at(r + 1, () -> {
            set(r + 1, 76, (u, b) -> new Vec3[] {new Vec3(ox + 3.5, g + 0.6, 3.0 + 1.5 * u), new Vec3(ox + 0.5, g + 4.0, 12.5)});
            cue("beast_rampage");
        });
        // the climb: the player's own camera and keys (vanilla feeds movement keys only to the camera entity)
        int c = r + 80;
        DevShots.at(c, () -> {
            shot = null;
            lens(mc, 60);
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            boss(mc, (b, p) -> calmHere(b, ox + 0.5, 12.5, 180f));
            cue("beast_climb");
        });
        DevShots.at(c + 8, () -> standUnder(mc, "left_flank_low"));
        DevShots.at(c + 11, () -> standUnder(mc, "left_flank_low"));
        DevShots.at(c + 12, () -> mc.options.keyJump.setDown(true));
        DevShots.at(c + 14, () -> mc.options.keyJump.setDown(false));
        for (int k : new int[] {16, 20}) DevShots.at(c + k, () -> KeyMapping.click(mc.options.keyUse.getKey()));
        for (int k = 0; k < 2; k++) {
            int hop = c + 30 + k * 16;
            DevShots.at(hop, () -> mc.options.keyUp.setDown(true));
            DevShots.at(hop + 3, () -> mc.options.keyUp.setDown(false));
        }
        DevShots.at(c + 66, () -> boss(mc, (b, p) -> result("climbed the Behemoth", p.getVehicle() == b, "grip " + b.climb().gripOf(p))));
        for (int k = 0; k < 3; k++) {
            int hit = c + 70 + k * 14;
            DevShots.at(hit, () -> aimAtNearestAnchor(mc));
            DevShots.at(hit + 1, () -> KeyMapping.click(mc.options.keyAttack.getKey()));
        }
        DevShots.at(c + 116, () -> mc.options.keyShift.setDown(true));
        DevShots.at(c + 120, () -> mc.options.keyShift.setDown(false));
        return c + 128;
    }

    private static void standUnder(Minecraft mc, String grip) {
        boss(mc, (b, p) -> {
            int i = -1;
            for (int k = 0; k < b.definition().climb().points().size(); k++) if (b.definition().climb().points().get(k).id().equals(grip)) i = k;
            if (i < 0) return;
            Vec3 gw = b.climb().gripWorld(i);
            Vec3 out = new Vec3(gw.x - b.getX(), 0, gw.z - b.getZ()).normalize();
            Vec3 at = new Vec3(gw.x, g, gw.z).add(out.scale(0.8));
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(out.x, -out.z)), -25f);
            p.setDeltaMovement(Vec3.ZERO);
        });
    }

    private static void aimAtNearestAnchor(Minecraft mc) {
        Entity e = mc.level.getEntity(bossId);
        BossDefinition def = BossRegistry.get(BEAST).orElse(null);   // the client's boss has no definition object
        if (!(e instanceof BossEntity b) || mc.player == null || def == null) return;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 best = null;
        for (int i = 0; i < def.parts().size(); i++) {
            if (!def.parts().get(i).id().endsWith("_anchor")) continue;
            Vec3 c = b.getParts()[i].getBoundingBox().getCenter();
            if (best == null || c.distanceTo(eye) < best.distanceTo(eye)) best = c;
        }
        if (best != null) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, best);
    }

    // ================================================================ Vaelith: take-off, dive, breath, crash, the core, the storm, the air death
    private static int wyrm(Minecraft mc, int w) {
        DevShots.at(w, () -> {
            mc.setCameraEntity(cam != null ? cam : mc.player);
            DevShots.server(mc, (level, p) -> {
                site(level, p, 180, WYRM, 16.5, 0.5, 6000);
                p.setGameMode(GameType.CREATIVE);   // perched until the fight starts on cue
            });
        });
        DevShots.at(w + 40, () -> {
            lens(mc, 34);
            set(w + 40, 76, (u, b) -> orbit(new Vec3(ox + 0.5, g, 16.5), 7.5, g + 0.8, -40 + 50 * ease(u), g + 2.8));
            cue("wyrm_intro");
        });
        // the take-off and the flight: a spot low in front, turning to follow her
        Shot track = (u, b) -> {
            Vec3 at = b == null ? new Vec3(ox + 0.5, g + 3, 16.5) : b.position().add(0, 2.2, 0);
            return new Vec3[] {new Vec3(ox + 13.5, g + 1.2, 1.5), at};
        };
        DevShots.at(w + 118, () -> {
            boss(mc, (b, p) -> {
                p.setGameMode(GameType.SURVIVAL);
                b.fight().engage();
            });
            lens(mc, 40);
            set(w + 118, 62, track);
            cue("wyrm_takeoff");
        });
        int a = force(mc, w + 182, WYRM, 0, x -> x.type().equals("dive") && !x.land(), 62, "wyrm_dive", track);
        a = force(mc, a, WYRM, 0, x -> x.type().equals("beam"), 76, "wyrm_breath", track);
        a = forceLand(mc, a, x -> x.type().equals("dive") && x.land(), 64, "wyrm_crash", track);
        int c = a;
        DevShots.at(c, () -> {
            boss(mc, (b, p) -> {
                b.flight().ground(190);   // she takes off just after the lightning, for the air death
                Vec3 front = b.position().add(b.getLookAngle().multiply(1, 0, 1).normalize().scale(3.6));
                p.teleportTo(p.serverLevel(), front.x, g, front.z, b.getYRot() + 180f, -20f);
            });
            lens(mc, 34);
            set(c, 54, (u, b) -> {
                Vec3 at = b == null ? new Vec3(ox + 0.5, g + 1.5, 16.5) : b.position().add(0, 1.4, 0);
                Vec3 side = b == null ? new Vec3(1, 0, 0) : b.getLookAngle().multiply(1, 0, 1).normalize().yRot((float) Math.toRadians(70));
                return new Vec3[] {at.add(side.scale(5.5)).add(0, -0.4 + 0.3 * u, 0), at};
            });
            cue("wyrm_core");
        });
        for (int i = 0; i < 2; i++) DevShots.at(c + 14 + 18 * i, () -> boss(mc, (b, p) -> strike(b, p, "core")));
        int s = c + 56;
        DevShots.at(s, () -> boss(mc, (b, p) -> {
            p.teleportTo(p.serverLevel(), ox + 0.5, g, 0.5, 0f, 5f);
            b.setHealth(b.getMaxHealth() * 0.28F);
        }));
        DevShots.at(s + 1, () -> {
            set(s + 1, 64, (u, b) -> {
                Vec3 at = b == null ? new Vec3(ox + 0.5, g + 2, 16.5) : b.position().add(0, 2.4, 0);
                return new Vec3[] {new Vec3(ox + 8.5 - 2 * u, g + 0.8, 4.5), at};
            });
            cue("wyrm_storm");
        });
        int l = force(mc, s + 66, WYRM, 2, x -> x.type().equals("lightning"), 64, "wyrm_lightning",
                (u, b) -> {
                    Vec3 at = b == null ? new Vec3(ox + 0.5, g + 2, 16.5) : b.position().add(0, 2.0, 0);
                    return new Vec3[] {new Vec3(ox - 12.5, g + 1.5, 0.5 + u), at.scale(0.5).add(new Vec3(ox + 0.5, g + 1, 4.0).scale(0.5))};
                });
        // she takes off when the grounding ends; killed in the air, the air death falls (a wide shot that follows her down)
        DevShots.at(l, () -> {
            lens(mc, 40);
            set(l, 160, track);
            cue("wyrm_air");
        });
        DevShots.at(l + 60, () -> boss(mc, (b, p) -> result("flying before the air death", b.flight().flying(), "dy " + fmt(b.getY() - g))));
        DevShots.at(l + 70, () -> {
            boss(mc, (b, p) -> b.hurt(p.serverLevel().damageSources().genericKill(), 100000));
            cue("wyrm_death");
        });
        for (int k = l + 72; k < l + 160; k += 2) DevShots.at(k, () -> mc.getToasts().clear());
        return l + 162;
    }

    // ================================================================ helpers
    /** Clears the world, moves to a site at x = sx, spawns the boss calmed and still at (sx + 0.5, z), the player in front at pz. */
    private static void site(ServerLevel level, ServerPlayer p, double sx, ResourceLocation id, double z, double pz, long time) {
        DevShots.clearWorld(level);
        level.setDayTime(time);
        ox = sx;
        g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) sx, (int) z);
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(level, sx + 3.0, g, pz, 0f, 5f);
        BossEntity b = EncounterEntities.BOSS.get().create(level);
        b.moveTo(sx + 0.5, g, z, 180f, 0);
        b.setDefinition(id, DevBossTechLab.calm(BossRegistry.get(id).orElseThrow()));
        b.setHome(b.blockPosition());
        b.setYBodyRot(180f);
        b.setYHeadRot(180f);
        level.addFreshEntity(b);
        b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        bossId = b.getId();
        Encounter.LOG.info("[Show] {} {} at x {} ground {}", id, b.getId(), sx, g);
    }

    private static void gear(ServerPlayer p) {
        p.removeAllEffects();
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1000000, 4, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1000000, 0, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1000000, 4, false, false));
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_SWORD));
    }

    private static void calmHere(BossEntity b, double x, double z, float yaw) {
        b.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        b.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        b.teleportTo(x, g, z);
        b.setDeltaMovement(Vec3.ZERO);
        b.getNavigation().stop();
    }

    /** Forces ability {@code which} of phase {@code phase} (-1: the King's Kingsfall) at the player, films it with {@code s}. */
    private static int force(Minecraft mc, int t, ResourceLocation id, int phase, Predicate<AbilityDef> which, int length, String name, Shot s) {
        DevShots.at(t, () -> {
            boss(mc, (b, p) -> {
                AbilityDef a;
                if (phase < 0) a = DevKingLab.ability(-1, "shockwave");
                else a = BossRegistry.get(id).orElseThrow().phases().get(Math.min(phase, b.phaseIndex())).abilities().stream().filter(which).findFirst().orElse(null);
                if (a == null) {
                    result(name + ": found the ability", false, "phase " + b.phaseIndex());
                    return;
                }
                b.fight().force(a, p, p.serverLevel());
                Encounter.LOG.info("[Show] forced {} ({} / {}) in phase {}", name, a.type(), a.animation(), b.phaseId());
            });
            set(t, length, s);
            cue(name);
        });
        return t + length;
    }

    /** Forces a flyer's ability with land at an invisible stand in front of the player (the crash dive). */
    private static int forceLand(Minecraft mc, int t, Predicate<AbilityDef> which, int length, String name, Shot s) {
        DevShots.at(t, () -> {
            boss(mc, (b, p) -> {
                AbilityDef a = BossRegistry.get(WYRM).orElseThrow().phases().get(b.phaseIndex()).abilities().stream().filter(which).findFirst().orElse(null);
                if (a == null) return;
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                stand.moveTo(ox + 0.5, g, 9.5);
                stand.setInvisible(true);
                p.serverLevel().addFreshEntity(stand);
                b.fight().force(a.withLand(true), stand, p.serverLevel());
                Encounter.LOG.info("[Show] forced {} ({})", name, a.type());
            });
            set(t, length, s);
            cue(name);
        });
        return t + length;
    }

    /** The player swings at a part (the server's own attack path, as a click on it would). */
    private static void strike(BossEntity b, ServerPlayer p, String part) {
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
    }

    private static Vec3[] orbit(Vec3 centre, double r, double eyeY, double deg, double lookY) {
        double a = Math.toRadians(deg);   // 0: straight in front of a boss facing north (-z)
        return new Vec3[] {new Vec3(centre.x + r * Math.sin(a), eyeY, centre.z - r * Math.cos(a)), new Vec3(centre.x, lookY, centre.z)};
    }

    /** As {@link #orbit} for a boss facing south (+z), the King on his throne. */
    private static Vec3[] orbitS(Vec3 centre, double r, double eyeY, double deg, double lookY) {
        double a = Math.toRadians(deg);
        return new Vec3[] {new Vec3(centre.x + r * Math.sin(a), eyeY, centre.z + r * Math.cos(a)), new Vec3(centre.x, lookY, centre.z)};
    }

    private static double ease(double u) {
        return u * u * (3 - 2 * u);
    }

    private static void set(int start, int len, Shot s) {
        shot = s;
        shotStart = start;
        shotLen = Math.max(1, len);
        cut = true;
    }

    /** Every tick: place the camera on the current shot. A cut snaps; within a shot the old position and rotation are kept, so the
     *  renderer interpolates between ticks. */
    private static void frame(Minecraft mc, int tick) {
        mc.getToasts().clear();   // advancement and recipe toasts would cover the shots
        if (shot == null || mc.level == null) return;
        Entity b = mc.level.getEntity(bossId);
        double u = Mth.clamp((tick - shotStart) / (double) shotLen, 0, 1);
        Vec3[] v = shot.at(u, b);
        Vec3 eye = v[0], d = v[1].subtract(v[0]);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        if (cam == null || cam.level() != mc.level) {
            cam = new Marker(EntityType.MARKER, mc.level);
            cut = true;
        }
        if (cut) {
            cam.moveTo(eye.x, eye.y, eye.z, yaw, pitch);
            cam.xo = eye.x;
            cam.yo = eye.y;
            cam.zo = eye.z;
            cam.yRotO = yaw;
            cam.xRotO = pitch;
            cut = false;
        } else {
            float prev = cam.getYRot();
            yaw = prev + Mth.wrapDegrees(yaw - prev);
            cam.xo = cam.getX();
            cam.yo = cam.getY();
            cam.zo = cam.getZ();
            cam.yRotO = prev;
            cam.xRotO = cam.getXRot();
            cam.setPosRaw(eye.x, eye.y, eye.z);
            cam.setYRot(yaw);
            cam.setXRot(pitch);
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
    }

    private static void lens(Minecraft mc, int fov) {
        mc.options.fov().set(fov);
    }

    private static void cue(String name) {
        Encounter.LOG.info("[Show] CUE {} {}", name, System.currentTimeMillis());
    }

    private interface Check { void run(BossEntity boss, ServerPlayer player); }

    private static void boss(Minecraft mc, Check check) {
        int id = bossId;
        DevShots.server(mc, (level, p) -> {
            if (level.getEntity(id) instanceof BossEntity b) check.run(b, p);
            else Encounter.LOG.info("[Show] no boss {} on the server", id);
        });
    }

    private static void onKing(Minecraft mc, Check check) {
        boss(mc, check);
    }

    private static String fmt(double v) {
        return String.format("%.2f", v);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Show] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
