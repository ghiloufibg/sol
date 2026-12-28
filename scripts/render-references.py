#!/usr/bin/env python3
"""Renders the scenes of scenes/ with Mitsuba 3, as references for the path tracer.

Needs numpy and mitsuba (pip install mitsuba==3.10.0) and, for its fastest variant, LLVM. Reads the
same glTF files as Sól and writes linear images to references/<scene>.pfm. The images are compared
by: mvn verify -Preference

  scripts/render-references.py [scene ...]
"""

import base64
import json
import pathlib
import sys
import tempfile

import mitsuba as mi
import numpy as np

ROOT = pathlib.Path(__file__).parent.parent
SIZE = 64
PASSES = 64
SAMPLES = {"cornell-box": 1024, "cornell-metal": 1024, "cornell-glass": 8192, "mis-plates": 2048}


def variant():
    try:
        mi.set_variant("llvm_ad_rgb")
        mi.Float(1) + mi.Float(1)
    except Exception:
        mi.set_variant("scalar_rgb")


def bsdf(material):
    """The same translation as GltfMaterials."""
    surface = material["pbrMetallicRoughness"]
    color = {"type": "rgb", "value": surface["baseColorFactor"][:3]}
    extensions = material.get("extensions", {})
    if "KHR_materials_transmission" in extensions:
        return {"type": "dielectric", "int_ior": extensions["KHR_materials_ior"]["ior"], "ext_ior": 1.0}
    if surface["metallicFactor"] >= 0.5:
        # Sól makes metals brighter at grazing angles, and Mitsuba does not: only white ones agree.
        if min(color["value"]) < 1:
            raise ValueError(f"{material['name']}: only metals of reflectance 1 can be compared")
        return {"type": "twosided", "bsdf": {
            "type": "roughconductor", "distribution": "ggx", "material": "none",
            "alpha": surface["roughnessFactor"] ** 2, "specular_reflectance": color}}
    return {"type": "twosided", "bsdf": {"type": "diffuse", "reflectance": color}}


def write_ply(file, points):
    header = (f"ply\nformat binary_little_endian 1.0\nelement vertex {len(points)}\n"
              "property float x\nproperty float y\nproperty float z\n"
              f"element face {len(points) // 3}\nproperty list uchar int vertex_indices\nend_header\n")
    faces = np.empty(len(points) // 3, dtype=[("count", "u1"), ("index", "<i4", 3)])
    faces["count"] = 3
    faces["index"] = np.arange(len(points)).reshape(-1, 3)
    file.write_bytes(header.encode() + points.astype("<f4").tobytes() + faces.tobytes())


def load(path, folder):
    document = json.loads(path.read_text())
    data = base64.b64decode(document["buffers"][0]["uri"].split(",", 1)[1])
    scene = {"type": "scene", "integrator": {"type": "path", "max_depth": -1, "rr_depth": 8}}
    for node in document["nodes"]:
        if "camera" in node:
            to_world = np.array(node["matrix"]).reshape(4, 4).T @ np.diag([-1, 1, -1, 1])
            fov = document["cameras"][node["camera"]]["perspective"]["yfov"]
            scene["sensor"] = {
                "type": "perspective", "fov": float(np.degrees(fov)), "fov_axis": "y",
                "near_clip": 0.001, "far_clip": 1000.0,
                "to_world": mi.ScalarTransform4f(to_world.tolist()),
                "film": {"type": "hdrfilm", "width": SIZE, "height": SIZE, "rfilter": {"type": "box"},
                         "pixel_format": "rgb", "component_format": "float32"},
                "sampler": {"type": "independent"}}
            continue
        primitive = document["meshes"][node["mesh"]]["primitives"][0]
        accessor = document["accessors"][primitive["attributes"]["POSITION"]]
        view = document["bufferViews"][accessor["bufferView"]]
        points = np.frombuffer(data, "<f4", accessor["count"] * 3, view["byteOffset"]).reshape(-1, 3)
        material = document["materials"][primitive["material"]]
        file = folder / f"{node['name']}.ply"
        write_ply(file, points)
        shape = {"type": "ply", "filename": str(file), "face_normals": True, "bsdf": bsdf(material)}
        if "emissiveFactor" in material:
            strength = material["extensions"]["KHR_materials_emissive_strength"]["emissiveStrength"]
            radiance = [f * strength for f in material["emissiveFactor"]]
            shape["emitter"] = {"type": "area", "radiance": {"type": "rgb", "value": radiance}}
        scene[node["name"]] = shape
    return mi.load_dict(scene)


def main():
    variant()
    out = ROOT / "references"
    out.mkdir(exist_ok=True)
    for name in sys.argv[1:] or SAMPLES:
        with tempfile.TemporaryDirectory() as folder:
            scene = load(ROOT / "scenes" / f"{name}.gltf", pathlib.Path(folder))
        total = np.zeros((SIZE, SIZE, 3))
        squares = np.zeros_like(total)
        for seed in range(PASSES):
            image = np.array(mi.render(scene, spp=SAMPLES[name], seed=seed), dtype=float)
            total += image
            squares += image**2
        mean = total / PASSES
        noise = np.sqrt(np.maximum(squares / PASSES - mean**2, 0) / PASSES)
        with open(out / f"{name}.pfm", "wb") as file:
            file.write(b"PF\n%d %d\n-1.0\n" % (SIZE, SIZE))
            file.write(mean[::-1].astype("<f4").tobytes())
        print(f"{name}: mean {mean.mean():.5f}, own error {np.sqrt((noise**2).mean()):.6f}", flush=True)


if __name__ == "__main__":
    main()
