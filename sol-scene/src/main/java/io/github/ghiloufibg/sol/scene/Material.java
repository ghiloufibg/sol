package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Vec3;

/** What a surface is made of, in physical terms shared by both renderers. */
public sealed interface Material {

  /** A plain light grey, for surfaces without material. */
  Material DEFAULT = Diffuse.of(Vec3.splat(0.7f));

  /**
   * A matte surface.
   *
   * @param specular strength of the Blinn–Phong highlight, used by the rasterizer only
   * @param shininess sharpness of that highlight
   */
  record Diffuse(Vec3 albedo, Texture albedoMap, Texture normalMap, float specular, float shininess)
      implements Material {

    public static Diffuse of(final Vec3 albedo) {
      return new Diffuse(albedo, Texture.WHITE, Texture.FLAT, 0, 1);
    }

    public static Diffuse textured(final Texture albedoMap) {
      return new Diffuse(Vec3.ONE, albedoMap, Texture.FLAT, 0, 1);
    }
  }

  /**
   * A metal.
   *
   * @param reflectance colour reflected at normal incidence
   * @param roughness perceptual roughness between 0 and 1, the square root of the GGX alpha
   */
  record Metal(Vec3 reflectance, Texture reflectanceMap, Texture normalMap, float roughness)
      implements Material {

    public static Metal of(final Vec3 reflectance, final float roughness) {
      return new Metal(reflectance, Texture.WHITE, Texture.FLAT, roughness);
    }
  }

  /** Clear glass. The rasterizer, which has no transparency, draws it as a pale glossy solid. */
  record Glass(float indexOfRefraction) implements Material {}

  /** A light source, emitting the same radiance in every direction from its front side. */
  record Emissive(Vec3 radiance) implements Material {}
}
