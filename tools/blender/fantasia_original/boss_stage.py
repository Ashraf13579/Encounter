"""Stage for the boss previews: easing, the Drowned Observatory arena (Maren's), night sky, lights, render and encode.
Units are blocks. Vanilla block textures come from the local client jar for the preview only; nothing of vanilla is written.
"""
import math
import os
import subprocess
import time
import zipfile

import bmesh
import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

import staff_kit as K

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.normpath(os.path.join(HERE, "..", ".."))
CLIENT_JAR = os.path.join(REPO, ".gradle", "repositories", "ng_dummy_ng", "net", "minecraft", "client", "1.21.1",
                          "client-1.21.1-client-extra.jar")
ARENA_R, WALL_H, PIT_R = 26, 42, 4.6
MATS = {}
SCRATCH = [""]


# ================================================================ easing
def c01(x):
    return 0.0 if x < 0 else 1.0 if x > 1 else x


def ss(a, b, t):                      # smoothstep
    x = c01((t - a) / (b - a))
    return x * x * (3 - 2 * x)


def eo(a, b, t):                      # ease out (fast start: throws, snaps)
    x = c01((t - a) / (b - a))
    return 1 - (1 - x) ** 3


def bump(a, b, c, d, t):              # up a..b, hold, down c..d
    return ss(a, b, t) * (1 - ss(c, d, t))


def lerp(a, b, x):
    return a + (b - a) * x


# ================================================================ materials for the stage and effects
def emissive(name, color, strength):
    return K.principled(name, color, rough=0.4, emission=color, strength=strength)


def jar_png(name):
    with zipfile.ZipFile(CLIENT_JAR) as z:
        data = z.read("assets/minecraft/textures/block/%s.png" % name)
    p = os.path.join(SCRATCH[0], name + ".png")
    with open(p, "wb") as f:
        f.write(data)
    im = bpy.data.images.load(p)
    w, h = im.size
    a = np.array(im.pixels[:], dtype=np.float32).reshape(h, w, 4)
    bpy.data.images.remove(im)
    return a[:16]


def pixel_mat(name, a, rough=0.9, glow=0.0):
    im = bpy.data.images.new(name, 16, 16, alpha=True)
    im.pixels.foreach_set(a.astype(np.float32).ravel())
    im.pack()
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt, b = m.node_tree, m.node_tree.nodes["Principled BSDF"]
    b.inputs["Roughness"].default_value = rough
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image, t.interpolation = im, "Closest"
    nt.links.new(t.outputs["Color"], b.inputs["Base Color"])
    if glow:
        nt.links.new(t.outputs["Color"], b.inputs["Emission Color"])
        b.inputs["Emission Strength"].default_value = glow
    return m


