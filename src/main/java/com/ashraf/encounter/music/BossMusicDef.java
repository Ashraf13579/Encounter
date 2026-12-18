package com.ashraf.encounter.music;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A boss's built-in music (D39, D50): {@code data/<ns>/encounter/boss_music/<boss path>.json}, same id as the boss file. Every track
 * is a sound event id from a resource pack ({@code assets/<ns>/sounds.json}, best with {@code "stream": true}).
 * <pre>
 * { "loop": "encounter:music.test_warden.siege",          // loop for every phase without its own (optional)
 *   "intro": "encounter:music.test_warden.intro",          // once when the fight starts (optional)
 *   "defeated": "encounter:music.test_warden.defeated",    // once when the boss dies; then the music ends (optional)
 *   "fade_in": 40, "fade_out": 60, "volume": 1.0,          // ticks, ticks, 0..1 (optional)
 *   "phases": { "overdrive": { "loop": "...", "enter": "..." } } }   // per phase id: its own loop, a one-shot on entering
 * </pre>
 * Pure (DFU codecs only, no Minecraft imports) so JUnit tests the parsing and the track choice.
 */
public record BossMusicDef(String loop, String intro, String defeated, int fadeIn, int fadeOut, float volume, Map<String, PhaseMusic> phases) {

    /** A sound id: {@code namespace:path} or a bare path (= minecraft), Minecraft's allowed characters. */
    static final Pattern SOUND_ID = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public record PhaseMusic(String loop, String enter) {
        public static final Codec<PhaseMusic> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("loop", "").forGetter(PhaseMusic::loop),
                Codec.STRING.optionalFieldOf("enter", "").forGetter(PhaseMusic::enter)
        ).apply(i, PhaseMusic::new));
    }

    public static final Codec<BossMusicDef> CODEC = RecordCodecBuilder.<BossMusicDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("loop", "").forGetter(BossMusicDef::loop),
            Codec.STRING.optionalFieldOf("intro", "").forGetter(BossMusicDef::intro),
            Codec.STRING.optionalFieldOf("defeated", "").forGetter(BossMusicDef::defeated),
            Codec.intRange(0, MusicCue.MAX_FADE).optionalFieldOf("fade_in", 40).forGetter(BossMusicDef::fadeIn),
            Codec.intRange(0, MusicCue.MAX_FADE).optionalFieldOf("fade_out", 60).forGetter(BossMusicDef::fadeOut),
            Codec.floatRange(0.0F, 1.0F).optionalFieldOf("volume", 1.0F).forGetter(BossMusicDef::volume),
            Codec.unboundedMap(Codec.STRING, PhaseMusic.CODEC).optionalFieldOf("phases", Map.of()).forGetter(BossMusicDef::phases)
    ).apply(i, BossMusicDef::new)).validate(BossMusicDef::check);

    public BossMusicDef {
        phases = Map.copyOf(phases);
    }

    private static DataResult<BossMusicDef> check(BossMusicDef d) {
        List<String> bad = new ArrayList<>();
        checkSound("loop", d.loop, bad);
        checkSound("intro", d.intro, bad);
        checkSound("defeated", d.defeated, bad);
        d.phases.forEach((id, p) -> {
            checkSound("phases." + id + ".loop", p.loop(), bad);
            checkSound("phases." + id + ".enter", p.enter(), bad);
        });
        if (d.loop.isEmpty() && d.intro.isEmpty() && d.defeated.isEmpty()
                && d.phases.values().stream().allMatch(p -> p.loop().isEmpty() && p.enter().isEmpty()))
            bad.add("no track at all: set loop, intro, defeated or a phase's loop/enter");
        return bad.isEmpty() ? DataResult.success(d) : DataResult.error(() -> String.join("; ", bad));
    }

    private static void checkSound(String field, String s, List<String> bad) {
        if (s.length() > MusicCue.MAX_SOUND) bad.add(field + ": longer than " + MusicCue.MAX_SOUND + " characters");
        else if (!s.isEmpty() && !SOUND_ID.matcher(s).matches()) bad.add(field + ": '" + s + "' is not a sound id (lower case namespace:path)");
    }

    /** The loop for this phase: its own, else the boss's {@code loop}; empty = no loop (silence in that phase). */
    public String loopFor(String phaseId) {
        PhaseMusic p = phases.get(phaseId);
        return p != null && !p.loop().isEmpty() ? p.loop() : loop;
    }

    /** The one-shot played on entering this phase; empty = none. */
    public String enterFor(String phaseId) {
        PhaseMusic p = phases.get(phaseId);
        return p == null ? "" : p.enter();
    }

    /** Phase ids named under {@code phases} that the boss does not have (shown as errors, D57). */
    public List<String> unknownPhases(List<String> bossPhaseIds) {
        return phases.keySet().stream().filter(id -> !bossPhaseIds.contains(id)).sorted().toList();
    }

    /** Every sound id the file names (the client checks each against its resource packs). */
    public List<String> sounds() {
        List<String> out = new ArrayList<>();
        for (String s : new String[] {loop, intro, defeated}) if (!s.isEmpty()) out.add(s);
        phases.values().forEach(p -> {
            if (!p.loop().isEmpty()) out.add(p.loop());
            if (!p.enter().isEmpty()) out.add(p.enter());
        });
        return out.stream().distinct().toList();
    }

    /** The phase's loop cue; a LOOP with an empty sound means "no loop in this phase" (a playing one-shot is not cut by it, review C63). */
    public MusicCue loopCue(String phaseId) {
        return new MusicCue(MusicCue.Kind.LOOP, loopFor(phaseId), fadeIn, fadeOut, volume);
    }

    /** A one-shot cue, or null when the track is empty. */
    public MusicCue oneShot(String sound, boolean last) {
        return sound.isEmpty() ? null : new MusicCue(last ? MusicCue.Kind.FINAL : MusicCue.Kind.ONESHOT, sound, 0, fadeOut, volume);
    }
}
