"""Cuts the in-game recording of Vaelith's reel loop (storm_wyrm_reel.py) into one captioned video and a contact sheet (0.7).
python storm_wyrm_process.py FRAMES_DIR REEL_JSON OUT_DIR FFMPEG

Like process.py (the King's), but: the crop is found from the recording (the union of the wyrm's pixels over the whole loop, so the
air clips and the 24-block wingspan fit), title cards say which pass (x2, or the 0.25x slow-motion pass), and the sheet holds three key
frames per clip (start, the key pose, end). The marker is about 1 s with no dark pixels (the wyrm hidden 400 units down)."""
import glob
import json
import os
import shutil
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

frames_dir, reel_json, out_dir, ffmpeg = sys.argv[1:5]
os.makedirs(out_dir, exist_ok=True)
FPS = 20
R = json.load(open(reel_json))
ID = R.get("id", "storm_wyrm")
files = sorted(glob.glob(os.path.join(frames_dir, "*.png")))
print("frames", len(files))


def mask(p):
    a = np.asarray(Image.open(p).convert("RGB"), dtype=np.float32)
    luma = a @ np.array([0.299, 0.587, 0.114], dtype=np.float32)
    m = luma < 62
    m[:60] = False            # the boss bar and its name
    return m


masks = [mask(p) for p in files]
d = np.array([m.mean() for m in masks])
hidden = d < 0.0005
runs, i = [], 0
while i < len(hidden):
    if hidden[i]:
        j = i
        while j < len(hidden) and hidden[j]:
            j += 1
        if 0.6 * FPS <= j - i <= 1.4 * FPS:
            runs.append((i, j))
        i = j
    else:
        i += 1
print("marker runs:", runs, "dark range %.5f %.5f" % (d.min(), d.max()))
assert runs, "no marker found"
# the loop repeats: a time past the end of the recording is read one period earlier (the recording must hold one full period)
PERIOD = R["total"] * FPS
assert len(files) >= PERIOD + 2, "the recording is shorter than one loop"
start = runs[0][1]
if len(runs) >= 2:
    print("measured loop %.2f s, expected %.2f s" % ((runs[1][1] - runs[0][1]) / FPS, R["total"]))

# per frame: the box of rows / columns holding at least 4 dark pixels (lone dark grass pixels do not count); then the extremes
# only over the last full loop period (the frames the cut is read from): the first seconds can be the world still loading
boxes = []
for m in masks[max(0, len(masks) - int(PERIOD)):]:
    cols, rows = np.nonzero(m.sum(0) >= 4)[0], np.nonzero(m.sum(1) >= 4)[0]
    if len(cols) and len(rows):
        boxes.append((cols[0], rows[0], cols[-1], rows[-1]))
b = np.array(boxes)
x0, y0 = np.percentile(b[:, 0], 0.5), np.percentile(b[:, 1], 0.5)
x1, y1 = np.percentile(b[:, 2], 99.5), np.percentile(b[:, 3], 99.5)
cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
w = max(x1 - x0, (y1 - y0) * 16 / 9) * 1.12
w = min(max(w, 480), 1280)
h = w * 9 / 16
cx = min(max(cx, w / 2), 1280 - w / 2)
cy = min(max(cy, h / 2 + 60), 720 - h / 2) if h + 60 <= 720 else 720 - h / 2
CROP = tuple(int(round(v)) for v in (cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2))
if "--full" in sys.argv[5:]:   # the focus reel (C161): its cameras already frame her; keep the whole picture
    CROP = (0, 0, 1280, 720)
print("crop", CROP, "wyrm box", (x0, y0, x1, y1))


def frame_at(reel_t):
    k = int(round(start + (reel_t - R["mark"]) * FPS))
    while k >= len(files):
        k -= int(round(PERIOD))
    return files[min(max(k, 0), len(files) - 1)]


F = "C:/Windows/Fonts/"
font_big = ImageFont.truetype(F + "consolab.ttf", 60)
font_mid = ImageFont.truetype(F + "consolab.ttf", 28)
font_small = ImageFont.truetype(F + "consola.ttf", 20)
font_tiny = ImageFont.truetype(F + "consola.ttf", 13)

seq = os.path.join(out_dir, "seq")
shutil.rmtree(seq, ignore_errors=True)
os.makedirs(seq)
count = [0]


def emit(img, n=1):
    for _ in range(n):
        count[0] += 1
        img.save(os.path.join(seq, "%05d.png" % count[0]))


def card(lines, sub=None, n=FPS):
    img = Image.new("RGB", (1280, 720), (12, 14, 24))
    dr = ImageDraw.Draw(img)
    dr.text((640, 300), lines, font=font_big, fill=(200, 215, 255), anchor="mm")
    for k, s in enumerate(sub or []):
        dr.text((640, 375 + 42 * k), s, font=font_mid if k == 0 else font_small, fill=(170, 190, 215) if k == 0 else (140, 140, 150), anchor="mm")
    dr.text((640, 684), R.get("title", ID), font=font_small, fill=(110, 110, 125), anchor="mm")
    emit(img, n)


