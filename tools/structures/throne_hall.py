"""Builds the Hollow King's throne hall (D63, D79) as a vanilla structure file.

    python tools/structures/throne_hall.py            writes src/main/resources/data/encounter/structure/throne_hall.nbt
    python tools/structures/throne_hall.py --map      also prints a top view (one letter per column) to check the layout

This script is the source of the hall: edit it and run it again (it is deterministic: same seed, same hall). The .nbt it writes is a
normal Minecraft 1.21.1 structure, so it also loads in a structure block (load "encounter:throne_hall", edit by hand, save) and with
`/place template encounter:throne_hall`. In game use `/encounter arena encounter:throne_hall`: it places the hall, turns the data
marker on the throne into a placed boss (a spawner that follows the boss's respawn rules) and the one by the door into the Hollow
Herald (0.8).

Layout (x across, 31 wide; z along, 40 long; y up, 14 high; the throne is at the north end, z = 0):
  floor y 0; walls 11 to 12 high, broken in places; a south doorway; a raised dais (top y 2) with a throne; two rows of broken
  pillars (cover from the King's beam); cold soul-campfire braziers (the fight lights them); purple banners; a roof at y 12 with a
  large fallen part (rubble below) so the sky shows. Every free cell inside the box is air, so placing the hall clears the space.
No third-party libraries: a tiny NBT writer is below.
"""
import argparse
import gzip
import os
import random
import struct

DATA_VERSION = 3955  # Minecraft 1.21.1
W, H, L = 31, 14, 40  # x, y, z
CX = 15  # the nave's centre column
THRONE = (CX, 3, 5)  # the boss stands here (feet), on the dais top (dais blocks at y 1 and 2)
BOSS_MARKER = "encounter:boss encounter:hollow_king"
HERALD = (CX + 3, 1, L - 3)  # the Hollow Herald (0.8, D138) stands just inside the door, beside the aisle, facing it
HERALD_MARKER = "encounter:npc encounter:hollow_herald"
SEED = 1979

# ---------------------------------------------------------------- NBT writer (only what a structure needs)


class Int(int):
    pass


class Str(str):
    pass


def _name(b, n):
    e = n.encode("utf-8")
    b += struct.pack(">H", len(e)) + e


def _payload(b, v):
    if isinstance(v, Int):
        b += struct.pack(">i", v)
    elif isinstance(v, Str):
        _name(b, v)
    elif isinstance(v, dict):
        for k, x in v.items():
            b.append(_tag(x))
            _name(b, k)
            _payload(b, x)
        b.append(0)
    elif isinstance(v, list):
        t = _tag(v[0]) if v else 0
        b.append(t)
        b += struct.pack(">i", len(v))
        for x in v:
            _payload(b, x)
    else:
        raise TypeError(type(v))


def _tag(v):
    if isinstance(v, Int):
        return 3
    if isinstance(v, Str):
        return 8
    if isinstance(v, list):
        return 9
    if isinstance(v, dict):
        return 10
    raise TypeError(type(v))


def write_nbt(path, root):
    b = bytearray([10])
    _name(b, "")
    _payload(b, root)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, "wb") as f:
        f.write(bytes(b))


# ---------------------------------------------------------------- the hall


class Hall:
    def __init__(self):
        self.cells = {}  # (x, y, z) -> (block name, properties dict, block entity nbt or None)

    def set(self, x, y, z, name, props=None, nbt=None):
        if 0 <= x < W and 0 <= y < H and 0 <= z < L:
            self.cells[(x, y, z)] = ("minecraft:" + name if ":" not in name else name, props or {}, nbt)

    def get(self, x, y, z):
        c = self.cells.get((x, y, z))
        return None if c is None else c[0]

    def clear(self, x, y, z):
        self.cells.pop((x, y, z), None)

    def box(self, x0, y0, z0, x1, y1, z1, name, props=None):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, name, props)


