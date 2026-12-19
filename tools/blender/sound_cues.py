"""Sound cue finder (0.6): reads an exported model and lists, per clip, the frames (20 fps) where each foot lands (its lowest corner
reaches the floor after being 1.5 units or more above it) and where a named bone's speed peaks (a jaw opening, a tail whip). Used to
write docs/sounds/<id>_SOUNDS.md so every sound sits on the frame the motion makes it.

python sound_cues.py <folder> <id> [bone ...]"""
import json
import sys

import numpy as np

import encounter_kit as K
from quad_kit import gpiv

folder, fid = sys.argv[1], sys.argv[2]
bones = sys.argv[3:] or ["jaw", "tail_4", "head"]
geo = json.load(open("%s/%s.geo.json" % (folder, fid)))["minecraft:geometry"][0]["bones"]
anims = json.load(open("%s/%s.animation.json" % (folder, fid)))["animations"]
feet = [b["name"] for b in geo if b["name"].endswith("_foot")]
by = {b["name"]: b for b in geo}

for name, an in anims.items():
    L = an["animation_length"]
    n = int(round(L * 20))
    low = {f: [] for f in feet}
    pos = {b: [] for b in bones if b in by}
    for k in range(n + 1):
        pose = K.sample_pose(an, k / 20)
        pc = K.posed_cubes(geo, pose)
        mats = K.fk(geo, pose)
        for f in feet:
            low[f].append(min(p[:, 1].min() for b, _k, p in pc if b == f))
        for b in pos:
            pos[b].append((mats[b] @ np.append(gpiv(by[b]), 1.0))[:3])
    out = []
    for f in feet:
        y = low[f]
        up = False
        for k in range(1, len(y)):
            if y[k] > 1.5:
                up = True
            if up and y[k] < 0.4:
                out.append("%s lands f%d (%.2fs)" % (f.replace("_foot", ""), k, k / 20))
                up = False
    for b, ps in pos.items():
        ps = np.array(ps)
        if len(ps) < 3:
            continue
        v = np.linalg.norm(np.diff(ps, axis=0), axis=1) * 20
        k = int(v.argmax())
        if v[k] > 20:
            out.append("%s fastest f%d (%.2fs, %.0f u/s)" % (b, k + 1, (k + 1) / 20, v[k]))
    print("%s (%.2fs, %d frames): %s" % (name, L, n, "; ".join(out) if out else "-"))
