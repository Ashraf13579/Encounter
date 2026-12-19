"""Cuts the in-game recording of the reel loop into one captioned video and a contact sheet (0.6: the Behemoth's reel, from
build_reel_quad.py; reads the boss id, phases, crop, takes and slow-motion flags from reel.json. The King's reel uses process.py).
python process_quad.py FRAMES_DIR REEL_JSON OUT_DIR FFMPEG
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
        if 0.6 * FPS <= j - i <= 1.4 * FPS:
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


BOSS = R.get("id", "hollow_king")
CROP = tuple(R.get("crop", (200, 125, 1000, 575)))   # default: 800 x 450 around the King, scaled 1.6x
SQ = tuple(R.get("square", (370, 115, 830, 575)))
font_big = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 64)
font_mid = ImageFont.truetype("C:/Windows/Fonts/consolab.ttf", 30)
font_small = ImageFont.truetype("C:/Windows/Fonts/consola.ttf", 20)

PHASE = {}
STARTS = R.get("phase_starts", {"phase_enter_court": "court", "phase_enter_hollow": "hollow"})   # clip that starts a phase -> phase
ph = R.get("first_phase", "duel")
for s in R["segments"]:
    n = s["name"]
    ph = STARTS.get(n, ph)
    PHASE.setdefault(n, ph)

seq = os.path.join(out_dir, "seq")
shutil.rmtree(seq, ignore_errors=True)
os.makedirs(seq)
count = [0]


def emit(img):
    count[0] += 1
    img.save(os.path.join(seq, "%05d.png" % count[0]))


def title_card(seg, idx, total):
    n = seg["name"]
    slow = seg.get("slow", 1.0)
    img = Image.new("RGB", (1280, 720), (14, 12, 20))
    dr = ImageDraw.Draw(img)
    dr.text((640, 300), n + ("  (slow x%.1f)" % slow if slow != 1.0 else ""), font=font_big, fill=(230, 220, 160), anchor="mm")
    sub = "phase: %s   |   %.2f s%s   |   clip %d of %d" % (PHASE[n], seg["length"] / seg["reps"] * slow,
                                                          (" (x%d)" % seg["reps"]) if seg["reps"] > 1 else "", idx, total)
    if seg.get("take"):
        sub += "   |   take %d" % seg["take"]
    dr.text((640, 380), sub, font=font_mid, fill=(170, 200, 210), anchor="mm")
    if n.endswith("_windup"):
        dr.text((640, 440), "windup: its release follows straight after", font=font_small, fill=(150, 150, 150), anchor="mm")
    if seg.get("note"):
        dr.text((640, 470), seg["note"], font=font_small, fill=(150, 150, 150), anchor="mm")
    elif n == "phase_enter" and BOSS == "hollow_king":
        dr.text((640, 440), "the default phase_enter is the court's clip", font=font_small, fill=(150, 150, 150), anchor="mm")
    dr.text((640, 680), "encounter:" + BOSS + "  -  played in game (Minecraft 1.21.1, GeckoLib)", font=font_small, fill=(110, 110, 120), anchor="mm")
    for _ in range(FPS):
        emit(img)


def captioned(path, seg, t_in):
    img = Image.open(path).convert("RGB").crop(CROP).resize((1280, 720), Image.LANCZOS)
    dr = ImageDraw.Draw(img)
    slow = seg.get("slow", 1.0)
    label = "%s   t=%.2f s" % (seg["name"], t_in * slow) + ("   SLOW x%.1f" % slow if slow != 1.0 else "")
    dr.rectangle((0, 664, 1280, 720), fill=(0, 0, 0))
    dr.text((16, 692), label, font=font_mid, fill=(255, 230, 120), anchor="lm")
    dr.text((1264, 692), "in game  |  phase: " + PHASE[seg["name"]], font=font_small, fill=(180, 200, 210), anchor="rm")
    return img


segs = R["segments"]
key_frames = []
for idx, seg in enumerate(segs, 1):
    n = seg["name"]
    title_card(seg, idx, len(segs))
    # a windup runs straight into its release: show the windup, then its release with no break other than the release's card
    tail = 0.0 if n.endswith("_windup") else R["hold"]
    nfr = int(round((seg["length"] + tail) * FPS)) + 1
    for k in range(nfr):
        t = k / FPS
        emit(captioned(frame_at(seg["start"] + t), seg, min(t, seg["length"])))
    # key pose for the sheet
    L = seg["length"] / seg["reps"]
    frac = {"windup": 0.97}.get(n.rsplit("_", 1)[-1], None)
    if n.endswith("_release"):
        kt = min(0.3, L * 0.3)
    elif n == "death":
        kt = L * 0.98
    elif frac:
        kt = L * frac
    else:
        kt = L * 0.5
    if seg.get("take", 1) == 1 and seg.get("slow", 1.0) == 1.0:
        key_frames.append((n, frame_at(seg["start"] + kt)))

mp4 = os.path.join(out_dir, BOSS + "_clips_ingame.mp4")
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
sp = os.path.join(out_dir, BOSS + "_clips_contact_sheet.jpg")
sheet.save(sp, quality=88)
print("sheet", sp, sheet.size)