def stage_materials():
    MATS["foam"] = K.principled("FxFoam", (0.85, 0.93, 1.0), rough=0.55, emission=(0.70, 0.85, 1.0), strength=0.6)
    MATS["mote"] = emissive("Mote", (0.25, 0.62, 1.0), 6.0)
    MATS["bolt"] = emissive("Bolt", (0.22, 0.58, 1.0), 6.5)
    MATS["spray"] = emissive("Spray", (0.35, 0.70, 1.0), 2.5)
    MATS["zap"] = emissive("Zap", (1.0, 0.88, 0.10), 30.0)            # Lightning #FFE11A
    MATS["spark"] = emissive("Spark", (1.0, 0.93, 0.55), 18.0)
    MATS["deep"] = K.principled("Pit", (0.01, 0.04, 0.20), rough=0.1, emission=(0.03, 0.14, 0.7), strength=0.35)
    sand = jar_png("sand")
    MATS["sand"] = pixel_mat("Sand", sand)
    wet = sand.copy()
    wet[..., :3] *= np.array([0.50, 0.52, 0.62], dtype=np.float32)
    MATS["wet"] = pixel_mat("WetSand", wet, rough=0.18)
    MATS["prismarine"] = pixel_mat("PrismarineBricks", jar_png("prismarine_bricks"), rough=0.6)
    MATS["dark_prismarine"] = pixel_mat("DarkPrismarine", jar_png("dark_prismarine"), rough=0.6)
    MATS["lantern"] = pixel_mat("SeaLantern", jar_png("sea_lantern"), rough=0.4, glow=6.0)
    wall = K.principled("WaterWall", (0.01, 0.03, 0.12), rough=0.1, emission=(0.04, 0.16, 0.50))
    nt, b = wall.node_tree, wall.node_tree.nodes["Principled BSDF"]
    coord, n = nt.nodes.new("ShaderNodeTexCoord"), nt.nodes.new("ShaderNodeTexNoise")
    n.name, n.noise_dimensions = "Flow", "4D"
    n.inputs["Scale"].default_value = 0.18
    n.inputs["Detail"].default_value = 6.0
    mp = nt.nodes.new("ShaderNodeMapping")                 # stretched tall: currents running up and down the wall
    mp.inputs["Scale"].default_value = (1.0, 1.0, 0.25)
    nt.links.new(coord.outputs["Object"], mp.inputs["Vector"])
    nt.links.new(mp.outputs["Vector"], n.inputs["Vector"])
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(coord.outputs["Object"], sep.inputs[0])
    hz = nt.nodes.new("ShaderNodeMapRange")                # brighter toward the open shaft
    hz.inputs["From Min"].default_value, hz.inputs["From Max"].default_value = 0.0, WALL_H
    hz.inputs["To Min"].default_value, hz.inputs["To Max"].default_value = 0.15, 0.8
    nt.links.new(sep.outputs["Z"], hz.inputs["Value"])
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value, mr.inputs["From Max"].default_value = 0.35, 0.7
    mr.inputs["To Min"].default_value, mr.inputs["To Max"].default_value = 0.05, 0.7
    nt.links.new(n.outputs["Fac"], mr.inputs["Value"])
    mul = nt.nodes.new("ShaderNodeMath")
    mul.operation = "MULTIPLY"
    nt.links.new(mr.outputs["Result"], mul.inputs[0])
    nt.links.new(hz.outputs["Result"], mul.inputs[1])
    nt.links.new(mul.outputs[0], b.inputs["Emission Strength"])
    MATS["wall"] = wall


def cubes_object(name, cubes):
    """Plain cubes (centre, size, rotation degrees, material name) with a 0..1 UV square per face: arena blocks and effects."""
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("UV")
    names = []
    for c, s, r, mat in cubes:
        if mat not in names:
            names.append(mat)
        M = Matrix.Translation(Vector(c)) @ Euler([math.radians(a) for a in r], "XYZ").to_matrix().to_4x4() \
            @ Matrix.Diagonal((s[0], s[1], s[2], 1.0))
        res = bmesh.ops.create_cube(bm, size=1.0, matrix=M)
        for f in {f for v in res["verts"] for f in v.link_faces}:
            f.material_index = names.index(mat)
            for lp, co in zip(f.loops, ((0, 0), (1, 0), (1, 1), (0, 1))):
                lp[uv].uv = co
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    for nm in names:
        me.materials.append(MATS[nm])
    ob = bpy.data.objects.new(name, me)
    bpy.context.collection.objects.link(ob)
    return ob


# ================================================================ the Drowned Observatory: a dry bowl inside walls of water
def floor_h(i, j):
    r = math.hypot(i + 0.5, j + 0.5)
    return 0 if r < 23 else min(3, int((r - 23) / 1.3) + 1)


