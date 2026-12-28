#!/usr/bin/env python3
"""Builds the level of the game from a text map: writes maze.gltf and its textures.

Needs numpy and pillow. The result is committed, so this only has to run after changing the map.

  #  wall      .  floor      S  player start (facing east)
  o  gem       L  lamp
"""

import base64
import json
import pathlib

import numpy as np
from PIL import Image

MAP = """
#################
#S..#.....#....o#
###.#.###.#.###.#
#...#.#o..#...#.#
#.###.#####.#.#.#
#..L..#...#.#...#
#.#####.#.#.#####
#.#o....#......o#
#.#.#########.#.#
#.#.....L.....#.#
#.#####.###.###.#
#.....#...#..o#.#
#.###.###.#####.#
#o..#...........#
#################
""".split()

CELL = 2.5
HEIGHT = 3.0
TILE = 2.0  # metres covered by one repetition of a texture
OUT = pathlib.Path(__file__).parent.parent / "sol-game/src/main/resources/level"


class Gltf:
    def __init__(self):
        self.data = bytearray()
        self.views, self.accessors, self.meshes, self.nodes = [], [], [], []

    def accessor(self, values, kind, integers=False):
        array = np.asarray(values, dtype="<u2" if integers else "<f4")
        accessor = {
            "bufferView": len(self.views),
            "componentType": 5123 if integers else 5126,
            "count": len(array),
            "type": kind,
        }
        if kind == "VEC3":
            accessor["min"] = array.min(axis=0).tolist()
            accessor["max"] = array.max(axis=0).tolist()
        self.data += b"\0" * (-len(self.data) % 4)
        raw = array.tobytes()
        self.views.append({"buffer": 0, "byteOffset": len(self.data), "byteLength": len(raw)})
        self.data += raw
        self.accessors.append(accessor)
        return len(self.accessors) - 1

    def mesh(self, positions, normals, uvs, indices, material):
        self.meshes.append(
            {
                "primitives": [
                    {
                        "attributes": {
                            "POSITION": self.accessor(positions, "VEC3"),
                            "NORMAL": self.accessor(normals, "VEC3"),
                            "TEXCOORD_0": self.accessor(uvs, "VEC2"),
                        },
                        "indices": self.accessor(indices, "SCALAR", integers=True),
                        "material": material,
                    }
                ]
            }
        )
        return len(self.meshes) - 1

    def node(self, name, **content):
        self.nodes.append({"name": name, **content})


def box(size):
    """A box centred on the origin, with textures at a constant scale on every side."""
    positions, normals, uvs, indices = [], [], [], []
    half = np.array(size) / 2
    for axis in range(3):
        for sign in (1, -1):
            n = np.zeros(3)
            n[axis] = sign
            v = np.array([0, 1, 0]) if axis != 1 else np.array([0, 0, -sign])
            u = np.cross(v, n)
            base = len(positions)
            for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                positions.append(((n + a * u + b * v) * half).tolist())
                normals.append(n.tolist())
                extent_u, extent_v = abs(u @ np.array(size)), abs(v @ np.array(size))
                uvs.append([(a + 1) / 2 * extent_u / TILE, (1 - b) / 2 * extent_v / TILE])
            indices += [base, base + 1, base + 2, base, base + 2, base + 3]
    return positions, normals, uvs, indices


def diamond(radius, height):
    positions, normals, uvs, indices = [], [], [], []
    sides = 6
    for k in range(sides):
        a, b = (np.array([np.cos(t), 0, -np.sin(t)]) * radius
                for t in (2 * np.pi * k / sides, 2 * np.pi * (k + 1) / sides))
        for tip, first, second in ((height * 0.4, a, b), (-height * 0.6, b, a)):
            corners = [first, second, np.array([0, tip, 0])]
            n = np.cross(corners[1] - corners[0], corners[2] - corners[0])
            n = n / np.linalg.norm(n)
            for corner in corners:
                indices.append(len(positions))
                positions.append(corner.tolist())
                normals.append(n.tolist())
                uvs.append([0, 0])
    return positions, normals, uvs, indices


