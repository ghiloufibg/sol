package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;

/**
 * A material in the form read while tracing.
 *
 * @param color albedo, or reflectance at normal incidence
 * @param colorMap multiplies the colour, or null
 * @param normalMap bends the normals, or null
 * @param alpha width of the distribution of the microscopic facets of a metal
 * @param indexOfRefraction of a glass
 * @param emission radiance leaving the front side
 */
record SurfaceMaterial(
    Kind kind,
    Vec3 color,
    TextureReader colorMap,
    TextureReader normalMap,
    float alpha,
    float indexOfRefraction,
    Vec3 emission) {

  /** A perfect mirror has no finite density: the smoothest metal is slightly rough instead. */
  private static final float MIN_ALPHA = 1e-3f;

  enum Kind {
    DIFFUSE,
    METAL,
    GLASS,
    /** Reflects nothing. */
    LIGHT
  }

  static SurfaceMaterial of(final Material material) {
    return switch (material) {
      case final Material.Diffuse d ->
          new SurfaceMaterial(
              Kind.DIFFUSE,
              d.albedo(),
              TextureReader.ofColors(d.albedoMap()),
              TextureReader.ofNormals(d.normalMap()),
              1,
              1,
              Vec3.ZERO);
      case final Material.Metal m ->
          new SurfaceMaterial(
              Kind.METAL,
              m.reflectance(),
              TextureReader.ofColors(m.reflectanceMap()),
              TextureReader.ofNormals(m.normalMap()),
              Math.max(m.roughness() * m.roughness(), MIN_ALPHA),
              1,
              Vec3.ZERO);
      case final Material.Glass g ->
          new SurfaceMaterial(
              Kind.GLASS, Vec3.ONE, null, null, 0, g.indexOfRefraction(), Vec3.ZERO);
      case final Material.Emissive e ->
          new SurfaceMaterial(Kind.LIGHT, Vec3.ZERO, null, null, 1, 1, e.radiance());
    };
  }
}
