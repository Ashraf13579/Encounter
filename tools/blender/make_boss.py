"""One command per boss model: export the GeckoLib files, run the quality gates, render the silhouette test and the pose
preview in Blender, and optionally install the files into the game's encounter_models folder (hot reload, D34).

  python tools/blender/make_boss.py <script> [--id ID] [--out DIR] [--no-render]
                                    [--install GAME_DIR [--as MODEL_ID]] [--uninstall GAME_DIR [--as MODEL_ID]]

  <script>     a model script in tools/blender with build() -> (model, clips, meta), e.g. biped_template
  --out        default tools/blender/out/<id> (ignored by git)
  --install    copies the 4 files to GAME_DIR/encounter_models/assets/<ns>/{geo,animations,textures}/entity/<as>.*
               (GAME_DIR is runs/client in this repo); then /encounter_models reload in game, or start the client
  --as         the model id to install as (default encounter:<id>); encounter:sample_geo replaces the test_geo boss's look
  --uninstall  removes exactly those 4 files again
  --ship REPO  copies the 4 files into REPO/src/main/resources/assets/<ns>/... under the --as id, and the geo and animation
               files into REPO/src/main/resources/data/<ns>/encounter/rig/ (the server rig copy that bone parts and grips need,
               D41): the release files. Refused when a gate fails, like --install.
  --showcase   (judging only) writes the files with idle AND walk replaced by one loop through every clip, then gates are
               skipped for the animation set; install it to see every clip in GeckoLib itself before the code can trigger them

Needs Python 3 with numpy (Blender's own python works too: "<Blender>/4.5/python/bin/python.exe"). Rendering needs Blender 4.5;
set BLENDER to its blender.exe if it is not in the default place. Exit code 1 when a gate fails: the files are still written
(so they can be inspected) but --install refuses.
"""
import argparse
import importlib
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gates  # noqa: E402

BLENDER = os.environ.get("BLENDER", r"C:\Program Files\Blender Foundation\Blender 4.5\blender.exe")


