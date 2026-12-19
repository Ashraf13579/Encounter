"""Cuts the 0.7 showcase from one recording of the `showcase` lab (DevShowcase) and its client log.

    python showcase_edit.py REC.mp4 RUN.log OUT.mp4 FFMPEG [WORK]

The lab logs `[Show] CUE <name> <epoch ms>` at every beat and opens with 1 s of black (the camera inside a box of black
concrete, cue `mark`). The black's first frame in the recording ties the log's clock to the video: a cue's time in the
video is black_start + (cue - mark) / 1000. Each segment below is cut from one cue to the next (or for a set length), gets
a caption in the reel style (consolas bold, yellow, bottom left) and each boss a title card; the music is the incoming
Hollow King pieces: king_intro under the opening, a phase stinger at every phase change, king_victory over the end.
"""
import os
import re
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

REC, LOG, OUT, FF = sys.argv[1:5]
WORK = sys.argv[5] if len(sys.argv) > 5 else os.path.join(os.path.dirname(os.path.abspath(OUT)), "_showcase_work")
os.makedirs(WORK, exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__))
MUSIC = os.path.normpath(os.path.join(HERE, "..", "..", "..", "docs", "music", "incoming"))
W, H, FPS = 1280, 720, 30

cues = {}
for line in open(LOG, encoding="utf-8", errors="replace"):
    m = re.search(r"\[Show\] CUE (\S+) (\d+)", line)
    if m and m.group(1) not in cues:
        cues[m.group(1)] = int(m.group(2))


def black_start():
    """The first frame of the mark: mean luma under 6 for a run of 15 frames, in the first 40 s."""
    p = subprocess.run([FF, "-v", "error", "-t", "40", "-i", REC, "-vf", "scale=64:36,format=gray", "-f", "rawvideo", "-"],
                       capture_output=True, check=True)
    data, n = p.stdout, 64 * 36
    run = 0
    for i in range(len(data) // n):
        mean = sum(data[i * n:(i + 1) * n]) / n
        run = run + 1 if mean < 6 else 0
        if run == 15:
            return (i - 14) / FPS
    raise SystemExit("no black mark in the first 40 s")


B = black_start()
print("black mark at %.2f s" % B)


def at(cue, plus=0.0):
    return B + (cues[cue] - cues["mark"]) / 1000.0 + plus


font_big = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 64)
font_mid = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 30)
font_small = ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 20)


def card(name, title, sub, foot="played in game (Minecraft 1.21.1, NeoForge, GeckoLib)"):
    img = Image.new("RGB", (W, H), (16, 20, 24))
    dr = ImageDraw.Draw(img)
    dr.text((640, 300), title, font=font_big, fill=(230, 220, 160), anchor="mm")
    for k, line in enumerate(sub.split("|")):   # "|" breaks a long subtitle
        dr.text((640, 380 + 44 * k), line, font=font_mid, fill=(170, 200, 210), anchor="mm")
    dr.text((640, 680), foot, font=font_small, fill=(110, 110, 120), anchor="mm")
    path = os.path.join(WORK, name + ".png")
    img.save(path)
    return path


def caption(name, label, right):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dr = ImageDraw.Draw(img)
    dr.rectangle((0, 668, W, H), fill=(0, 0, 0, 110))
    dr.text((16, 692), label, font=font_mid, fill=(255, 230, 120), anchor="lm")
    dr.text((1264, 692), right, font=font_small, fill=(180, 200, 210), anchor="rm")
    path = os.path.join(WORK, "cap_" + name + ".png")
    img.save(path)
    return path


