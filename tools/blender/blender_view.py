"""Blender view of an EXPORTED GeckoLib boss: the silhouette test and a pose preview, read from the files the game loads.

  "C:/Program Files/Blender Foundation/Blender 4.5/blender.exe" -b --factory-startup -P tools/blender/blender_view.py -- \
        <folder> <id> [clip,clip,...] [--save-blend]

Writes into <folder>:
  <id>_silhouette.png  the model in its idle pose filled black on light grey, orthographic: front, right side, back three-quarter, and "far":
                       the front shape shrunk to about 40 pixels tall (what a player sees from roughly 30 blocks) and blown up.
                       Judge it BEFORE texture work: it must read as the creature (head, weapon, limbs) with no texture at all.
  <id>_preview.png     textured poses (flat studio light, nearest-neighbour texels): rest and a few moments of each clip.
  <id>.blend           with --save-blend: the posed scene, to look around in Blender.
Posing uses encounter_kit.fk (the same order of operations as GeckoLib's renderer). It is a check, not the judge: the game is.
Prints "[view] ..." lines, including the front silhouette's fill ratio (area / bounding box): near 1.0 means "a pile of blocks",
the Orogen problem; 0.35 to 0.75 is typical for a readable creature.
"""
import json
import os
import sys

import bpy
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402

PANEL = 480
BG = (0.86, 0.87, 0.88)


def log(*a):
    print("[view]", *a, flush=True)


def to_blender(p):
    """GeckoLib model space (units, y up, front -z) -> Blender (blocks, z up, front +y)."""
    return (p[0] * K.UNIT, -p[2] * K.UNIT, p[1] * K.UNIT)


FACE_CORNERS = {   # corner index = xi*4 + yi*2 + zi (cube_corners order), listed counter-clockwise seen from outside, then
    # the texel rect from box_faces is laid over them with u to the right and v down as seen from outside
    "north": (4, 0, 2, 6), "south": (1, 5, 7, 3), "east": (0, 1, 3, 2), "west": (5, 4, 6, 7),
    "up": (2, 3, 7, 6), "down": (4, 5, 1, 0),
}


def build_mesh(name, geo_bones, pose, tw, th, material):
    verts, faces, uvs = [], [], []
    by = {b["name"]: b for b in geo_bones}
    for bname, k, corners in K.posed_cubes(geo_bones, pose):
        c = by[bname]["cubes"][k]
        uv0 = c.get("uv", [0, 0])
        rects = K.box_faces(int(uv0[0]), int(uv0[1]), [int(x) for x in c["size"]]) if isinstance(uv0, list) else {}
        for face, idx in FACE_CORNERS.items():
            n0 = len(verts)
            verts += [to_blender(corners[i]) for i in idx]
            faces.append((n0, n0 + 1, n0 + 2, n0 + 3))
            x, y, w, h = rects.get(face, (0, 0, 1, 1))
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
    return ob


def texture_material(path):
    img = bpy.data.images.load(path)
    m = bpy.data.materials.new("tex")
    m.use_nodes = True
    nt = m.node_tree
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image, t.interpolation = img, "Closest"
    nt.links.new(t.outputs["Color"], nt.nodes["Principled BSDF"].inputs["Base Color"])
    nt.nodes.active = t
    return m


def camera(lo, hi, view):
    """Orthographic camera framing the box lo..hi (Blender coords) from 'front', 'side', 'back34' or 'front34'."""
    c = (lo + hi) / 2
    size = float(max(hi - lo)) * 1.15
    d = {"front": (0, 1, 0), "side": (-1, 0, 0), "back34": (0.7, -0.7, 0.25), "front34": (-0.6, 0.75, 0.3)}[view]
    d = np.array(d, float)
    d /= np.linalg.norm(d)
    cam_data = bpy.data.cameras.new("cam")
    cam_data.type = "ORTHO"
    cam_data.ortho_scale = size
    cam = bpy.data.objects.new("cam", cam_data)
    bpy.context.scene.collection.objects.link(cam)
    cam.location = tuple(c + d * size * 3)
    from mathutils import Vector
    cam.rotation_euler = (Vector(tuple(c)) - cam.location).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.camera = cam
    return cam


def render(path, silhouette):
    sc = bpy.context.scene
    sc.render.engine = "BLENDER_WORKBENCH"
    sc.render.resolution_x = sc.render.resolution_y = PANEL
    sc.render.film_transparent = False
    sh = sc.display.shading
    if silhouette:
        sh.light, sh.color_type, sh.single_color = "FLAT", "SINGLE", (0, 0, 0)
    else:
        sh.light, sh.color_type = "STUDIO", "TEXTURE"
    sh.show_shadows = False
    sh.show_cavity = False
    sh.background_type = "WORLD"
    sc.world.color = BG
    sc.render.image_settings.file_format = "PNG"
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(path)
    a = np.array(img.pixels[:], np.float32).reshape(PANEL, PANEL, 4)[::-1]
    bpy.data.images.remove(img)
    os.remove(path)
    return a


