package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;

/** A mesh placed in the world. */
public record Instance(
    String name, Mesh mesh, Material material, boolean doubleSided, Mat4 transform, Aabb bounds) {}