def wall_block(rng):
    r = rng.random()
    return "cracked_stone_bricks" if r < 0.18 else "mossy_stone_bricks" if r < 0.32 else "stone_bricks"


def banner(facing):
    nbt = {"id": Str("minecraft:banner"), "patterns": [
        {"color": Str("yellow"), "pattern": Str("minecraft:triangles_top")},
        {"color": Str("yellow"), "pattern": Str("minecraft:border")},
        {"color": Str("black"), "pattern": Str("minecraft:gradient")},
    ]}
    return "purple_wall_banner", {"facing": facing}, nbt


def roof_open(x, z):
    """The fallen part of the roof: a ragged hole over the middle of the nave and one over the south-east corner."""
    dx, dz = (x - 14) / 8.5, (z - 22) / 9.0
    main = dx * dx + dz * dz < 1.0 + 0.25 * ((x * 7 + z * 13) % 5 - 2) / 2
    corner = (x - 25) ** 2 + (z - 34) ** 2 < 14 + (x + z) % 4
    return main or corner


def build():
    rng = random.Random(SEED)
    h = Hall()
    # floor
    for x in range(W):
        for z in range(L):
            r = rng.random()
            h.set(x, 0, z, "cracked_polished_blackstone_bricks" if r < 0.16 else "polished_blackstone_bricks")
    # the aisle: a darker runner of tiles from the door to the dais
    for z in range(10, L):
        for x in range(CX - 2, CX + 3):
            h.set(x, 0, z, "cracked_deepslate_tiles" if rng.random() < 0.2 else "deepslate_tiles")
    # walls (y 1..11), top broken in places
    for x in range(W):
        for z in range(L):
            if x in (0, W - 1) or z in (0, L - 1):
                top = 11 - (1 if rng.random() < 0.3 else 0) - (2 if rng.random() < 0.12 else 0)
                for y in range(1, top + 1):
                    h.set(x, y, z, wall_block(rng))
                h.set(x, 1, z, "chiseled_stone_bricks" if (x + z) % 6 == 0 else "stone_bricks")
    # south doorway (5 wide, 6 high) and two breaches
    h_clear_box(h, CX - 2, 1, L - 1, CX + 2, 6, L - 1)
    h_clear_box(h, 0, 4, 9, 0, 8, 11)
    h_clear_box(h, W - 1, 3, 27, W - 1, 9, 30)
    # window slits on the side walls
    for z in range(8, L - 4, 6):
        h_clear_box(h, 0, 6, z, 0, 8, z)
        h_clear_box(h, W - 1, 6, z, W - 1, 8, z)
    # roof at y 12 with the fallen part open; a rim of slabs
    for x in range(W):
        for z in range(L):
            if roof_open(x, z):
                continue
            edge = x in (0, W - 1) or z in (0, L - 1)
            h.set(x, 12, z, "deepslate_tiles" if not edge else "polished_blackstone_bricks")
            if edge and rng.random() < 0.5:
                h.set(x, 13, z, "polished_blackstone_brick_slab", {"type": "bottom"})
    # rubble under the hole: small piles and loose blocks
    for x in range(1, W - 1):
        for z in range(1, L - 1):
            if not roof_open(x, z) or abs(x - CX) <= 2 and z > 9:
                continue  # keep the aisle walkable
            r = rng.random()
            if r < 0.10:
                h.set(x, 1, z, rng.choice(["cobbled_deepslate", "cracked_stone_bricks", "stone_bricks", "cobblestone"]))
                if rng.random() < 0.35:
                    h.set(x, 2, z, rng.choice(["cobbled_deepslate_slab", "stone_brick_slab"]), {"type": "bottom"})
            elif r < 0.16:
                h.set(x, 1, z, rng.choice(["cobbled_deepslate_slab", "stone_brick_slab", "deepslate_tile_slab"]), {"type": "bottom"})
    # a fallen pillar lying across the east side aisle
    for z in range(30, 35):
        h.set(25, 1, z, "stone_bricks" if z % 2 else "cracked_stone_bricks")
    h.set(25, 1, 35, "chiseled_stone_bricks")
    # two rows of pillars (2 x 2): some reach the roof, some are broken off
    heights = [11, 6, 11, 4, 9, 11, 3, 11, 7, 11]
    i = 0
    for z0 in (12, 18, 24, 30, 35):
        for x0 in (7, 22):
            top = heights[i]
            i += 1
            for x in (x0, x0 + 1):
                for z in (z0, z0 + 1):
                    h.set(x, 1, z, "chiseled_stone_bricks")
                    for y in range(2, top + 1):
                        h.set(x, y, z, wall_block(rng))
                    if top >= 11:
                        h.set(x, 11, z, "chiseled_stone_bricks")
            if top < 11:  # a jagged break: one corner a block higher, a chunk on the floor beside it
                h.set(x0, top + 1, z0, "cracked_stone_bricks")
                side = x0 - 1 if x0 < CX else x0 + 2
                h.set(side, 1, z0 + 1, "cracked_stone_bricks")
                h.set(side, 1, z0, "stone_brick_stairs", {"facing": "east" if x0 < CX else "west", "half": "bottom", "shape": "straight"})
    # the dais (top surface y 2) with two steps down to the south
    h.box(CX - 5, 1, 1, CX + 5, 2, 7, "polished_blackstone_bricks")
    for x in range(CX - 5, CX + 6):
        h.set(x, 2, 7, "polished_blackstone_brick_stairs", {"facing": "north", "half": "bottom", "shape": "straight"})
        h.set(x, 1, 8, "polished_blackstone_brick_stairs", {"facing": "north", "half": "bottom", "shape": "straight"})
    for x in (CX - 5, CX + 5):
        h.set(x, 2, 7, "polished_blackstone_bricks")
        h.set(x, 1, 8, "polished_blackstone_bricks")
    h.box(CX - 1, 3, 4, CX + 1, 3, 6, "purple_carpet")  # a worn carpet on the dais in front of the throne
    for x in range(CX - 1, CX + 2):
        h.set(x, 3, 7, "purple_carpet")
    # the throne: tall back, arms, seat, gilded crest
    h.box(CX - 2, 3, 2, CX + 2, 3, 2, "polished_blackstone_bricks")
    h.box(CX - 1, 4, 2, CX + 1, 8, 2, "polished_blackstone_bricks")
    h.set(CX, 9, 2, "gilded_blackstone")
    h.set(CX - 1, 9, 2, "polished_blackstone_wall", {"up": "true"})
    h.set(CX + 1, 9, 2, "polished_blackstone_wall", {"up": "true"})
    h.set(CX - 2, 4, 2, "gilded_blackstone")
    h.set(CX + 2, 4, 2, "gilded_blackstone")
    h.set(CX, 6, 2, "gilded_blackstone")
    h.set(CX, 3, 3, "polished_blackstone_slab", {"type": "bottom"})
    for x in (CX - 2, CX + 2):
        h.set(x, 3, 3, "polished_blackstone_bricks")
        h.set(x, 4, 3, "polished_blackstone_brick_slab", {"type": "bottom"})
    # braziers: cold soul campfires on pedestals; the fight lights them (the boss's first-phase on_enter)
    braziers = [(CX - 7, 4), (CX + 7, 4), (CX - 5, 14), (CX + 5, 14), (CX - 5, 21), (CX + 5, 21), (CX - 5, 28), (CX + 5, 28),
                (CX - 5, 34), (CX + 5, 34)]
    for x, z in braziers:
        h.set(x, 1, z, "chiseled_polished_blackstone")
        h.set(x, 2, z, "soul_campfire", {"lit": "false", "facing": "north", "signal_fire": "false", "waterlogged": "false"})
    # banners: behind the throne and along both side walls
    for x in (CX - 4, CX + 4):
        name, props, nbt = banner("south")
        h.set(x, 7, 1, name, props, nbt)
    for z in (13, 19, 25, 31):
        name, props, nbt = banner("east")
        h.set(1, 7, z, name, props, nbt)
        name, props, nbt = banner("west")
        h.set(W - 2, 7, z, name, props, nbt)
    # cobwebs high in the corners
    for x, z in ((1, 1), (W - 2, 1), (1, L - 2), (W - 2, L - 2), (2, 1), (W - 3, 1)):
        h.set(x, 11, z, "cobweb")
    # the boss: a data marker on the throne (a structure block in DATA mode); /encounter arena turns it into a placed boss
    h.set(*THRONE, "structure_block", {"mode": "data"}, data_marker(BOSS_MARKER))
    # the herald: an NPC marker by the door (after every random draw, so the rest of the hall is unchanged)
    h.set(*HERALD, "structure_block", {"mode": "data"}, data_marker(HERALD_MARKER))
    return h, braziers


