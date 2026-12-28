package io.github.ghiloufibg.sol.trace;

/** Finds what a ray meets. Directions do not have to be unit vectors. */
interface Intersector {

  /**
   * Finds the closest intersection at a distance in {@code (0, limit]}; among equal distances, the
   * triangle with the lowest index.
   */
  boolean findClosest(
      float ox, float oy, float oz, float dx, float dy, float dz, float limit, Hit hit);

  /** Whether anything lies at a distance in {@code (0, limit)}. */
  boolean isBlocked(
      float ox, float oy, float oz, float dx, float dy, float dz, float limit, Hit scratch);
}