def build_arena(rnd):
    cubes, wet = [], set()
    for _ in range(16):                                  # Wet ground patches (D92): everything she does leaves them
        a, r = rnd.uniform(0, math.tau), rnd.uniform(PIT_R + 1, 14)
        ci, cj, rad = int(r * math.cos(a)), int(r * math.sin(a)), rnd.uniform(1.2, 2.6)
        for i in range(ci - 3, ci + 4):
            for j in range(cj - 3, cj + 4):
                if math.hypot(i - ci, j - cj) < rad + rnd.uniform(-0.4, 0.4):
                    wet.add((i, j))
    for i in range(-ARENA_R - 1, ARENA_R + 1):
        for j in range(-ARENA_R - 1, ARENA_R + 1):
            r = math.hypot(i + 0.5, j + 0.5)
            if r < PIT_R - 0.2 or r > ARENA_R + 0.8:
                continue
            h = floor_h(i, j)
            cubes.append(((i + 0.5, j + 0.5, h - 0.5), (1, 1, 1), (0, 0, 0), "wet" if (i, j) in wet or r < PIT_R + 1.3 else "sand"))
            for z in range(h - 1):
                cubes.append(((i + 0.5, j + 0.5, z + 0.5), (1, 1, 1), (0, 0, 0), "sand"))
    for px, py, ht, kind in [(-13, 7, 6, 1), (14, 9, 8, 0), (-8, 16, 5, 2), (10, -9, 3, 1), (-15, -7, 4, 0), (4, 18, 9, 2),
                             (19, -2, 4, 1)]:
        base = floor_h(px, py)
        for z in range(ht):
            if kind == 1 and z == ht - 1 and rnd.random() < 0.7:
                continue
            cubes.append(((px + 0.5, py + 0.5, base + z + 0.5), (1, 1, 1), (0, 0, 0),
                          "dark_prismarine" if (z + kind) % 3 == 0 else "prismarine"))
            if z < 2:
                for dx, dy in ((1, 0), (0, 1)) if kind != 2 else ((1, 0),):
                    cubes.append(((px + dx + 0.5, py + dy + 0.5, base + z + 0.5), (1, 1, 1), (0, 0, 0), "prismarine"))
        if kind == 2:
            cubes.append(((px + 0.5, py + 0.5, base + ht + 0.5), (1, 1, 1), (0, 0, 0), "lantern"))
            light("lantern", "POINT", (px + 0.5, py + 0.5, base + ht + 1.6), 140, (0.7, 0.95, 1.0), size=0.5)
        else:
            cubes.append(((px + 1.9, py - 0.6, base + 0.45), (1, 1, 1), (0, 0, rnd.uniform(10, 40)), "prismarine"))
    cubes_object("arena", cubes)
    K.lathe("water_wall", [(ARENA_R + 0.6, 0.0), (ARENA_R + 0.6, WALL_H)], MATS["wall"], segments=96, caps=(False, False))
    foam = []
    n = int(math.tau * (ARENA_R + 0.2) / 0.9)
    for i in range(n):
        a = i / n * math.tau
        foam.append((((ARENA_R + 0.2) * math.cos(a), (ARENA_R + 0.2) * math.sin(a), 4.1 + rnd.uniform(0, 0.3)),
                     (1.0, 0.7, rnd.uniform(0.25, 0.6)), (0, 0, math.degrees(a) + 90), "foam"))
    cubes_object("wall_foam", foam)
    K.lathe("pit", [(0.6, -10.0), (1.6, -6.0), (3.0, -2.5), (PIT_R + 0.3, -0.2), (PIT_R + 0.3, 0.0)], MATS["deep"],
            segments=48, caps=(True, False))


def sky():
    w = bpy.data.worlds.new("Night")
    bpy.context.scene.world = w
    w.use_nodes = True
    nt = w.node_tree
    nt.nodes.clear()
    coord, sep = nt.nodes.new("ShaderNodeTexCoord"), nt.nodes.new("ShaderNodeSeparateXYZ")
    nt.links.new(coord.outputs["Generated"], sep.inputs[0])
    ramp = nt.nodes.new("ShaderNodeValToRGB")
    els = ramp.color_ramp.elements
    els[0].position, els[0].color = 0.0, (*K.srgb((0.06, 0.08, 0.2)), 1)
    els[1].position, els[1].color = 0.4, (*K.srgb((0.01, 0.012, 0.045)), 1)
    nt.links.new(sep.outputs["Z"], ramp.inputs["Fac"])
    bg = nt.nodes.new("ShaderNodeBackground")
    nt.links.new(ramp.outputs["Color"], bg.inputs["Color"])
    vor = nt.nodes.new("ShaderNodeTexVoronoi")
    vor.inputs["Scale"].default_value = 240.0
    nt.links.new(coord.outputs["Generated"], vor.inputs["Vector"])
    mr = nt.nodes.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value, mr.inputs["From Max"].default_value = 0.05, 0.0
    mr.inputs["To Max"].default_value = 5.0
    nt.links.new(vor.outputs["Distance"], mr.inputs["Value"])
    pick = nt.nodes.new("ShaderNodeMath")
    pick.operation, pick.inputs[1].default_value = "GREATER_THAN", 0.7
    nt.links.new(vor.outputs["Color"], pick.inputs[0])
    mul = nt.nodes.new("ShaderNodeMath")
    mul.operation = "MULTIPLY"
    nt.links.new(mr.outputs["Result"], mul.inputs[0])
    nt.links.new(pick.outputs[0], mul.inputs[1])
    st = nt.nodes.new("ShaderNodeEmission")
    st.inputs["Color"].default_value = (0.9, 0.93, 1.0, 1)
    nt.links.new(mul.outputs[0], st.inputs["Strength"])
    add = nt.nodes.new("ShaderNodeAddShader")
    nt.links.new(bg.outputs[0], add.inputs[0])
    nt.links.new(st.outputs[0], add.inputs[1])
    path, mix, amb = nt.nodes.new("ShaderNodeLightPath"), nt.nodes.new("ShaderNodeMixShader"), nt.nodes.new("ShaderNodeBackground")
    amb.inputs["Color"].default_value = (*K.srgb((0.10, 0.13, 0.30)), 1)
    amb.inputs["Strength"].default_value = 0.7
    nt.links.new(path.outputs["Is Camera Ray"], mix.inputs["Fac"])
    nt.links.new(amb.outputs[0], mix.inputs[1])
    nt.links.new(add.outputs[0], mix.inputs[2])
    out = nt.nodes.new("ShaderNodeOutputWorld")
    nt.links.new(mix.outputs[0], out.inputs["Surface"])


