package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Vec3;

/** A light without surface. Surfaces that emit light have an emissive {@link Material}. */
public sealed interface Light {

  /**
   * Parallel rays, like sunlight.
   *
   * @param direction where the light travels to
   * @param irradiance received by a surface facing the light
   */
  record Directional(Vec3 direction, Vec3 irradiance) implements Light {}

  /**
   * Light leaving a point equally in every direction.
   *
   * @param intensity irradiance received by a facing surface at distance 1
   */
  record Point(Vec3 position, Vec3 intensity) implements Light {}
}
