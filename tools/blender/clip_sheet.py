"""Blender: a frame-by-frame contact sheet of clips from the EXPORTED files (0.7). For reviewing anticipation, contact and overlap
before the game run (ANIMATION_QUALITY.md), and for a reviewer without the game.

  "C:/Program Files/Blender Foundation/Blender 4.5/blender.exe" -b --factory-startup -P tools/blender/clip_sheet.py -- \
        <folder> <id> <out.png> <view> <clip[@t0:t1:n]>[,<clip...>] [--cols N] [--panel PX] [--fixed]

  view: side, front, front34, side34, top, back34. One row per clip, n frames from t0 to t1 (default the whole clip, 10 frames).
  The camera frames each clip's whole motion (every frame the same scale), so the body's travel and the feet's contact read.
  Writes <out.png> and <out.json> (labels per panel). Label the sheet with tools/blender/label_sheet.py (PIL), or read the json.
"""
import json
import os
import sys

import bpy
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402

BG = (0.86, 0.87, 0.88)
FACE_CORNERS = {"north": (4, 0, 2, 6), "south": (1, 5, 7, 3), "east": (0, 1, 3, 2), "west": (5, 4, 6, 7),
                "up": (2, 3, 7, 6), "down": (4, 5, 1, 0)}
VIEWS = {"front": (0, 1, 0), "side": (-1, 0, 0), "back34": (0.7, -0.7, 0.25), "front34": (-0.6, 0.75, 0.3),
         "side34": (-0.85, 0.45, 0.28), "top": (0.0, 0.25, 1.0), "below": (-0.5, 0.3, -0.8)}


def to_blender(p):
    return (p[0] * K.UNIT, -p[2] * K.UNIT, p[1] * K.UNIT)


def mesh(name, geo_bones, pose, tw, th, material):
    verts, faces, uvs = [], [], []
    by = {b["name"]: b for b in geo_bones}
    for bname, k, corners in K.posed_cubes(geo_bones, pose):
        c = by[bname]["cubes"][k]
        uv0 = c.get("uv", [0, 0])
        rects = K.box_faces(int(uv0[0]), int(uv0[1]), [int(x) for x in c["size"]])
        for face, idx in FACE_CORNERS.items():
            n0 = len(verts)
            verts += [to_blender(corners[i]) for i in idx]
            faces.append((n0, n0 + 1, n0 + 2, n0 + 3))
            x, y, w, h = rects[face]
            u0, u1, v0, v1 = x / tw, (x + w) / tw, 1 - (y + h) / th, 1 - y / th
            uvs.append([(u0, v0), (u1, v0), (u1, v1), (u0, v1)])
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    uv = me.uv_layers.new(name="UV")
    for f, quad in zip(me.polygons, uvs):
        for li, (u, v) in zip(f.loop_indices, quad):
            uv.data[li].uv = (u, v)
    me.materials.append(material)
    ob = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(ob)
    return ob, np.array(verts)


def material(path):
    img = bpy.data.images.load(path)
    m = bpy.data.materials.new("tex")
    m.use_nodes = True
    nt = m.node_tree
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image, t.interpolation = img, "Closest"
    nt.links.new(t.outputs["Color"], nt.nodes["Principled BSDF"].inputs["Base Color"])
    return m


def camera(lo, hi, view):
    from mathutils import Vector
    for o in [o for o in bpy.data.objects if o.name == "cam"]:
        bpy.data.objects.remove(o, do_unlink=True)
    c = (lo + hi) / 2
    d = np.array(VIEWS[view], float)
    d /= np.linalg.norm(d)
    size = float(np.linalg.norm(hi - lo)) * 0.95
    cd = bpy.data.cameras.new("cam")
    cd.type, cd.ortho_scale = "ORTHO", size
    cam = bpy.data.objects.new("cam", cd)
    bpy.context.scene.collection.objects.link(cam)
    cam.location = tuple(c + d * size * 3)
    cam.rotation_euler = (Vector(tuple(c)) - cam.location).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.camera = cam


