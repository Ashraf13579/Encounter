"""Synthesises Encounter's sample boss music (original, made from sine/saw maths here: no samples, licence-clean, CC0).
Writes WAVs next to the given output folder, then ffmpeg encodes them to mono OGG Vorbis.
usage: python -I tools/music/make_sample_music.py src/main/resources/assets/encounter/sounds/music
The four sample tracks of test_warden (C60) were made with it; needs ffmpeg with libvorbis on PATH."""
import math, struct, subprocess, sys, wave, os

SR = 22050
out = sys.argv[1]
os.makedirs(out, exist_ok=True)

def saw(f, t):
    x = (f * t) % 1.0
    return 2.0 * x - 1.0

def note(n):  # midi -> Hz
    return 440.0 * 2 ** ((n - 69) / 12.0)

def write(name, samples):
    peak = max(1e-6, max(abs(s) for s in samples))
    wav = os.path.join(out, name + ".wav")
    with wave.open(wav, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", int(32000 * 0.85 * s / peak)) for s in samples))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "1", os.path.join(out, name + ".ogg")], check=True)
    os.remove(wav)

def loop(seconds, bpm, root, pattern, tension):
    """a seamless loop: every voice repeats a whole number of times in `seconds`."""
    n = int(SR * seconds)
    beat = 60.0 / bpm
    beats = int(round(seconds / beat))
    beat = seconds / beats              # exact fit
    step = beat / 2                     # eighth notes for the arpeggio
    s = []
    drone_f = round(note(root - 12) * seconds) / seconds   # whole cycles in the loop
    fifth_f = round(note(root - 5) * seconds) / seconds
    for i in range(n):
        t = i / SR
        v = 0.30 * math.sin(2 * math.pi * drone_f * t) + 0.12 * math.sin(2 * math.pi * fifth_f * t)
        # pulse (kick-like) on every beat
        bt = t % beat
        kf = 50 + 90 * math.exp(-bt * 30)
        v += 0.55 * math.exp(-bt * 9) * math.sin(2 * math.pi * kf * bt)
        # arpeggio, minor, saw with a short envelope
        k = int(t / step)
        st = t - k * step
        nf = note(root + 12 + pattern[k % len(pattern)])
        v += 0.10 * math.exp(-st * (10 - 4 * tension)) * saw(nf, t)
        # tension: a high tremolo string on the off beats
        if tension:
            v += 0.05 * tension * math.sin(2 * math.pi * note(root + 24 + 3) * t) * (0.5 + 0.5 * math.sin(2 * math.pi * t / beat * 4))
        s.append(v)
    # 5 ms crossfade of the very ends against clicks (the maths is already periodic)
    return s

def sting(seconds, root, up):
    n = int(SR * seconds)
    s = []
    chord = [0, 3, 7, 12] if not up else [0, 4, 7, 12]
    for i in range(n):
        t = i / SR
        env = min(1.0, t * 40) * math.exp(-t * (1.2 if up else 1.8))
        bend = (1 + 0.04 * math.exp(-t * 6)) if not up else 1.0
        v = sum(saw(note(root + c) * bend, t) for c in chord) / len(chord) * 0.5
        v += 0.4 * math.sin(2 * math.pi * note(root - 12) * t)
        if up:  # a slow swell and a bright top
            env = min(1.0, t * 2.5) * (1.0 if t < seconds - 1.2 else max(0.0, (seconds - t) / 1.2))
            v += 0.15 * math.sin(2 * math.pi * note(root + 19) * t) * min(1.0, t)
        s.append(v * env)
    return s

write("test_warden_siege", loop(8.0, 90, 45, [0, 3, 7, 3, 10, 7, 3, 0], 0))           # A minor, steady
write("test_warden_overdrive", loop(6.0, 140, 46, [0, 3, 6, 3, 9, 6, 3, 1], 1))       # Bb diminished colour, faster
write("test_warden_sting", sting(2.0, 45, False))                                      # intro / phase enter hit
write("test_warden_defeated", sting(4.5, 45, True))                                    # A major swell
print("ok")
