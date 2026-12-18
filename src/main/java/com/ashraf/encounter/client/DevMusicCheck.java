package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterEntities;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * DEV ONLY. Active with {@code -Dencounter.music=true} ({@code tools/music.init.gradle}); its own class and property so it never touches
 * the screenshot harness. Makes a flat world and runs a scripted fight with {@code test_warden}: engage (intro, siege loop), 55 % health
 * (overdrive), 30 % (meltdown), the player walks out of the arena and back, the boss dies (defeated), then a second fight that is wiped.
 * Every music decision and a status line every second are logged as {@code [Music] t=<seconds> ...}.
 * <p>With Music Triggers loaded ({@code -Pdev_musictriggers=true}) it first writes, in this run folder only, a song (the sample overdrive
 * track) and a trigger that plays it on Encounter's event {@code encounter:test_warden_phase_overdrive}: Encounter's event makes Music
 * Triggers play, and the built-in music must step aside and come back afterwards (D54).
 */
@EventBusSubscriber(modid = Encounter.MOD_ID, value = Dist.CLIENT)
final class DevMusicCheck {
    private DevMusicCheck() {}

    static final boolean ENABLED = Boolean.getBoolean("encounter.music");
    private static final int WARMUP = 100;

    private record Step(int tick, Runnable action) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static int clock = -1, next, start;
    private static boolean planned, creating, prepared;
    private static volatile int groundY;
    private static volatile BossEntity boss;
    private static volatile boolean away;   // the player is meant to be out of the arena (else pinned at its spot every second)

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (!prepared) {
            prepared = true;
            ClientBossMusic.trace = s -> Encounter.LOG.info("[Music] t={} {}", secs(), s);
            prepareMusicTriggers();
        }
        if (mc.level == null && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
            mc.options.onboardAccessibility = false;
            mc.setScreen(new TitleScreen());
            return;
        }
        if (mc.level == null && mc.screen instanceof TitleScreen && !creating) {
            creating = true;
            String name = "EncounterMusic_" + (System.currentTimeMillis() / 1000);
            Encounter.LOG.info("[Music] creating flat world {}", name);
            LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4242L, false, false),
                    reg -> reg.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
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
        if (planned && (clock - start) % 20 == 0) {
            Encounter.LOG.info("[Music] t={} status {} player at {}", secs(), ClientBossMusic.status(), mc.player.blockPosition().toShortString());
            if (!away) server(mc, (level, p) -> {   // abilities knock the player about: keep them in the arena unless the script says otherwise
                if (p.position().distanceToSqr(0.5, groundY, 0.5) > 4) p.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
            });
        }
        while (next < STEPS.size() && STEPS.get(next).tick <= clock) STEPS.get(next++).action.run();
    }

    private static String secs() {
        return planned ? String.format("%.1f", (clock - start) / 20.0) : "-";
    }

    /** Music Triggers present: a song and a trigger in this run's config folder (never in the Music Triggers project). */
    private static void prepareMusicTriggers() {
        boolean mt = ModList.get().isLoaded("musictriggers");
        Encounter.LOG.info("[Music] Music Triggers loaded: {}", mt);
        if (!mt) return;
        try {
            Path dir = FMLPaths.CONFIGDIR.get().resolve("musictriggers");
            Files.createDirectories(dir.resolve("music"));
            try (InputStream in = DevMusicCheck.class.getResourceAsStream("/assets/encounter/sounds/music/test_warden_overdrive.ogg")) {
                if (in != null) Files.copy(in, dir.resolve("music").resolve("encounter_dev_song.ogg"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(dir.resolve("triggers.json"), """
                    {
                      "triggers": [
                        {
                          "id": "encounter_dev_overdrive",
                          "songs": ["encounter_dev_song"],
                          "priority": 50,
                          "scope": "player",
                          "loop": true,
                          "linger": 2,
                          "when": { "event": ["encounter:test_warden_phase_overdrive"], "event_seconds": 12 }
                        }
                      ]
                    }
                    """);
            Encounter.LOG.info("[Music] wrote the dev song and trigger to {}", dir);
        } catch (Exception e) {
            Encounter.LOG.warn("[Music] could not prepare Music Triggers", e);
        }
    }

    private static void plan(Minecraft mc) {
        planned = true;
        start = clock;
        int t = clock;
        Encounter.LOG.info("[Music] options: master {} music {}", mc.options.getSoundSourceVolume(SoundSource.MASTER), mc.options.getSoundSourceVolume(SoundSource.MUSIC));
        at(t, () -> server(mc, (level, p) -> {
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
            level.setDayTime(6000);
            groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100000, 4, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100000, 4, false, false));
            p.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
            List<Entity> gone = new ArrayList<>();
            for (Entity e : level.getAllEntities()) if (e != null && !(e instanceof ServerPlayer)) gone.add(e);
            gone.forEach(Entity::discard);
        }));
        t = fight(mc, t + 20, true);
        at(t + 40, () -> {
            Encounter.LOG.info("[Music] done, quitting");
            mc.stop();
        });
    }

    /** The scripted fight. Returns the tick after it. */
    private static int fight(Minecraft mc, int t, boolean full) {
        at(t, () -> server(mc, (level, p) -> {
            BossEntity b = EncounterEntities.BOSS.get().create(level);
            b.moveTo(0.5, groundY, 14.5, 180f, 0);
            b.setDefinition(Encounter.id("test_warden"));
            b.setHome(BlockPos.containing(0.5, groundY, 14.5));
            b.finalizeSpawn(level, level.getCurrentDifficultyAt(b.blockPosition()), MobSpawnType.COMMAND, null);
            level.addFreshEntity(b);
            boss = b;
            away = false;
            p.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
            Encounter.LOG.info("[Music] t={} STEP spawned test_warden", secs());
        }));
        at(t + 20, () -> server(mc, (level, p) -> {
            boss.fight().engage();
            Encounter.LOG.info("[Music] t={} STEP engage (expect: intro sting, then the siege loop)", secs());
        }));
        if (!full) {
            at(t + 140, () -> server(mc, (level, p) -> {
                boss.fight().resetFight(boss.definition(), level);
                away = true;   // out of the arena at once, or the boss engages again
                p.teleportTo(level, 120.5, groundY, 0.5, 0f, 0f);
                Encounter.LOG.info("[Music] t={} STEP wipe, player leaves (expect: fade out)", secs());
            }));
            at(t + 260, () -> server(mc, (level, p) -> boss.discard()));
            return t + 280;
        }
        at(t + 340, () -> health(mc, 0.55F, "overdrive (expect: sting, then the overdrive loop; with Music Triggers its song takes over)"));
        at(t + 900, () -> health(mc, 0.20F, "meltdown (expect: sting, overdrive loop; Music Triggers' song ends ~17 s later, ours returns ~20 s after that)"));
        at(t + 1800, () -> server(mc, (level, p) -> {
            away = true;
            p.teleportTo(level, 120.5, groundY, 0.5, 0f, 0f);
            Encounter.LOG.info("[Music] t={} STEP player walks out of the arena (expect: fade out)", secs());
        }));
        at(t + 1960, () -> server(mc, (level, p) -> {
            away = false;
            p.teleportTo(level, 0.5, groundY, 0.5, 0f, 0f);
            Encounter.LOG.info("[Music] t={} STEP player comes back (expect: the loop again, no intro)", secs());
        }));
        at(t + 2140, () -> server(mc, (level, p) -> {
            boss.kill();
            Encounter.LOG.info("[Music] t={} STEP boss killed (expect: defeated track, then silence)", secs());
        }));
        return fight(mc, t + 2400, false);
    }

    private static void health(Minecraft mc, float fraction, String what) {
        server(mc, (level, p) -> {
            boss.setHealth(boss.getMaxHealth() * fraction);
            Encounter.LOG.info("[Music] t={} STEP health {} -> {}", secs(), fraction, what);
        });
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

    private static void at(int tick, Runnable action) {
        int i = next;
        while (i < STEPS.size() && STEPS.get(i).tick <= tick) i++;
        STEPS.add(i, new Step(tick, action));
    }
}
