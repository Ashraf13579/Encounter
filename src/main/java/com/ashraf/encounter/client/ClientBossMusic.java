package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.music.MusicConfig;
import com.ashraf.encounter.music.MusicCue;
import com.ashraf.encounter.music.MusicDirector;
import com.ashraf.encounter.music.MusicNet;
import com.ashraf.encounter.music.MusicTiming;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * Plays the built-in boss music on this client (D39, D52 to D56): carries out {@link MusicDirector}'s decisions with real sound
 * instances on the MUSIC slider (not placed in the world), holds vanilla music off while a boss track plays, and steps aside while
 * Music Triggers plays a song for this player (D54: seen through {@link PlaySoundEvent}, its songs are {@code musictriggers:song/<hash>},
 * plus its 20 s grace after a song in which it clears the music channel). Client config {@code music.bossMusic} turns it all off.
 */
@EventBusSubscriber(modid = Encounter.MOD_ID, value = Dist.CLIENT)
public final class ClientBossMusic {
    private ClientBossMusic() {}

    /** Dev harness hook ({@link DevMusicCheck}): every decision as one line. */
    static volatile Consumer<String> trace = s -> {};

    private static long ticks;   // static-ok: client tick counter, only compared with itself
    private static SoundInstance mtSong;   // static-ok: the last Music Triggers song seen starting on this client
    private static long mtLastMs;   // static-ok: when a Music Triggers song was last seen playing (wall clock, as Music Triggers counts)
    private static final Set<String> MISSING = new HashSet<>();   // static-ok: sound ids already warned about
    static final MusicDirector<Track> DIRECTOR = new MusicDirector<>(new Engine(), ClientBossMusic::log);

    private static void log(String s) {
        Encounter.LOG.debug("[Music] {}", s);
        trace.accept(s);
    }

    /** Mod-bus event (NeoForge routes it by type): the network sink. */
    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        MusicNet.clientSink = c -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            DIRECTOR.setEnabled(MusicConfig.bossMusic());
            trace.accept("cue " + c.kind() + " " + c.sound());
            DIRECTOR.cue(c, ticks);
        };
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            DIRECTOR.clear();
            return;
        }
        if (mc.isPaused()) return;   // a paused singleplayer game gets no refires: do not count the pause as silence (review C63)
        ticks++;
        DIRECTOR.setEnabled(MusicConfig.bossMusic());
        DIRECTOR.tick(ticks, MusicConfig.yieldToMusicTriggers() && musicTriggersPlaying(mc));
        if (DIRECTOR.active()) mc.getMusicManager().stopPlaying();
    }

    /** Music Triggers plays a song for this player now, or did so less than its grace time ago (it clears the MUSIC channel then). */
    static boolean musicTriggersPlaying(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (mtSong != null) {
            if (mc.getSoundManager().isActive(mtSong)) mtLastMs = now;
            else mtSong = null;
        }
        return mtLastMs > 0 && now - mtLastMs < MusicTiming.MT_GRACE_MS;
    }

    @SubscribeEvent
    static void onPlaySound(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        if (s == null) return;
        ResourceLocation loc = s.getLocation();
        if ("musictriggers".equals(loc.getNamespace()) && loc.getPath().startsWith("song/")) {
            mtSong = s;
            mtLastMs = System.currentTimeMillis();
            log("Music Triggers started a song (" + loc.getPath() + ")");
        }
    }

    @SubscribeEvent
    static void onSelectMusic(SelectMusicEvent event) {
        if (DIRECTOR.active()) event.overrideMusic(null);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        DIRECTOR.clear();
        mtSong = null;
        mtLastMs = 0;
    }

    /** Status for the dev harness. */
    static String status() {
        Minecraft mc = Minecraft.getInstance();
        return "playing=" + (DIRECTOR.playing().isEmpty() ? "-" : DIRECTOR.playing()) + (DIRECTOR.playingLoop() ? " (loop)" : "")
                + " yielded=" + DIRECTOR.yielded() + " vanillaHeld=" + DIRECTOR.active() + " musicTriggers=" + musicTriggersPlaying(mc);
    }

    /** The real sound engine behind the director. */
    private static final class Engine implements MusicDirector.Voices<Track> {
        @Override
        public Track start(String sound, boolean loop, int fadeIn, float volume) {
            Minecraft mc = Minecraft.getInstance();
            ResourceLocation id = ResourceLocation.tryParse(sound);
            if (id == null || mc.getSoundManager().getSoundEvent(id) == null) {
                if (MISSING.add(sound)) Encounter.LOG.warn("Boss music: sound '{}' is in no resource pack (assets/<ns>/sounds.json); silence instead", sound);
                return new Track(null, loop, fadeIn, volume);
            }
            Track t = new Track(id, loop, fadeIn, volume);
            mc.getMusicManager().stopPlaying();
            mc.getSoundManager().play(t);
            return t;
        }

        @Override
        public void fadeOut(Track t, int len) {
            if (t.missing) {
                t.done = true;
                return;
            }
            if (len <= 0) Minecraft.getInstance().getSoundManager().stop(t);
            else t.fadeOut(len);
        }

        @Override
        public boolean ended(Track t) {
            if (t.missing) return t.done || !t.loop;   // a missing loop holds its place quietly; a missing one-shot is over at once
            if (t.isStopped()) return true;
            // the sound engine drops sounds while the Music or Master slider is at 0: that is not "stopped from outside" (review C63)
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return false;
            return ticks - t.startTick > 40 && !mc.getSoundManager().isActive(t);
        }
    }

    /** One boss track: everywhere (relative, no attenuation), looping or not, with a fade (volume maths in {@link MusicTiming}). */
    static final class Track extends AbstractTickableSoundInstance {
        final boolean loop, missing;
        final long startTick;
        private final int fadeIn;
        private final float target;
        private int age, outLeft, outLen;
        boolean done;

        Track(ResourceLocation id, boolean loop, int fadeIn, float target) {
            super(SoundEvent.createVariableRangeEvent(id == null ? Encounter.id("missing") : id), SoundSource.MUSIC, RandomSource.create());
            this.missing = id == null;
            this.loop = loop;
            this.fadeIn = fadeIn;
            this.target = target;
            this.startTick = ticks;
            this.looping = loop;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.x = 0.0;
            this.y = 0.0;
            this.z = 0.0;
            this.volume = MusicTiming.volume(0, fadeIn, target, 0, 0);
        }

        void fadeOut(int len) {
            if (outLen > 0) return;
            outLen = outLeft = Math.max(1, len);
        }

        @Override
        public void tick() {
            age++;
            if (outLen > 0 && --outLeft <= 0) {
                stop();
                return;
            }
            volume = MusicTiming.volume(age, fadeIn, target, outLeft, outLen);
        }
    }
}