def wall_runs():
    """Merges neighbouring wall cells into long boxes, rows first."""
    used = set()
    for z, row in enumerate(MAP):
        x = 0
        while x < len(row):
            end = x
            while end < len(row) and row[end] == "#":
                end += 1
            if end - x > 1:
                used.update((i, z) for i in range(x, end))
                yield x, z, end - x, 1
            x = max(end, x + 1)
    for x in range(len(MAP[0])):
        z = 0
        while z < len(MAP):
            end = z
            while end < len(MAP) and MAP[end][x] == "#" and (x, end) not in used:
                end += 1
            if end > z:
                yield x, z, 1, end - z
            z = max(end, z + 1)


def noise(size, seed, octaves=5):
    """Smooth noise that repeats seamlessly."""
    random = np.random.default_rng(seed)
    total = np.zeros((size, size))
    for octave in range(octaves):
        n = 4 << octave
        grid = random.random((n, n))
        t = np.arange(size) * n / size
        i, f = t.astype(int), t % 1
        f = f * f * (3 - 2 * f)
        rows = grid[i % n] * (1 - f)[:, None] + grid[(i + 1) % n] * f[:, None]
        total += (rows[:, i % n] * (1 - f) + rows[:, (i + 1) % n] * f) / 2**octave
    return total / total.max()


def save(name, rgb):
    Image.fromarray(np.clip(rgb * 255 + 0.5, 0, 255).astype("uint8")).save(OUT / name, optimize=True)


