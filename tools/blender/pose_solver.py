"""Key-pose solver for biped bosses: give the body (hips, torso, head, legs), where the sword hand and the sword's point must be,
and it finds the right arm (arm, forearm, hand, item) angles; with two hands it also puts the left hand on the grip. The feet are
planted first (the shins' lowest point at y 0), the same foot lock the clips use. Pure numpy (a small Nelder-Mead), no scipy.

  python tools/blender/pose_solver.py hollow_king [KEY ...]       prints KEY = {...} to paste into the model script

The model script provides KEY_TARGETS = {name: (body, hand, point, roll, two_handed, left_hand_target_or_None)} and the item
points ITEM_GRIP, ITEM_POINT, ITEM_LEFT_GRIP (model units, in the item bone's rest frame) and LEFT_HAND (the left fist's point).
Used for the Hollow King (D71): hand-tuning 7 angles per pose until a 33-unit blade lands on a spot is slow and never exact.
"""
import importlib
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402


def nelder_mead(f, x0, step=25.0, iters=1500):
    n = len(x0)
    pts = [np.array(x0, float)] + [np.array(x0, float) + step * np.eye(n)[i] for i in range(n)]
    vals = [f(p) for p in pts]
    for _ in range(iters):
        o = np.argsort(vals)
        pts, vals = [pts[i] for i in o], [vals[i] for i in o]
        c = np.mean(pts[:-1], axis=0)
        xr = c + (c - pts[-1])
        fr = f(xr)
        if fr < vals[0]:
            xe = c + 2 * (c - pts[-1])
            fe = f(xe)
            pts[-1], vals[-1] = (xe, fe) if fe < fr else (xr, fr)
        elif fr < vals[-2]:
            pts[-1], vals[-1] = xr, fr
        else:
            xc = c + 0.5 * (pts[-1] - c)
            fc = f(xc)
            if fc < vals[-1]:
                pts[-1], vals[-1] = xc, fc
            else:
                pts = [pts[0] + 0.5 * (p - pts[0]) for p in pts]
                vals = [f(p) for p in pts]
    i = int(np.argmin(vals))
    return pts[i], vals[i]


class Solver:
    def __init__(self, mod):
        M = mod.build_model()
        M.paint()
        self.G, self.mod = M.to_geo_bones(), mod

    def world(self, pose, bone, p):
        v = K.fk(self.G, pose)[bone] @ np.array([-p[0], p[1], p[2], 1.0])
        return np.array([-v[0], v[1], v[2]])

    @staticmethod
    def kit(d):
        return {k: {"rot": tuple(v[:3]), "pos": tuple(v[3:6]) if len(v) > 3 else (0, 0, 0)} for k, v in d.items()}

    def lock(self, body):
        low = min(c[:, 1].min() for b, _k, c in K.posed_cubes(self.G, self.kit(body)) if b in ("right_shin", "left_shin"))
        body = dict(body)
        h = (list(body.get("hips", (0, 0, 0))) + [0, 0, 0, 0, 0, 0])[:6]
        h[4] -= low
        body["hips"] = tuple(h)
        return body

    def solve(self, name, body, hand, point, roll=0, two=False, left=None):
        m = self.mod
        body = self.lock(dict(body))
        hand, point = np.array(hand, float), np.array(point, float)

        def mk(x):
            d = dict(body)
            d["right_arm"], d["right_forearm"], d["right_hand"] = (x[0], x[1], x[2]), (x[3], 0, 0), (x[6], 0, 0)
            d["right_item"] = (x[4], x[5], roll)
            return d

        def f(x):
            d = self.kit(mk(x))
            e = np.sum((self.world(d, "right_item", m.ITEM_GRIP) - hand) ** 2) + np.sum((self.world(d, "right_item", m.ITEM_POINT) - point) ** 2)
            pen = 0.002 * (0.1 * x[0] ** 2 + x[1] ** 2 + x[2] ** 2 + 0.3 * x[4] ** 2 + 0.3 * x[5] ** 2 + 4 * x[6] ** 2)
            pen += 50 * max(0, x[3]) ** 2 + 50 * max(0, -150 - x[3]) ** 2 + 5 * max(0, abs(x[6]) - 35) ** 2   # elbows bend one way
            return e + pen
        best = None
        for s in range(6):
            x0 = np.array((-30, 0, 10, -30, 0, 40, 0), float) + np.random.default_rng(s).uniform(-40, 40, 7) * (s > 0)
            x, v = nelder_mead(f, x0)
            if best is None or v < best[1]:
                best = (x, v)
        x = best[0]
        out = dict(body)
        out.update(mk(x))
        d = self.kit(out)
        msg = "%s: error %.2f, hand %s, point %s" % (name, best[1], np.round(self.world(d, "right_item", m.ITEM_GRIP), 1),
                                                    np.round(self.world(d, "right_item", m.ITEM_POINT), 1))
        if two or left is not None:
            tgt = self.world(d, "right_item", m.ITEM_LEFT_GRIP) if left is None else np.array(left, float)

            def g(y):
                dd = dict(out)
                dd["left_arm"], dd["left_forearm"] = (y[0], y[1], y[2]), (y[3], 0, 0)
                return np.sum((self.world(self.kit(dd), "left_hand", m.LEFT_HAND) - tgt) ** 2) + 0.002 * (y[1] ** 2 + y[2] ** 2) \
                    + 50 * max(0, y[3]) ** 2
            bl = None
            for s in range(6):
                y0 = np.array([-60, 0, -20, -40], float) + np.random.default_rng(s).uniform(-50, 50, 4) * (s > 0)
                y, v = nelder_mead(g, y0)
                if bl is None or v < bl[1]:
                    bl = (y, v)
            out["left_arm"], out["left_forearm"] = tuple(bl[0][:3]), (bl[0][3], 0, 0)
            msg += ", left hand error %.2f" % bl[1]
        print(msg, file=sys.stderr, flush=True)
        return {k: [round(float(a), 1) for a in v] for k, v in out.items()}


def main(argv):
    mod = importlib.import_module(argv[0])
    S = Solver(mod)
    names = argv[1:] or list(mod.KEY_TARGETS)
    res = {n: S.solve(n, *mod.KEY_TARGETS[n]) for n in names}
    print("KEY = " + json.dumps(res, separators=(",", ":")).replace("],\"", "],\n    \"").replace("},\"", "},\n\"").replace("[", "(").replace("]", ")"))


if __name__ == "__main__":
    main(sys.argv[1:])