def light(name, kind, loc, energy, color, size=0.5, rot=None):
    L = bpy.data.lights.new(name, kind)
    L.energy, L.color = energy, color
    if kind == "AREA":
        L.size = size
    else:
        L.shadow_soft_size = size
    o = bpy.data.objects.new(name, L)
    o.location = loc
    if rot:
        o.rotation_euler = rot
    bpy.context.collection.objects.link(o)
    return o


def key_socket(sock, value, f):
    sock.default_value = value
    sock.keyframe_insert("default_value", frame=f)


# ================================================================ render
def setup(samples, res, fps, nframes):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    K.cycles(samples)
    sc.cycles.max_bounces, sc.cycles.transmission_bounces, sc.cycles.transparent_max_bounces = 12, 12, 16
    sc.cycles.caustics_reflective = sc.cycles.caustics_refractive = False
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.fps = fps
    sc.frame_start, sc.frame_end = 1, nframes
    cam = bpy.data.objects.new("Cam", bpy.data.cameras.new("Cam"))
    cam.data.clip_end = 600
    sc.collection.objects.link(cam)
    sc.camera = cam
    g = sc.node_tree.nodes.get("Glare")
    if g:
        g.inputs["Strength"].default_value = 0.45
        g.inputs["Threshold"].default_value = 1.0


def render_stills(out, prefix, times, fps):
    sc = bpy.context.scene
    sc.render.image_settings.file_format = "JPEG"
    sc.render.image_settings.quality = 92
    for t in times:
        f = int(round(t * fps)) + 1
        sc.frame_set(f)
        sc.render.filepath = os.path.join(out, "%s_%05.2fs.jpg" % (prefix, t))
        s = time.time()
        bpy.ops.render.render(write_still=True)
        print("rendered t=%.2f s (frame %d) in %.1f s" % (t, f, time.time() - s))


def render_anim(out, frames_range, fps, mp4_name, video=True):
    sc = bpy.context.scene
    a, b = frames_range
    sc.frame_start, sc.frame_end = a, b
    frames = os.path.join(out, "frames")
    os.makedirs(frames, exist_ok=True)
    sc.render.image_settings.file_format = "PNG"
    sc.render.filepath = os.path.join(frames, "f_")
    sc.render.use_overwrite = False                      # a stopped run picks up where it left off
    sc.render.use_placeholder = True
    s = time.time()
    bpy.ops.render.render(animation=True)
    print("rendered frames %d-%d in %.0f s" % (a, b, time.time() - s))
    if video:
        mp4 = os.path.join(out, mp4_name)
        subprocess.run(["ffmpeg", "-y", "-framerate", str(fps), "-i", os.path.join(frames, "f_%04d.png"), "-c:v", "libx264",
                        "-crf", "18", "-pix_fmt", "yuv420p", "-movflags", "+faststart", mp4], check=True)
        print("wrote", mp4)