def textures(size=128):
    y, x = np.mgrid[0:size, 0:size]
    row = y // (size // 8)
    column = (x + (row % 2) * (size // 8)) // (size // 4) % 4
    dx = np.minimum((x + (row % 2) * (size // 8)) % (size // 4), size // 4 - 1 - (x + (row % 2) * (size // 8)) % (size // 4))
    dy = np.minimum(y % (size // 8), size // 8 - 1 - y % (size // 8))
    edge = np.clip(np.minimum(dx, dy) / 2.0, 0, 1)
    shade = np.random.default_rng(1).random((8, 4))[row, column]
    grain = noise(size, 2)
    brick = np.array([0.62, 0.30, 0.20]) * (0.75 + 0.3 * shade + 0.35 * (grain - 0.5))[..., None]
    mortar = np.array([0.62, 0.60, 0.55]) * (0.8 + 0.3 * grain)[..., None]
    save("bricks.png", mortar + (brick - mortar) * edge[..., None])

    height = edge * 2.0 + grain * 1.6
    gx = (np.roll(height, -1, 1) - np.roll(height, 1, 1)) / 2
    gy = (np.roll(height, -1, 0) - np.roll(height, 1, 0)) / 2
    normal = np.dstack([-gx, gy, np.ones_like(gx)])
    normal /= np.linalg.norm(normal, axis=2, keepdims=True)
    save("bricks-normal.png", normal * 0.5 + 0.5)

    slab = size // 2
    joint = np.minimum(np.minimum(x % slab, slab - 1 - x % slab), np.minimum(y % slab, slab - 1 - y % slab))
    tone = np.random.default_rng(5).random((2, 2))[y // slab, x // slab]
    stone = np.array([0.50, 0.52, 0.48]) * (0.7 + 0.2 * tone + 0.35 * noise(size, 7))[..., None]
    save("floor.png", stone * np.where(joint < 1, 0.55, 1)[..., None])


def check_solvable():
    cells = {(x, z): c for z, row in enumerate(MAP) for x, c in enumerate(row)}
    reached = {at for at, c in cells.items() if c == "S"}
    pending = list(reached)
    while pending:
        x, z = pending.pop()
        for at in ((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)):
            if cells[at] != "#" and at not in reached:
                reached.add(at)
                pending.append(at)
    missed = [at for at, c in cells.items() if c == "o" and at not in reached]
    if missed:
        raise SystemExit(f"Gems that cannot be reached: {missed}")


def main():
    check_solvable()
    OUT.mkdir(parents=True, exist_ok=True)
    textures()
    gltf = Gltf()
    width, depth = len(MAP[0]) * CELL, len(MAP) * CELL
    bricks, floor, gem, bulb, metal = range(5)

    ground = gltf.mesh(*box((width, 0.2, depth)), floor)
    gltf.node("floor", mesh=ground, translation=[width / 2, -0.1, depth / 2])

    shapes = {}
    for i, (x, z, w, d) in enumerate(wall_runs()):
        if (w, d) not in shapes:
            shapes[w, d] = gltf.mesh(*box((w * CELL, HEIGHT, d * CELL)), bricks)
        centre = [(x + w / 2) * CELL, HEIGHT / 2, (z + d / 2) * CELL]
        gltf.node(f"wall-{i}", mesh=shapes[w, d], translation=centre)

    gem_mesh = gltf.mesh(*diamond(0.22, 0.75), gem)
    bulb_mesh = gltf.mesh(*box((0.22, 0.22, 0.22)), bulb)
    post_mesh = gltf.mesh(*box((0.07, 2.4, 0.07)), metal)
    gems = 0
    for z, row in enumerate(MAP):
        for x, cell in enumerate(row):
            centre = [(x + 0.5) * CELL, 0, (z + 0.5) * CELL]
            at = lambda height: [centre[0], height, centre[2]]
            if cell == "S":
                turn = -np.sqrt(0.5)
                gltf.node("start", camera=0, translation=at(1.6), rotation=[0, turn, 0, -turn])
            elif cell == "o":
                gltf.node(f"gem-{gems}", mesh=gem_mesh, translation=at(1.0))
                gems += 1
            elif cell == "L":
                corner = lambda height: [centre[0], height, centre[2] - CELL * 0.42]
                gltf.node("post", mesh=post_mesh, translation=corner(1.2))
                gltf.node("bulb", mesh=bulb_mesh, translation=corner(2.45))
                light = {"KHR_lights_punctual": {"light": 1}}
                gltf.node("lamp", translation=[centre[0], 2.4, centre[2] - CELL * 0.2], extensions=light)

    # Turns −Z towards the sunlight: down, then around the vertical axis.
    pitch, yaw = np.radians(-52) / 2, np.radians(35) / 2
    sun = [np.cos(yaw) * np.sin(pitch), np.sin(yaw) * np.cos(pitch), -np.sin(yaw) * np.sin(pitch), np.cos(yaw) * np.cos(pitch)]
    gltf.node("sun", rotation=[float(c) for c in sun], extensions={"KHR_lights_punctual": {"light": 0}})

    def colored(color, metallic=0, roughness=0.8, **extra):
        return {
            "pbrMetallicRoughness": {
                "baseColorFactor": [*color, 1],
                "metallicFactor": metallic,
                "roughnessFactor": roughness,
                **extra,
            }
        }

    document = {
        "asset": {"version": "2.0", "generator": "scripts/build-level.py"},
        "extensionsUsed": ["KHR_lights_punctual", "KHR_materials_emissive_strength"],
        "extensionsRequired": ["KHR_lights_punctual"],
        "extensions": {
            "KHR_lights_punctual": {
                "lights": [
                    {"type": "directional", "color": [1, 0.93, 0.8], "intensity": 2.6},
                    {"type": "point", "color": [1, 0.72, 0.4], "intensity": 3},
                ]
            }
        },
        "scene": 0,
        "scenes": [{"nodes": list(range(len(gltf.nodes)))}],
        "nodes": gltf.nodes,
        "cameras": [{"type": "perspective", "perspective": {"yfov": 1.1, "znear": 0.05, "zfar": 200}}],
        "meshes": gltf.meshes,
        "materials": [
            {**colored((1, 1, 1), baseColorTexture={"index": 0}), "normalTexture": {"index": 1}},
            colored((1, 1, 1), baseColorTexture={"index": 2}),
            {**colored((0, 0, 0)), "emissiveFactor": [0.15, 0.95, 0.75]},
            {**colored((0, 0, 0)), "emissiveFactor": [1, 0.8, 0.5],
             "extensions": {"KHR_materials_emissive_strength": {"emissiveStrength": 4}}},
            colored((0.25, 0.25, 0.28), metallic=1, roughness=0.5),
        ],
        "textures": [{"source": i, "sampler": 0} for i in range(3)],
        "samplers": [{"wrapS": 10497, "wrapT": 10497}],
        "images": [{"uri": u} for u in ("bricks.png", "bricks-normal.png", "floor.png")],
        "accessors": gltf.accessors,
        "bufferViews": gltf.views,
        "buffers": [
            {
                "byteLength": len(gltf.data),
                "uri": "data:application/octet-stream;base64," + base64.b64encode(gltf.data).decode(),
            }
        ],
    }
    (OUT / "maze.gltf").write_text(json.dumps(document, separators=(",", ":")) + "\n")
    print(f"{len(gltf.nodes)} nodes, {gems} gems")


if __name__ == "__main__":
    main()
