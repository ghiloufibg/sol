#!/bin/sh
# Downloads the freely licensed test models into models/ (gitignored). Existing files are kept.
set -eu
cd "$(dirname "$0")/.."

khronos=https://raw.githubusercontent.com/KhronosGroup/glTF-Sample-Assets/main/Models
meshes=https://raw.githubusercontent.com/alecjacobson/common-3d-test-models/master/data

fetch() {
  if [ ! -f "models/$2" ]; then
    mkdir -p "$(dirname "models/$2")"
    curl -fsSL --retry 3 -o "models/$2.part" "$1"
    mv "models/$2.part" "models/$2"
    echo "models/$2"
  fi
}

# The Stanford bunny and other classics, already converted from PLY to OBJ.
for name in stanford-bunny xyzrgb_dragon teapot; do
  fetch "$meshes/$name.obj" "$name.obj"
done

for name in Box BoxTextured BoxVertexColors Duck Avocado DamagedHelmet Lantern NormalTangentTest MetalRoughSpheres; do
  fetch "$khronos/$name/glTF-Binary/$name.glb" "$name.glb"
done
