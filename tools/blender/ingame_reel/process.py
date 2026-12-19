"""Cuts the in-game recording of the reel loop into one captioned video and a contact sheet.
python process.py FRAMES_DIR REEL_JSON OUT_DIR FFMPEG
FRAMES_DIR: frames of the recording at 20 fps (00001.png ...). The loop is found by its marker: about 1 s in which the King is
hidden (root sunk 400 units), i.e. no dark armour pixels in the centre of the frame."""
import json, os, sys, glob, subprocess, shutil
import numpy as np
from PIL import Image, ImageDraw, ImageFont

frames_dir, reel_json, out_dir, ffmpeg = sys.argv[1:5]
FPS = 20
R = json.load(open(reel_json))
files = sorted(glob.glob(os.path.join(frames_dir, "*.png")))
print("frames", len(files))


def dark_fraction(p):
    a = np.asarray(Image.open(p).convert("RGB"), dtype=np.float32)
    h, w, _ = a.shape
    c = a[int(h * 0.12):int(h * 0.95), int(w * 0.2):int(w * 0.8)]
    luma = c @ np.array([0.299, 0.587, 0.114], dtype=np.float32)
    return float((luma < 45).mean())


d = np.array([dark_fraction(p) for p in files])
np.save(os.path.join(out_dir, "dark.npy"), d)
hidden = d < 0.002
# runs of hidden frames lasting 0.6 to 1.4 s
runs, i = [], 0
while i < len(hidden):
    if hidden[i]:
        j = i
        while j < len(hidden) and hidden[j]:
            j += 1
        # a marker lasts about 1 s; a run in the first 30 s may be longer (recording started before the King spawned, and
        # his loop starts with its marker at the spawn), so it counts too
        if 0.6 * FPS <= j - i <= 1.4 * FPS or (i < 30 * FPS and j - i >= 0.6 * FPS):
            runs.append((i, j))
        i = j
    else:
        i += 1
print("marker runs (frame start, end):", runs, "dark range", d.min(), d.max())
assert runs, "no marker found"
# use the first marker that has a full loop after it
period = R["total"] * FPS
start = None
for a, b in runs:
    if b + (R["total"] - R["mark"]) * FPS <= len(files):
        start = b
        break
assert start is not None, "no full loop after a marker"
if len(runs) >= 2:
    print("measured loop %.2f s, expected %.2f s" % ((runs[1][1] - runs[0][1]) / FPS, R["total"]))


def frame_at(reel_t):
    k = int(round(start + (reel_t - R["mark"]) * FPS))
    return files[min(max(k, 0), len(files) - 1)]


CROP = (200, 125, 1000, 575)   # 800 x 450 around the King, scaled 1.6x
SQ = (370, 115, 830, 575)
font_big = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 64)
font_mid = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 30)
font_small = ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 20)

PHASE = {}
ph = "duel"
for s in R["segments"]:
    n = s["name"]
    if n == "phase_enter_court":
        ph = "court"
    if n == "phase_enter_hollow":
        ph = "hollow"
    PHASE[n] = ph

seq = os.path.join(out_dir, "seq")
shutil.rmtree(seq, ignore_errors=True)
os.makedirs(seq)
count = [0]


def emit(img):
    count[0] += 1
    img.save(os.path.join(seq, "%05d.png" % count[0]))


def card(lines, frames=FPS):
    img = Image.new("RGB", (1280, 720), (14, 12, 20))
    dr = ImageDraw.Draw(img)
    fonts = [font_big, font_mid, font_small, font_small]
    cols = [(230, 220, 160), (170, 200, 210), (150, 150, 150), (150, 150, 150)]
    for k, ln in enumerate(lines):
        dr.text((640, [300, 380, 440, 475][k]), ln, font=fonts[k], fill=cols[k], anchor="mm")
    dr.text((640, 680), "encounter:hollow_king  -  played in game (Minecraft 1.21.1, GeckoLib)", font=font_small, fill=(110, 110, 120), anchor="mm")
    for _ in range(frames):
        emit(img)


def captioned(path, seg, t_in):
    img = Image.open(path).convert("RGB").crop(CROP).resize((1280, 720), Image.LANCZOS)
    dr = ImageDraw.Draw(img)
    sp = seg.get("speed", 1.0)
    label = "%s   t=%.2f s%s" % (seg["name"], t_in, "   x%.2f slow motion" % sp if sp != 1 else "   (pass %d)" % seg.get("rep", 1))
    dr.rectangle((0, 664, 1280, 720), fill=(0, 0, 0))
    dr.text((16, 692), label, font=font_mid, fill=(255, 230, 120) if sp == 1 else (140, 220, 255), anchor="lm")
    dr.text((1264, 692), "in game  |  phase: " + PHASE[seg["name"]], font=font_small, fill=(180, 200, 210), anchor="rm")
    return img