def data_marker(text):
    return {"id": Str("minecraft:structure_block"), "mode": Str("DATA"), "metadata": Str(text), "name": Str(""),
            "author": Str("encounter"), "rotation": Str("NONE"), "mirror": Str("NONE"), "posX": Int(0), "posY": Int(1),
            "posZ": Int(0), "sizeX": Int(0), "sizeY": Int(0), "sizeZ": Int(0), "showboundingbox": Int(0)}


def h_clear_box(h, x0, y0, z0, x1, y1, z1):
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                h.clear(x, y, z)


def to_nbt(h):
    palette, index, blocks = [], {}, []
    for x in range(W):
        for y in range(H):
            for z in range(L):
                name, props, nbt = h.cells.get((x, y, z), ("minecraft:air", {}, None))
                key = (name, tuple(sorted(props.items())))
                if key not in index:
                    index[key] = len(palette)
                    entry = {"Name": Str(name)}
                    if props:
                        entry["Properties"] = {k: Str(v) for k, v in sorted(props.items())}
                    palette.append(entry)
                b = {"state": Int(index[key]), "pos": [Int(x), Int(y), Int(z)]}
                if nbt:
                    b["nbt"] = nbt
                blocks.append(b)
    return {"DataVersion": Int(DATA_VERSION), "size": [Int(W), Int(H), Int(L)], "palette": palette, "blocks": blocks, "entities": []}


