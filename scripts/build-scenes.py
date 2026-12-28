#!/usr/bin/env python3
"""Writes the test scenes of the path tracer to scenes/*.gltf.

Needs numpy. The results are committed, so this only has to run after changing a scene. Every
triangle is flat: smooth normals are where path tracers legitimately disagree with each other.
"""

import base64
import json
import pathlib

import numpy as np

OUT = pathlib.Path(__file__).parent.parent / "scenes"

WHITE = {"color": (0.73, 0.73, 0.73)}
RED = {"color": (0.65, 0.05, 0.05)}
GREEN = {"color": (0.12, 0.45, 0.15)}


def quad(a, b, c, d):
    """Two triangles; the front side sees a, b, c, d in counter-clockwise order."""
    return np.array([[a, b, c], [a, c, d]], dtype=float)


def box(size, centre, turn=0.0):
    x, y, z = np.array(size) / 2
    corners = np.array([[sx * x, sy * y, sz * z] for sz in (-1, 1) for sy in (-1, 1) for sx in (-1, 1)])
    c, s = np.cos(np.radians(turn)), np.sin(np.radians(turn))
    corners = corners @ np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]]).T + np.array(centre)
    faces = [(4, 5, 7, 6), (1, 0, 2, 3), (5, 1, 3, 7), (0, 4, 6, 2), (6, 7, 3, 2), (0, 1, 5, 4)]
    return np.concatenate([quad(*corners[list(face)]) for face in faces])


def ball(radius, centre, subdivisions):
    """A sphere of flat triangles, from an octahedron."""
    e = np.eye(3)
    triangles = np.array([[e[0] * sx, e[1] * sy, e[2] * sz] if sx * sy * sz > 0
                          else [e[1] * sy, e[0] * sx, e[2] * sz]
                          for sx in (1, -1) for sy in (1, -1) for sz in (1, -1)])
    for _ in range(subdivisions):
        a, b, c = triangles[:, 0], triangles[:, 1], triangles[:, 2]
        ab, bc, ca = (m / np.linalg.norm(m, axis=1, keepdims=True) for m in (a + b, b + c, c + a))
        triangles = np.concatenate([np.stack(t, axis=1) for t in ((a, ab, ca), (ab, b, bc), (ca, bc, c), (ab, bc, ca))])
    return triangles * radius + np.array(centre)


def material(name, color=(0, 0, 0), emission=None, metallic=0, roughness=1, glass=None):
    result = {
        "name": name,
        "pbrMetallicRoughness": {
            "baseColorFactor": [*color, 1],
            "metallicFactor": metallic,
            "roughnessFactor": roughness,
        },
    }
    extensions = {}
    if emission:
        strength = max(max(emission), 1)
        result["emissiveFactor"] = [e / strength for e in emission]
        extensions["KHR_materials_emissive_strength"] = {"emissiveStrength": strength}
    if glass:
        extensions["KHR_materials_transmission"] = {"transmissionFactor": 1}
        extensions["KHR_materials_ior"] = {"ior": glass}
    if extensions:
        result["extensions"] = extensions
    return result


def look_at(eye, target, fov):
    back = np.array(eye, dtype=float) - target
    back /= np.linalg.norm(back)
    right = np.cross([0, 1, 0], back)
    right /= np.linalg.norm(right)
    matrix = np.eye(4)
    matrix[:3, 0], matrix[:3, 1], matrix[:3, 2], matrix[:3, 3] = right, np.cross(back, right), back, eye
    return {"matrix": matrix.T.flatten().tolist(), "fov": np.radians(fov)}


def write(name, camera, objects):
    data = bytearray()
    views, accessors, meshes, nodes, materials = [], [], [], [], []

    def accessor(values):
        array = np.asarray(values, dtype="<f4").reshape(-1, 3)
        views.append({"buffer": 0, "byteOffset": len(data), "byteLength": array.nbytes})
        data.extend(array.tobytes())
        accessors.append({"bufferView": len(views) - 1, "componentType": 5126, "count": len(array), "type": "VEC3",
                          "min": array.min(axis=0).tolist(), "max": array.max(axis=0).tolist()})
        return len(accessors) - 1

    for label, triangles, look in objects:
        n = np.cross(triangles[:, 1] - triangles[:, 0], triangles[:, 2] - triangles[:, 0])
        n /= np.linalg.norm(n, axis=1, keepdims=True)
        attributes = {"POSITION": accessor(triangles), "NORMAL": accessor(np.repeat(n, 3, axis=0))}
        materials.append(material(label, **look))
        meshes.append({"primitives": [{"attributes": attributes, "material": len(materials) - 1}]})
        nodes.append({"name": label, "mesh": len(meshes) - 1})
    nodes.append({"name": "camera", "camera": 0, "matrix": camera["matrix"]})
    used = sorted({e for m in materials for e in m.get("extensions", {})})
    document = {
        "asset": {"version": "2.0", "generator": "scripts/build-scenes.py"},
        **({"extensionsUsed": used} if used else {}),
        "scene": 0,
        "scenes": [{"nodes": list(range(len(nodes)))}],
        "nodes": nodes,
        "cameras": [{"type": "perspective", "perspective": {"yfov": camera["fov"], "znear": 0.01, "zfar": 100}}],
        "meshes": meshes,
        "materials": materials,
        "accessors": accessors,
        "bufferViews": views,
        "buffers": [{"byteLength": len(data),
                     "uri": "data:application/octet-stream;base64," + base64.b64encode(data).decode()}],
    }
    OUT.mkdir(exist_ok=True)
    (OUT / f"{name}.gltf").write_text(json.dumps(document, separators=(",", ":")) + "\n")