# (kind, ...): ("card", name, title, sub, seconds) or ("cut", cue_from, cue_to_or_seconds, caption, right, trim_in)
KING, WARG, WARDEN, BEAST, WYRM = "the Hollow King", "the Ash Warg", "the Gravewarden", "the Ironhide Behemoth", "Vaelith"
PLAN = [
    ("card", "open", "ENCOUNTER 0.7", "five bosses, one night's work", 4.0),
    ("card", "king", "The Hollow King", "his throne hall, three phases", 2.6),
    ("cut", "king_intro", "king_engage", "On his throne", KING + "  |  duel", 0.6),
    ("cut", "king_engage", "king_cleave", "You walk in: the braziers light", KING + "  |  duel", 0.0),
    ("cut", "king_cleave", "king_slam", "Cleave", KING + "  |  duel", 0.0),
    ("cut", "king_slam", "king_court", "Leap and slam", KING + "  |  duel", 0.0),
    ("cut", "king_court", "king_beam", "Phase 2: the court", KING + "  |  court", 0.0),
    ("cut", "king_beam", "king_hollow", "The beam", KING + "  |  court", 0.0),
    ("cut", "king_hollow", "king_heart", "Phase 3: the hollow", KING + "  |  hollow", 0.0),
    ("cut", "king_heart", "king_kingsfall", "Weak point: the open heart", KING + "  |  hollow", 0.0),
    ("cut", "king_kingsfall", 4.2, "Kingsfall", KING + "  |  hollow", 0.0),
    ("card", "warg", "The Ash Warg", "a quadruped from the template, at night", 2.6),
    ("cut", "warg_intro", "warg_howl", "Cinders in the dark", WARG + "  |  hunt", 0.3),
    ("cut", "warg_howl", "warg_pounce", "The howl", WARG + "  |  hunt", 0.0),
    ("cut", "warg_pounce", "warg_frenzy", "Pounce", WARG + "  |  hunt", 0.0),
    ("cut", "warg_frenzy", "warg_pounce2", "Phase 2: frenzy", WARG + "  |  frenzy", 0.0),
    ("cut", "warg_pounce2", 2.6, "Pounce", WARG + "  |  frenzy", 0.0),
    ("card", "warden", "The Gravewarden", "the first biped from the template, at night", 2.6),
    ("cut", "warden_intro", "warden_sweep", "Soul-glow", WARDEN + "  |  watch", 0.3),
    ("cut", "warden_sweep", "warden_chop", "Halberd sweep", WARDEN + "  |  watch", 0.0),
    ("cut", "warden_chop", "warden_risen", "Overhead chop: the shockwave", WARDEN + "  |  watch", 0.0),
    ("cut", "warden_risen", "warden_raise", "Phase 2: risen", WARDEN + "  |  risen", 0.0),
    ("cut", "warden_raise", 3.3, "The chop raises the dead", WARDEN + "  |  risen", 0.0),
    ("card", "beast", "The Ironhide Behemoth", "a siege tower on four legs", 2.6),
    ("cut", "beast_intro", "beast_gore", "Ironhide", BEAST + "  |  siege", 0.3),
    ("cut", "beast_gore", "beast_stomp", "Gore", BEAST + "  |  siege", 0.0),
    ("cut", "beast_stomp", "beast_tail", "Stomp", BEAST + "  |  siege", 0.0),
    ("cut", "beast_tail", "beast_charge", "Tail sweep", BEAST + "  |  siege", 0.0),
    ("cut", "beast_charge", "beast_rampage", "Charge", BEAST + "  |  siege", 0.0),
    ("cut", "beast_rampage", "beast_climb", "Phase 2: rampage", BEAST + "  |  rampage", 0.0),
    ("cut", "beast_climb", 6.2, "The climb: up the flank to the tower", BEAST + "  |  rampage", 0.0),
    ("card", "wyrm", "Vaelith, the Storm Wyrm", "she flies", 2.6),
    ("cut", "wyrm_intro", "wyrm_takeoff", "Perched", WYRM + "  |  skyborne", 0.3),
    ("cut", "wyrm_takeoff", "wyrm_dive", "Take-off", WYRM + "  |  skyborne", 0.0),
    ("cut", "wyrm_dive", "wyrm_breath", "Dive", WYRM + "  |  skyborne", 0.0),
    ("cut", "wyrm_breath", "wyrm_crash", "Storm breath", WYRM + "  |  skyborne", 0.0),
    ("cut", "wyrm_crash", "wyrm_core", "Crash dive", WYRM + "  |  skyborne", 0.0),
    ("cut", "wyrm_core", "wyrm_storm", "Weak point: the open core", WYRM + "  |  skyborne", 0.0),
    ("cut", "wyrm_storm", "wyrm_lightning", "Phase 3: the storm", WYRM + "  |  storm", 0.0),
    ("cut", "wyrm_lightning", "wyrm_air", "Lightning", WYRM + "  |  storm", 0.0),
    ("cut", "wyrm_air", "end", "Killed in the air", WYRM + "  |  storm", 2.6),
    ("card", "end", "ENCOUNTER 0.7", "the Hollow King  -  the Ironhide Behemoth  -  Vaelith|the Ash Warg  -  the Gravewarden", 4.0),
]
STINGERS = {"king_court": "king_court_enter", "king_hollow": "king_hollow_enter", "warg_frenzy": "king_court_enter",
            "warden_risen": "king_hollow_enter", "beast_rampage": "king_court_enter", "wyrm_storm": "king_hollow_enter"}

