"""Which bones break a windup -> release seam (debug helper): python seam.py <folder> <id> <ability>"""
import json, sys, encounter_kit as K
d, fid, ab = sys.argv[1:4]
a = json.load(open("%s/%s.animation.json" % (d, fid)))["animations"]
w, r = a[ab + "_windup"], a[ab + "_release"]
pw, pr = K.sample_pose(w, w["animation_length"]), K.sample_pose(r, 0)
for b in sorted(set(pw) | set(pr)):
    for ch in ("rot", "pos"):
        va, vb = pw.get(b, {}).get(ch, (0, 0, 0)), pr.get(b, {}).get(ch, (0, 0, 0))
        if max(abs(va[k] - vb[k]) for k in range(3)) > 1.0:
            print(ab, b, ch, [round(x, 1) for x in va], [round(x, 1) for x in vb])
