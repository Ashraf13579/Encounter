"""Blender filmstrips of EXPORTED clips (0.6): every clip as a row of frames from one camera, with a ground grid, so the motion can
be judged frame by frame before the game (knees dropping, feet staying planted, overlap). Composed into a labelled sheet by
strip_sheet.py (run by make_boss.py --strips).

  blender -b --factory-startup -P tools/blender/blender_strip.py -- <folder> <id> <out_dir> <view> <clip:n,clip:n,...> [px]

view: side (true side, orthographic: shows knees, hips and feet against the ground lines), front34, back34, top.
Writes <out_dir>/<clip>__<k>.png and <out_dir>/frames.json (clip -> [times]).
"""
import json
import math
import os
import sys

import bpy
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import blender_view as BV  # noqa: E402  (mesh building and materials; its main() only runs as a script)


def ground(lo, hi):
    """A light floor with a line every block (16 units) across the walking direction: a sliding foot shows against it."""
    mat = bpy.data.materials.new("floor")
    mat.use_nodes = True
    mat.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0.55, 0.6, 0.5, 1)
    verts, faces = [], []
    x0, x1 = lo[0] - 3, hi[0] + 3
    y0, y1 = lo[1] - 4, hi[1] + 4
    n0 = len(verts)
    verts += [(x0, y0, -0.01), (x1, y0, -0.01), (x1, y1, -0.01), (x0, y1, -0.01)]
    faces.append((n0, n0 + 1, n0 + 2, n0 + 3))
    me = bpy.data.meshes.new("floor")
    me.from_pydata(verts, [], faces)
    me.materials.append(mat)
    ob = bpy.data.objects.new("floor", me)
    bpy.context.scene.collection.objects.link(ob)
    lm = bpy.data.materials.new("lines")
    lm.use_nodes = True
    lm.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0.15, 0.17, 0.15, 1)
    verts, faces = [], []
    y = math.floor(y0)
    while y <= y1:
        n0 = len(verts)
        verts += [(x0, y - 0.02, 0.0), (x1, y - 0.02, 0.0), (x1, y + 0.02, 0.0), (x0, y + 0.02, 0.0)]
        faces.append((n0, n0 + 1, n0 + 2, n0 + 3))
        y += 1.0
    me = bpy.data.meshes.new("lines")
    me.from_pydata(verts, [], faces)
    me.materials.append(lm)
    ob = bpy.data.objects.new("lines", me)
    bpy.context.scene.collection.objects.link(ob)


def camera(lo, hi, view, px):
    c = (lo + hi) / 2
    size = float(max(hi[1] - lo[1], hi[2] - lo[2], hi[0] - lo[0])) * 1.1
    d = {"side": (-1, 0, 0.0), "front34": (-0.62, 0.72, 0.3), "back34": (-0.62, -0.72, 0.3), "top": (0, 0.01, 1),
         "front": (0, 1, 0.05)}[view]
    d = np.array(d, float)
    d /= np.linalg.norm(d)
    cd = bpy.data.cameras.new("cam")
    cd.type = "ORTHO"
    cd.ortho_scale = size
    cam = bpy.data.objects.new("cam", cd)
    bpy.context.scene.collection.objects.link(cam)
    cam.location = tuple(c + d * size * 3)
    from mathutils import Vector
    cam.rotation_euler = (Vector(tuple(c)) - cam.location).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.camera = cam
    sc = bpy.context.scene
    sc.render.resolution_x = sc.render.resolution_y = px


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    folder, fid, out_dir, view, spec = argv[:5]
    px = int(argv[5]) if len(argv) > 5 else 360
    os.makedirs(out_dir, exist_ok=True)
    for ob in list(bpy.data.objects):
        bpy.data.objects.remove(ob, do_unlink=True)
    if bpy.context.scene.world is None:
        bpy.context.scene.world = bpy.data.worlds.new("World")
    geo = json.load(open(os.path.join(folder, fid + ".geo.json")))["minecraft:geometry"][0]
    anims = json.load(open(os.path.join(folder, fid + ".animation.json")))["animations"]
    bones = geo["bones"]
    tw, th = geo["description"]["texture_width"], geo["description"]["texture_height"]
    mat = BV.texture_material(os.path.join(folder, fid + ".png"))
    # frame the camera on the union of every requested pose, so all frames share one scale and the ground stays put
    jobs = []
    for item in spec.split(","):
        name, n = item.split(":")
        if name not in anims:
            continue
        L = anims[name]["animation_length"]
        n = int(n)
        jobs.append((name, [L * k / max(n - 1, 1) for k in range(n)]))
    lo, hi = np.full(3, 1e9), np.full(3, -1e9)
    for name, ts in jobs:
        for t in ts[::max(1, len(ts) // 4)] + [ts[-1]]:
            pts = np.concatenate([p for _b, _k, p in K.posed_cubes(bones, K.sample_pose(anims[name], t))])
            b = np.array([BV.to_blender(p) for p in pts])
            lo, hi = np.minimum(lo, b.min(axis=0)), np.maximum(hi, b.max(axis=0))
    lo[2] = min(lo[2], 0.0)
    ground(lo, hi)
    camera(lo - 0.3, hi + 0.3, view, px)
    sc = bpy.context.scene
    sc.render.engine = "BLENDER_WORKBENCH"
    sh = sc.display.shading
    sh.light, sh.color_type = "STUDIO", "TEXTURE"
    sh.show_shadows = True
    sh.background_type = "WORLD"
    sc.world.color = (0.8, 0.85, 0.9)
    sc.render.image_settings.file_format = "PNG"
    table = {}
    for name, ts in jobs:
        table[name] = ts
        for k, t in enumerate(ts):
            o = BV.build_mesh("model_f", bones, K.sample_pose(anims[name], t), tw, th, mat)
            sc.render.filepath = os.path.join(out_dir, "%s__%02d.png" % (name, k))
            bpy.ops.render.render(write_still=True)
            bpy.data.objects.remove(o, do_unlink=True)
        print("[strip]", name, len(ts), "frames", flush=True)
    json.dump({"view": view, "clips": table}, open(os.path.join(out_dir, "frames.json"), "w"), indent=1)


main()