def targets(game_dir, model_id):
    ns, name = model_id.split(":", 1) if ":" in model_id else ("encounter", model_id)
    base = os.path.join(game_dir, "encounter_models", "assets", ns)
    return {"geo": os.path.join(base, "geo", "entity", name + ".geo.json"),
            "anim": os.path.join(base, "animations", "entity", name + ".animation.json"),
            "tex": os.path.join(base, "textures", "entity", name + ".png"),
            "glow": os.path.join(base, "textures", "entity", name + "_glowmask.png")}


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("script")
    ap.add_argument("--id", default="")
    ap.add_argument("--out", default="")
    ap.add_argument("--no-render", action="store_true")
    ap.add_argument("--install", default="")
    ap.add_argument("--uninstall", default="")
    ap.add_argument("--as", dest="as_id", default="")
    ap.add_argument("--showcase", action="store_true")
    ap.add_argument("--ship", default="")
    ap.add_argument("--strips", default="", help="filmstrip contact sheets of every clip: views, e.g. side,front34")
    ap.add_argument("--clips", default="", help="with --strips: only these clips (comma list)")
    a = ap.parse_args(argv)

    mod = importlib.import_module(a.script)
    meta = getattr(mod, "META", {})
    fid = a.id or meta.get("id") or a.script
    as_id = a.as_id or "encounter:" + fid

    if a.uninstall:
        for p in targets(a.uninstall, as_id).values():
            if os.path.exists(p):
                os.remove(p)
                print("removed", p)
        return 0

    model, clips, meta = mod.build()
    out = a.out or os.path.join(HERE, "out", fid + ("_showcase" if a.showcase else ""))
    extra = None
    if a.showcase:
        import encounter_kit as K
        # idle and walk are seen in game anyway; the others in a loop short enough for the harness's golem shots, which run
        # from about 2 s to 7 s after the boss appears: hit and phase_enter first, so the windup/release fall inside that window
        first = [n for n in ("hit", "phase_enter") if any(c.name == n for c in clips)]
        names = first + [c.name for c in clips if c.name not in ("idle", "walk", "death", *first)] + ["death"]
        sc = K.showcase(clips, names, gap=0.15)
        extra = {"idle": sc, "walk": sc}
        print("showcase loop %.1f s: %s (judging only: its gates fail on purpose)" % (sc.length, ", ".join(names)))
    paths = model.export(out, clips, fid, extra)
    print("exported:", ", ".join(os.path.basename(p) for p in paths.values()), "->", out)

    R, info = gates.run(out, fid, meta.get("body", "biped"), meta.get("scale", 1.0), meta.get("glow_bones", []))
    report = os.path.join(out, fid + "_gates.md")
    txt = R.text()
    verdict = "GATES FAILED" if R.failed() else "ALL GATES PASSED"
    print(txt)
    print("%s  (%s)" % (verdict, ", ".join("%s %s" % kv for kv in info.items())))
    with open(report, "w") as f:
        f.write("# Quality gates: %s (%s, scale %g)\n\n```\n%s\n```\n\n%s  (%s)\n" % (fid, meta.get("body"), meta.get("scale", 1),
                txt, verdict, ", ".join("%s %s" % kv for kv in info.items())))

    if not a.no_render:
        if not os.path.exists(BLENDER):
            print("Blender not found at %s (set BLENDER): no silhouette render" % BLENDER)
        else:
            cmd = [BLENDER, "-b", "--factory-startup", "-P", os.path.join(HERE, "blender_view.py"), "--", out, fid,
                   ",".join(c.name for c in clips)]
            r = subprocess.run(cmd, capture_output=True, text=True)
            lines = [l for l in r.stdout.splitlines() if l.startswith("[view]")]
            print("\n".join(lines) or r.stdout[-2000:])
            if r.returncode != 0:
                print(r.stderr[-2000:])
                return 1

    if a.strips:
        import json as _json
        import tempfile
        anims = _json.load(open(paths["anim"]))["animations"]
        names = [n for n in (a.clips.split(",") if a.clips else [c.name for c in clips]) if n in anims]
        spec = ",".join("%s:%d" % (n, max(4, min(16, int(round(anims[n]["animation_length"] / 0.1)) + 1))) for n in names)
        for view in a.strips.split(","):
            tmp = tempfile.mkdtemp(prefix="strip_")
            r = subprocess.run([BLENDER, "-b", "--factory-startup", "-P", os.path.join(HERE, "blender_strip.py"), "--", out, fid, tmp,
                                view, spec, "300"], capture_output=True, text=True)
            if r.returncode != 0:
                print(r.stdout[-1500:], r.stderr[-1500:])
                return 1
            sheet = os.path.join(out, "%s_strips_%s.jpg" % (fid, view))
            subprocess.run([sys.executable, os.path.join(HERE, "strip_sheet.py"), tmp, sheet, "%s: every clip, every 0.1 s" % fid])
            shutil.rmtree(tmp, ignore_errors=True)
            print("strips:", sheet)
    if R.failed() and not a.showcase:
        print("not installed: fix the failed gates first")
        return 1
    if a.ship:
        if a.showcase:
            print("not shipped: a showcase build is for judging only")
            return 1
        ns, name = as_id.split(":", 1) if ":" in as_id else ("encounter", as_id)
        res = os.path.join(a.ship, "src", "main", "resources")
        dests = {k: os.path.join(res, "assets", ns, os.path.relpath(p, os.path.join(a.ship, "encounter_models", "assets", ns)))
                 for k, p in targets(a.ship, as_id).items()}
        dests["rig_geo"] = os.path.join(res, "data", ns, "encounter", "rig", name + ".geo.json")
        dests["rig_anim"] = os.path.join(res, "data", ns, "encounter", "rig", name + ".animation.json")
        src = dict(paths, rig_geo=paths["geo"], rig_anim=paths["anim"])
        for k, dst in dests.items():
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copyfile(src[k], dst)
            print("shipped", dst)
    if a.install:
        for k, dst in targets(a.install, as_id).items():
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copyfile(paths[k], dst)
            print("installed", dst)
    return 0


if __name__ == "__main__":
    sys.exit(main())