def captioned(path, label, right):
    img = Image.open(path).convert("RGB").crop(CROP).resize((1280, 720), Image.LANCZOS)
    dr = ImageDraw.Draw(img)
    dr.rectangle((0, 664, 1280, 720), fill=(0, 0, 0))
    dr.text((16, 692), label, font=font_mid, fill=(150, 200, 255), anchor="lm")
    dr.text((1264, 692), right, font=font_small, fill=(180, 190, 210), anchor="rm")
    return img


NOTE = {"takeoff": "crouch, spring at 0.65 s, first beats (the entity launches at 1/3)",
        "land": "flare, brake, touch at 0.55 s, absorb, fold", "hover": "air loop while still", "fly": "air loop while moving",
        "dive_windup": "rear back, wings high", "dive_release": "tuck, travel, flare out, climb",
        "crash_release": "dives into the ground at 0.4 s: the core is open while it is down",
        "breath_release": "the head drives at the target and holds the stream", "tail_release": "the hips snap round, the tip arrives last",
        "death_air": "struck, tumbles, crashes", "phase_enter_storm": "the storm phase: core flare", "roar_windup": "the call for lightning"}

segs = R["segments"]
card("Vaelith, the Storm Wyrm", ["every clip twice, in game", "then the attacks at 0.25x", "3/4 side view, a fixed camera"], FPS * 2)
keys = []
slow_started = False
for idx, seg in enumerate(segs, 1):
    n, clip, speed = seg["name"], seg["clip"], seg.get("speed", 1.0)
    if speed < 1 and not slow_started:
        slow_started = True
        card("slow motion", ["the attacks at 0.25x"], FPS * 2)
    pair = clip.endswith("_windup") or clip.endswith("_release")
    L1 = seg["length"] / (seg["reps"] if not pair else 1)
    sub = ["%.2f s%s%s" % (L1 * speed, "  x2" if seg["reps"] > 1 else "", "  at 0.25x" if speed < 1 else ""),
           ("air" if seg.get("air") else "ground") + "  |  " + NOTE.get(clip, "")]
    if clip.endswith("_windup"):
        sub.append("windup: its release follows straight after (the pair plays twice)")
    card(n, sub, FPS if speed >= 1 else FPS)
    # the segment table has the first rep; for pairs both reps are windup+release+tail, shown in full from the first windup
    if pair and clip.endswith("_release"):
        continue
    if pair:
        rel = next(s for s in segs[idx:] if s["clip"] == clip.replace("_windup", "_release") and s.get("speed", 1) == speed)
        span = (rel["start"] + rel["length"] + R["hold"] + R["blend"] - seg["start"]) * seg["reps"]
    else:
        span = seg["length"] + ((1.0 if clip.startswith("death") else R["hold"]) + R["blend"]) * seg["reps"]
    for k in range(int(round(span * FPS)) + 1):
        t = k / FPS
        emit(captioned(frame_at(seg["start"] + t), "%s   t=%.2f s" % (clip.replace("_windup", "") if pair else clip, t * speed),
                       "in game  |  %s" % ("0.25x" if speed < 1 else "1x")))
    if speed >= 1:
        if pair:
            keys.append((clip, [frame_at(seg["start"] + seg["length"] * f) for f in (0.0, 0.5, 0.97)]))
            keys.append((rel["clip"], [frame_at(rel["start"] + rel["length"] * f) for f in (0.15, 0.4, 0.98)]))
        else:
            one = seg["length"] / seg["reps"]
            keys.append((clip, [frame_at(seg["start"] + one * f) for f in (0.0, 0.5, 0.98)]))

mp4 = os.path.join(out_dir, ID + "_clips_ingame.mp4")
subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(seq, "%05d.png"),
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "21", "-preset", "slow", "-movflags", "+faststart", mp4], check=True)
print("video", mp4, os.path.getsize(mp4) // 1024, "KB", count[0], "frames", "%.1f s" % (count[0] / FPS))

TW, TH = 256, 144
cols = 3 * 3
rows = (len(keys) + 2) // 3
sheet = Image.new("RGB", (cols * TW, rows * (TH + 18)), (12, 14, 24))
dr = ImageDraw.Draw(sheet)
for i, (n, ps) in enumerate(keys):
    x, y = (i % 3) * 3 * TW, (i // 3) * (TH + 18)
    for k, p in enumerate(ps):
        sheet.paste(Image.open(p).convert("RGB").crop(CROP).resize((TW, TH), Image.LANCZOS), (x + k * TW, y))
    dr.text((x + 3 * TW // 2, y + TH + 9), n + "   (start | key | end)", font=font_tiny, fill=(150, 200, 255), anchor="mm")
sp = os.path.join(out_dir, ID + "_clips_contact_sheet.jpg")
sheet.save(sp, quality=88)
print("sheet", sp, sheet.size)