def clear(prefix):
    for ob in [o for o in bpy.data.objects if o.name.startswith(prefix)]:
        bpy.data.objects.remove(ob, do_unlink=True)


def label_strip(n):
    return np.ones((6, n * PANEL, 4), np.float32)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:]
    folder, fid = argv[0], argv[1]
    clips = argv[2].split(",") if len(argv) > 2 and not argv[2].startswith("--") else []
    for ob in list(bpy.data.objects):
        bpy.data.objects.remove(ob, do_unlink=True)
    if bpy.context.scene.world is None:
        bpy.context.scene.world = bpy.data.worlds.new("World")
    geo = json.load(open(os.path.join(folder, fid + ".geo.json")))["minecraft:geometry"][0]
    anims = json.load(open(os.path.join(folder, fid + ".animation.json")))["animations"]
    bones = geo["bones"]
    tw, th = geo["description"]["texture_width"], geo["description"]["texture_height"]
    mat = texture_material(os.path.join(folder, fid + ".png"))
    tmp = os.path.join(folder, "_render.png")

    # ---- silhouette sheet
    # the silhouette shows the idle pose (what players see; nobody sees the rest pose in game), the rest pose if there is no idle
    sil_pose = K.sample_pose(anims["idle"], 0.0) if "idle" in anims else None
    ob = build_mesh("model_rest", bones, sil_pose, tw, th, mat)
    pts = np.array([ob.matrix_world @ v.co for v in ob.data.vertices])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    panels = []
    for view in ("front", "side", "back34"):
        camera(lo, hi, view)
        panels.append(render(tmp, True))
    front = panels[0]
    mask = front[..., 0] < 0.5
    ys, xs = np.nonzero(mask)
    box = mask[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    fill = float(box.mean())
    hpx = ys.max() - ys.min() + 1
    f = max(1, int(round(hpx / 40)))                       # shrink to ~40 px tall, then blow back up: the far view
    small = front[::f, ::f]
    far = np.repeat(np.repeat(small, f, axis=0), f, axis=1)[:PANEL, :PANEL]
    pad = np.ones((PANEL, PANEL, 4), np.float32)
    pad[...] = front[2, 2]
    pad[:far.shape[0], :far.shape[1]] = far
    panels.append(pad)
    sheet = np.concatenate(panels, axis=1)
    out = os.path.join(folder, fid + "_silhouette.png")
    K.write_png(out, (np.clip(sheet, 0, 1) * 255).astype(np.uint8))
    log("silhouette:", out)
    log("front silhouette fill ratio %.2f, aspect (h/w) %.2f, far view %d px tall" % (fill, box.shape[0] / box.shape[1], hpx // f))

    # ---- textured pose preview: rest + moments of each clip, front three-quarter
    moments = [("rest", None, 0.0)]
    picks = {"idle": [0.25], "walk": [0.0, 0.5], "hit": [0.12], "death": [1.0], "phase_enter": [0.6]}
    for name in clips or list(anims):
        if name not in anims:
            continue
        L = anims[name]["animation_length"]
        fr = picks.get(name, [1.0] if name.endswith("_windup") else [0.2] if name.endswith("_release") else [0.5])
        moments += [(name, anims[name], L * x) for x in fr]
    clear("model_")
    cols, rows = 5, (len(moments) + 4) // 5
    grid = None
    pad_lo, pad_hi = lo - np.array([0.6, 1.2, 0.2]), hi + np.array([0.6, 1.2, 0.6])
    for n, (name, an, t) in enumerate(moments):
        o = build_mesh("model_%d" % n, bones, K.sample_pose(an, t) if an else None, tw, th, mat)
        camera(pad_lo, pad_hi, "front34")
        img = render(tmp, False)
        if grid is None:
            grid = np.ones((rows * PANEL, cols * PANEL, 4), np.float32)
            grid[...] = img[2, 2]                          # the rendered background colour (after the view transform)
        r, c = divmod(n, cols)
        grid[r * PANEL:(r + 1) * PANEL, c * PANEL:(c + 1) * PANEL] = img
        bpy.data.objects.remove(o, do_unlink=True)
        log("pose %s t=%.2f" % (name, t))
    out = os.path.join(folder, fid + "_preview.png")
    K.write_png(out, (np.clip(grid, 0, 1) * 255).astype(np.uint8))
    log("preview:", out, "(%s)" % ", ".join("%s@%.2f" % (m[0], m[2]) for m in moments))
    if "--save-blend" in argv:
        build_mesh("model_rest", bones, None, tw, th, mat)
        bpy.ops.wm.save_as_mainfile(filepath=os.path.join(folder, fid + ".blend"))


if __name__ == "__main__":      # blender -P runs it as __main__; blender_strip.py imports the helpers
    main()
