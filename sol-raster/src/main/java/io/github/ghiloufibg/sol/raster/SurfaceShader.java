package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Texture;
import java.util.Map;
import java.util.function.Function;

/**
 * A material translated into Blinn–Phong terms.
 *
 * @param color multiplies the texture; the emitted radiance when {@code emissive}
 * @param colorMap null when the material has a single colour
 * @param normalMap null when the surface is smooth
 * @param diffuse share of the colour reflected diffusely
 * @param specular strength of the highlight
 * @param tint 1 when highlights take the colour of the surface, as on metals, 0 when they are white
 */
record SurfaceShader(
    Vec3 color,
    MipChain colorMap,
    MipChain normalMap,
    float diffuse,
    float specular,
    float tint,
    float shininess,
    boolean emissive) {

  private static final float MAX_SHININESS = 2048;

  /** Metals reflect their surroundings, which Blinn–Phong cannot do: some diffuse replaces it. */
  private static final float METAL_DIFFUSE = 0.4f;

  private static final Vec3 GLASS_COLOR = new Vec3(0.75f, 0.85f, 0.85f);

  static SurfaceShader of(
      final Material material,
      final Map<Texture, MipChain> colorMaps,
      final Map<Texture, MipChain> normalMaps) {
    final Function<Texture, MipChain> colors =
        t -> t == Texture.WHITE ? null : colorMaps.computeIfAbsent(t, MipChain::ofColors);
    final Function<Texture, MipChain> normals =
        t -> t == Texture.FLAT ? null : normalMaps.computeIfAbsent(t, MipChain::ofNormals);
    return switch (material) {
      case final Material.Diffuse m ->
          new SurfaceShader(
              m.albedo(),
              colors.apply(m.albedoMap()),
              normals.apply(m.normalMap()),
              1,
              m.specular(),
              0,
              Math.min(m.shininess(), MAX_SHININESS),
              false);
      case final Material.Metal m ->
          new SurfaceShader(
              m.reflectance(),
              colors.apply(m.reflectanceMap()),
              normals.apply(m.normalMap()),
              METAL_DIFFUSE,
              1,
              1,
              shininess(m.roughness()),
              false);
      case final Material.Glass _ ->
          new SurfaceShader(GLASS_COLOR, null, null, 0.6f, 0.04f, 0, 500, false);
      case final Material.Emissive m ->
          new SurfaceShader(m.radiance(), null, null, 0, 0, 0, 1, true);
    };
  }

  /** The exponent whose highlight is as wide as the one of a GGX surface. */
  private static float shininess(final float roughness) {
    final float alpha = Math.max(roughness * roughness, 1e-3f);
    return Math.min(Math.max(2 / (alpha * alpha) - 2, 1), MAX_SHININESS);
  }
}