def top_view(h):
    rows = []
    for z in range(L):
        row = ""
        for x in range(W):
            col = [h.get(x, y, z) for y in range(H - 1, -1, -1)]
            names = [c for c in col if c]
            top = names[0] if names else None
            if (x, 3, z) == THRONE:
                row += "K"
            elif (x, 1, z) == HERALD:
                row += "H"
            elif h.get(x, 2, z) == "minecraft:soul_campfire":
                row += "b"
            elif not roof_open(x, z) and h.get(x, 12, z):
                below = next((c for c in [h.get(x, y, z) for y in range(11, 0, -1)] if c), None)
                row += "#" if below and "stone_bricks" in below else "."
            else:
                below = next((c for c in [h.get(x, y, z) for y in range(11, 0, -1)] if c), None)
                row += " " if below is None else "#" if "stone_bricks" in below else "o"
        rows.append(row)
    return "\n".join(rows)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--map", action="store_true")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "data", "encounter",
                                                  "structure", "throne_hall.nbt"))
    a = ap.parse_args()
    hall, braziers = build()
    root = to_nbt(hall)
    write_nbt(os.path.normpath(a.out), root)
    print("wrote", os.path.normpath(a.out), "palette", len(root["palette"]), "blocks", len(root["blocks"]),
          "solid", len(hall.cells), "braziers", len(braziers), "throne", THRONE, "herald", HERALD)
    if a.map:
        print(top_view(hall))
