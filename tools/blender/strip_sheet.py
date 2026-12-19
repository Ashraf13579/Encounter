"""Composes blender_strip.py frames into one labelled contact sheet: one row per clip, the time under each frame (seconds and
20 fps frame number), so a review can point at "frame 14 of charge_release". Needs Pillow.

  python tools/blender/strip_sheet.py <frames_dir> <out.jpg> [title]
"""
import json
import os
import sys

from PIL import Image, ImageDraw, ImageFont


def main(argv):
    d, out = argv[0], argv[1]
    title = argv[2] if len(argv) > 2 else ""
    meta = json.load(open(os.path.join(d, "frames.json")))
    rows = list(meta["clips"].items())
    sample = Image.open(os.path.join(d, "%s__00.png" % rows[0][0]))
    w, h = sample.size
    cols = max(len(ts) for _n, ts in rows)
    lab, head = 18, 30 if title else 0
    sheet = Image.new("RGB", (cols * w + 150, head + len(rows) * (h + lab)), (24, 24, 28))
    dr = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype("arial.ttf", 13)
        big = ImageFont.truetype("arialbd.ttf", 18)
    except OSError:
        font = big = ImageFont.load_default()
    if title:
        dr.text((8, 5), title + "   (view: %s)" % meta["view"], fill=(235, 235, 235), font=big)
    for r, (name, ts) in enumerate(rows):
        y = head + r * (h + lab)
        dr.text((6, y + h // 2 - 8), name, fill=(240, 220, 160), font=font)
        for k, t in enumerate(ts):
            im = Image.open(os.path.join(d, "%s__%02d.png" % (name, k))).convert("RGB")
            sheet.paste(im, (150 + k * w, y))
            dr.text((150 + k * w + 4, y + h + 1), "%.2fs  f%d" % (t, round(t * 20)), fill=(200, 200, 200), font=font)
    sheet.save(out, quality=88)
    print("sheet", out, sheet.size)


if __name__ == "__main__":
    main(sys.argv[1:])
