package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Texture;

/**
 * A material in the form read while tracing.
 *
 * @param color albedo, or reflectance at normal incidence
 * @param colorMap multiplies the colour, or null
 * @param normalMap bends the normals, or null
 * @param emission radiance leaving the front side
 */
record SurfaceMaterial(
    Kind kind, Vec3 color, TextureReader colorMap, TextureReader normalMap, Vec3 emission) {

  enum Kind {
    DIFFUSE,
    /** Reflects nothing. */
    LIGHT
  }

  static SurfaceMaterial of(final Material material) {
    return switch (material) {
      case final Material.Diffuse d -> diffuse(d.albedo(), d.albedoMap(), d.normalMap());
      case final Material.Metal m -> diffuse(m.reflectance(), m.reflectanceMap(), m.normalMap());
      case final Material.Glass _ -> diffuse(Vec3.splat(0.8f), Texture.WHITE, Texture.FLAT);
      case final Material.Emissive e ->
          new SurfaceMaterial(Kind.LIGHT, Vec3.ZERO, null, null, e.radiance());
    };
  }

  private static SurfaceMaterial diffuse(
      final Vec3 color, final Texture colorMap, final Texture normalMap) {
    return new SurfaceMaterial(
        Kind.DIFFUSE,
        color,
        TextureReader.ofColors(colorMap),
        TextureReader.ofNormals(normalMap),
        Vec3.ZERO);
  }
}