def room(floor=WHITE):
    """The Cornell box, 2 units wide, open towards +Z."""
    return [
        ("floor", quad((-1, 0, 1), (1, 0, 1), (1, 0, -1), (-1, 0, -1)), floor),
        ("ceiling", quad((-1, 2, -1), (1, 2, -1), (1, 2, 1), (-1, 2, 1)), WHITE),
        ("back", quad((-1, 0, -1), (1, 0, -1), (1, 2, -1), (-1, 2, -1)), WHITE),
        ("left", quad((-1, 0, 1), (-1, 0, -1), (-1, 2, -1), (-1, 2, 1)), RED),
        ("right", quad((1, 0, -1), (1, 0, 1), (1, 2, 1), (1, 2, -1)), GREEN),
    ]


def ceiling_light(half, emission):
    corners = ((-half, 1.98, -half), (half, 1.98, -half), (half, 1.98, half), (-half, 1.98, half))
    return ("light", quad(*corners), {"emission": emission})


def main():
    camera = look_at((0, 1, 3.8), (0, 1, 0), 39.3)
    write("cornell-box", camera, [
        *room(),
        ceiling_light(0.25, (17, 12, 4)),
        ("tall", box((0.6, 1.2, 0.6), (-0.33, 0.6, -0.3), 17), WHITE),
        ("short", box((0.6, 0.6, 0.6), (0.35, 0.3, 0.35), -18), WHITE),
    ])
    metal = lambda roughness: {"color": (1, 1, 1), "metallic": 1, "roughness": roughness}
    write("cornell-metal", camera, [
        *room(),
        ceiling_light(0.5, (6, 5, 3.5)),
        ("tall", box((0.6, 1.2, 0.6), (-0.4, 0.6, -0.3), 17), metal(0.35)),
        ("ball", ball(0.4, (0.42, 0.4, 0.3), 3), metal(0.6)),
    ])
    write("cornell-glass", camera, [
        *room(),
        ceiling_light(0.6, (5, 4.2, 3)),
        ("tall", box((0.6, 1.2, 0.6), (-0.4, 0.6, -0.3), 17), WHITE),
        ("ball", ball(0.4, (0.35, 0.45, 0.35), 3), {"color": (1, 1, 1), "glass": 1.5}),
    ])
    # After Eric Veach: glossy plates, each reflecting lights of very different sizes.
    # The lights stay out of view: seen directly, their edges would hide the noise of reflections.
    plates = []
    eye, lights = np.array([0, 2.2, 7.5]), np.array([0, 2.6, -2.5])
    for i, roughness in enumerate((0.1, 0.22, 0.36, 0.55)):
        centre = np.array([0, 0.15 + 0.3 * (3 - i) ** 1.25, -1.1 + 1.15 * i])
        to_eye, to_light = eye - centre, lights - centre
        normal = to_eye / np.linalg.norm(to_eye) + to_light / np.linalg.norm(to_light)
        normal /= np.linalg.norm(normal)
        along = np.cross([1, 0, 0], normal) * 0.42
        side = np.array([2.2, 0, 0])
        plates.append((f"plate-{i}", quad(centre - side + along * -1, centre + side - along, centre + side + along, centre - side + along)[:, ::-1],
                       {"color": (1, 1, 1), "metallic": 1, "roughness": roughness}))
    write("mis-plates", look_at(eye, (0, 0.26, 0), 24), [
        ("floor", quad((-8, -0.6, 6), (8, -0.6, 6), (8, -0.6, -5), (-8, -0.6, -5)), {"color": (0.4, 0.4, 0.4)}),
        ("wall", quad((-8, -0.6, -4), (8, -0.6, -4), (8, 8, -4), (-8, 8, -4)), {"color": (0.4, 0.4, 0.4)}),
        *plates,
        ("light-small", ball(0.04, (-1.7, 2.6, -2.5), 1), {"emission": (700, 420, 220)}),
        ("light-medium", ball(0.17, (-0.6, 2.6, -2.5), 2), {"emission": (30, 38, 25)}),
        ("light-large", ball(0.5, (1.1, 2.6, -2.5), 2), {"emission": (2.2, 3.4, 4.6)}),
    ])


if __name__ == "__main__":
    main()
