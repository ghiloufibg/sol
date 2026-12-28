package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.FastMath;

/**
 * The GGX model of rough metal: a relief of tiny mirrors whose slopes follow a distribution of
 * width {@code alpha}, partly hiding each other. Directions are in the frame of the surface.
 */
final class Ggx {

  private static final float TWO_PI = 2 * FastMath.PI;

  private Ggx() {}

  /** Density of facets with a unit normal, per unit of area and solid angle. */
  static float distribution(final float x, final float y, final float z, final float alpha) {
    final float a2 = alpha * alpha;
    // Written without 1 − z², which loses all its digits when alpha is small.
    final float d = (x * x + y * y) / a2 + z * z;
    return 1 / (FastMath.PI * a2 * d * d);
  }

  /** Share of the facets that are visible from a direction (Smith), divided by {@code 2 z}. */
  static float visibilityOverTwiceCosine(final float z, final float alpha) {
    final float a2 = alpha * alpha;
    return 1 / (z + (float) Math.sqrt(a2 + (1 - a2) * z * z));
  }

  static float visibility(final float z, final float alpha) {
    return 2 * z * visibilityOverTwiceCosine(z, alpha);
  }

  /**
   * Reflects the outgoing direction of a point on a facet chosen among those that it can see, and
   * leaves the result in the sample. See J. Dupuy and A. Benyoub, "Sampling Visible GGX Normals
   * with Spherical Caps".
   */
  static void reflect(
      final float outX,
      final float outY,
      final float outZ,
      final float alpha,
      final float a,
      final float b,
      final BsdfSample sample) {
    // Stretch the surface so that the facets cover a hemisphere uniformly.
    float vx = outX * alpha;
    float vy = outY * alpha;
    float vz = outZ;
    final float stretched = 1 / (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
    vx *= stretched;
    vy *= stretched;
    vz *= stretched;
    // Its reflections of the view are uniform on a spherical cap.
    final float z = (1 - a) * (1 + vz) - vz;
    final float radius = (float) Math.sqrt(Math.max(1 - z * z, 0f));
    float hx = (radius * FastMath.cos(TWO_PI * b) + vx) * alpha;
    float hy = (radius * FastMath.sin(TWO_PI * b) + vy) * alpha;
    float hz = Math.max(z + vz, 0f);
    final float length = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
    hx /= length;
    hy /= length;
    hz /= length;
    final float twice = 2 * (outX * hx + outY * hy + outZ * hz);
    sample.x = twice * hx - outX;
    sample.y = twice * hy - outY;
    sample.z = twice * hz - outZ;
  }
}