segs = R["segments"]
# groups: consecutive segments up to and including a non-windup clip
groups, cur = [], []
for seg in segs:
    cur.append(seg)
    if not seg["name"].endswith("_windup"):
        groups.append(cur)
        cur = []
key_frames = []
strips = os.path.join(out_dir, "strips")
os.makedirs(strips, exist_ok=True)
slow_started = False
full = [g for g in groups if g[0].get("speed", 1) == 1 and g[0].get("rep", 1) == 1]
for gi, g in enumerate(groups):
    sp, rep = g[0].get("speed", 1.0), g[0].get("rep", 1)
    if sp != 1 and not slow_started:
        slow_started = True
        card(["slow motion: x%.2f" % sp, "every attack again, windup then release", "the damage lands on the release's first frame",
              "(the leap's slam lands when he touches down, about 1 s in)"], FPS * 2)
    if rep == 1:
        names = " -> ".join(s["name"] for s in g)
        L = sum(s["length"] for s in g) * sp
        card([names if len(names) < 34 else g[0]["name"].rsplit("_", 1)[0], "phase: %s   |   %.2f s%s" % (PHASE[g[0]["name"]], L,
              "" if sp == 1 else "  (shown x%.2f)" % sp), (names if len(names) >= 34 else "") or
              ("played twice" if sp == 1 else "slow motion"), ""], FPS if sp == 1 else FPS // 2 * 3)
    for seg in g:
        n = seg["name"]
        last = seg is g[-1]
        tail = (R["hold"] if sp == 1 else R["hold"] / 2) if last else 0.0
        nfr = int(round((seg["length"] + tail) * FPS)) + (1 if last else 0)
        for k in range(nfr):
            t = k / FPS
            emit(captioned(frame_at(seg["start"] + t), seg, min(t, seg["length"]) * sp))
        Lc = seg["length"] * sp
        if sp == 1 and rep == 1:
            if n.endswith("_release"):
                kt = min(0.3, Lc * 0.3)
            elif n == "death":
                kt = Lc * 0.98
            elif n.endswith("_windup"):
                kt = Lc * 0.97
            else:
                kt = Lc * 0.5
            key_frames.append((n, frame_at(seg["start"] + kt)))
        if sp != 1:
            # frame strip from the game: one tile per game tick (0.05 s of the clip), numbered by tick
            ticks = int(round(Lc / 0.05)) + 1
            T2, cols2 = 200, 12
            rows2 = (ticks + cols2 - 1) // cols2
            st = Image.new("RGB", (cols2 * T2, rows2 * (T2 + 18)), (14, 12, 20))
            dr2 = ImageDraw.Draw(st)
            for k in range(ticks):
                im = Image.open(frame_at(seg["start"] + min(k * 0.05 / sp, seg["length"]))).convert("RGB").crop(SQ).resize((T2, T2), Image.LANCZOS)
                x, y = (k % cols2) * T2, (k // cols2) * (T2 + 18)
                st.paste(im, (x, y))
                dr2.text((x + 4, y + T2 + 9), "%s f%d  %.2fs" % (n.replace("_windup", " W").replace("_release", " R"), k, k * 0.05),
                         font=ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 13), fill=(230, 220, 160), anchor="lm")
            st.save(os.path.join(strips, n + ".jpg"), quality=85)

mp4 = os.path.join(out_dir, "hollow_king_clips_ingame.mp4")
subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-framerate", str(FPS), "-i", os.path.join(seq, "%05d.png"),
                "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20", "-preset", "slow", "-movflags", "+faststart", mp4], check=True)
print("video", mp4, os.path.getsize(mp4) // 1024, "KB", count[0], "frames", "%.1f s" % (count[0] / FPS))

# contact sheet: the centre of each key frame
T = 240
cols = 8
rows = (len(key_frames) + cols - 1) // cols
sheet = Image.new("RGB", (cols * T, rows * (T + 22)), (14, 12, 20))
dr = ImageDraw.Draw(sheet)
for i, (n, p) in enumerate(key_frames):
    im = Image.open(p).convert("RGB")
    tile = im.crop(SQ).resize((T, T), Image.LANCZOS)
    x, y = (i % cols) * T, (i // cols) * (T + 22)
    sheet.paste(tile, (x, y))
    dr.text((x + T // 2, y + T + 11), n, font=ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 14), fill=(230, 220, 160), anchor="mm")
sp = os.path.join(out_dir, "hollow_king_clips_contact_sheet.jpg")
sheet.save(sp, quality=88)
print("sheet", sp, sheet.size)
