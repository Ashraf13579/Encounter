"""Burns the labels clip_sheet.py wrote (<sheet>.json) into its sheet: `python tools/blender/label_sheet.py <sheet.png> [out.jpg]`."""
import json
import os
import sys

from PIL import Image, ImageDraw


def main(path, out=None):
    meta = json.load(open(os.path.splitext(path)[0] + ".json"))
    im = Image.open(path).convert("RGB")
    d = ImageDraw.Draw(im)
    cols, px = meta["cols"], meta["panel"]
    for i, lab in enumerate(meta["labels"]):
        r, c = divmod(i, cols)
        if not lab:
            continue
        x, y = c * px + 4, r * px + 3
        d.rectangle([x - 2, y - 1, x + 7 * len(lab), y + 12], fill=(255, 255, 255))
        d.text((x, y), lab, fill=(0, 0, 0))
    for c in range(1, cols):
        d.line([(c * px, 0), (c * px, im.height)], fill=(150, 150, 150))
    for r in range(1, im.height // px):
        d.line([(0, r * px), (im.width, r * px)], fill=(150, 150, 150))
    im.save(out or os.path.splitext(path)[0] + ".jpg", quality=88)


if __name__ == "__main__":
    main(*sys.argv[1:])