parts, t, starts = [], 0.0, {}
for i, step in enumerate(PLAN):
    out = os.path.join(WORK, "p%02d.mp4" % i)
    if step[0] == "card":
        _, name, title, sub, secs = step
        png = card(name, title, sub)
        vf = "format=yuv420p"   # hard cuts, as in the reel: a fade to black read as a dropped frame (C137)
        subprocess.run([FF, "-y", "-v", "error", "-loop", "1", "-framerate", str(FPS), "-t", str(secs), "-i", png, "-vf", vf,
                        "-c:v", "libx264", "-crf", "18", "-r", str(FPS), out], check=True)
        starts[name] = t
        t += secs
    else:
        _, a, b, label, right, trim = step
        t0 = at(a, trim)
        t1 = at(b) if isinstance(b, str) else at(a, b)
        if isinstance(b, str) and b == "end":
            t1 = at(b)
        secs = t1 - t0
        cap = caption("%02d" % i, label, right)
        fc = "[0:v]scale=%d:%d,setsar=1[v];[v][1:v]overlay=0:0:enable='between(t,0.15,%.2f)',format=yuv420p" % (W, H, secs - 0.1)
        subprocess.run([FF, "-y", "-v", "error", "-ss", "%.3f" % t0, "-t", "%.3f" % secs, "-i", REC, "-i", cap,
                        "-filter_complex", fc, "-c:v", "libx264", "-crf", "18", "-r", str(FPS), out], check=True)
        starts[a] = t
        t += secs
    parts.append(out)
    print("%5.1f s  %s" % (t, step[1]))

lst = os.path.join(WORK, "parts.txt")
with open(lst, "w") as f:
    for p in parts:
        f.write("file '%s'\n" % p.replace("\\", "/"))
silent = os.path.join(WORK, "video.mp4")
subprocess.run([FF, "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", lst, "-c", "copy", silent], check=True)

# the music: king_intro from 0, the stingers on the phase cuts, king_victory ending with the video
total = t
inputs, chains, n = [], [], 0


def add(fname, start, vol, fade_out=None):
    global n
    inputs.extend(["-i", os.path.join(MUSIC, fname + ".mp3")])
    f = "[%d:a]volume=%.2f" % (n + 1, vol)
    if fade_out:
        f += ",afade=t=out:st=%.2f:d=%.2f" % fade_out
    f += ",adelay=%d|%d[m%d]" % (start * 1000, start * 1000, n)
    chains.append(f)
    n += 1


add("king_intro", 0.0, 1.0, (10.0, 2.0))
for cue, fname in STINGERS.items():
    add(fname, max(0.0, starts[cue] - 0.3), 0.9, (6.5, 1.5))
add("king_victory", max(0.0, total - 20.0), 1.0, (17.5, 2.5))
mix = ";".join(chains) + ";" + "".join("[m%d]" % i for i in range(n)) + "amix=inputs=%d:normalize=0:duration=longest,alimiter=limit=0.9[a]" % n
subprocess.run([FF, "-y", "-v", "error", "-i", silent] + inputs + ["-filter_complex", mix, "-map", "0:v", "-map", "[a]",
                "-c:v", "libx264", "-crf", "23", "-preset", "slow", "-c:a", "aac", "-b:a", "160k", "-t", "%.2f" % total,
                "-movflags", "+faststart", OUT], check=True)
print("wrote %s (%.1f s)" % (OUT, total))