def render(path, px):
    sc = bpy.context.scene
    sc.render.engine = "BLENDER_WORKBENCH"
    sc.render.resolution_x = sc.render.resolution_y = px
    sh = sc.display.shading
    sh.light, sh.color_type = "STUDIO", "TEXTURE"
    sh.show_shadows, sh.show_cavity = False, True
    sh.background_type = "WORLD"
    sc.world.color = BG
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(path)
    a = np.array(img.pixels[:], np.float32).reshape(px, px, 4)[::-1]
    bpy.data.images.remove(img)
    os.remove(path)
    return a


def ground(lo, hi):
    """A thin grey floor at y = 0 so contact reads."""
    me = bpy.data.meshes.new("floor")
    x0, x1, y0, y1 = lo[0] - 2, hi[0] + 2, lo[1] - 2, hi[1] + 2
    me.from_pydata([(x0, y0, 0), (x1, y0, 0), (x1, y1, 0), (x0, y1, 0)], [], [(0, 1, 2, 3)])
    ob = bpy.data.objects.new("floor", me)
    bpy.context.scene.collection.objects.link(ob)
    return ob


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    folder, fid, out, view, spec = argv[:5]
    cols = int(argv[argv.index("--cols") + 1]) if "--cols" in argv else 10
    px = int(argv[argv.index("--panel") + 1]) if "--panel" in argv else 220
    for ob in list(bpy.data.objects):
        bpy.data.objects.remove(ob, do_unlink=True)
    if bpy.context.scene.world is None:
        bpy.context.scene.world = bpy.data.worlds.new("World")
    geo = json.load(open(os.path.join(folder, fid + ".geo.json")))["minecraft:geometry"][0]
    anims = json.load(open(os.path.join(folder, fid + ".animation.json")))["animations"]
    bones = geo["bones"]
    tw, th = geo["description"]["texture_width"], geo["description"]["texture_height"]
    mat = material(os.path.join(folder, fid + ".png"))
    rows, labels = [], []
    tmp = os.path.join(folder, "_sheet.png")
    for item in spec.split(","):
        name, _, rng = item.partition("@")
        an = anims.get(name) if name != "rest" else None
        L = an["animation_length"] if an else 0.0
        t0, t1, n = 0.0, L, cols
        if rng:
            a = rng.split(":")
            t0, t1 = float(a[0]), float(a[1])
            n = int(a[2]) if len(a) > 2 else cols
        times = [t0 + (t1 - t0) * k / max(1, n - 1) for k in range(n)]
        poses = [K.sample_pose(an, t) if an else None for t in times]
        allp = np.concatenate([np.array([to_blender(p) for p in c]) for ps in poses
                               for _b, _k, c in K.posed_cubes(bones, ps)])
        lo, hi = allp.min(axis=0), allp.max(axis=0)
        lo[2] = min(lo[2], 0.0)
        fl = ground(lo, hi)
        camera(lo, hi, view)
        row = []
        for t, ps in zip(times, poses):
            ob, _v = mesh("m", bones, ps, tw, th, mat)
            row.append(render(tmp, px))
            bpy.data.objects.remove(ob, do_unlink=True)
            labels.append("%s %.2fs" % (name, t))
        bpy.data.objects.remove(fl, do_unlink=True)
        while len(row) % cols:                   # pad the clip's last row (labels too, so they stay on their panels)
            row.append(np.ones_like(row[0]))
            labels.append("")
        for k in range(0, len(row), cols):
            rows.append(np.concatenate(row[k:k + cols], axis=1))
    sheet = np.concatenate(rows, axis=0)
    K.write_png(out, (np.clip(sheet, 0, 1) * 255).astype(np.uint8))
    json.dump({"cols": cols, "panel": px, "labels": labels}, open(os.path.splitext(out)[0] + ".json", "w"))
    print("[sheet]", out, sheet.shape, flush=True)


main()
