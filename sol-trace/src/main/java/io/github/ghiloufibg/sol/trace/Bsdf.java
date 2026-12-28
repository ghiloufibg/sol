package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Rng;

/** How materials scatter light. Directions are in the frame of the surface, z being the normal. */
final class Bsdf {

  private static final float TWO_PI = 2 * FastMath.PI;

  private Bsdf() {}

  /** Chooses a direction; false when the path ends here. */
  static boolean sample(final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    return switch (point.material.kind()) {
      case DIFFUSE -> sampleDiffuse(point, rng, sample);
      case LIGHT -> false;
    };
  }

  /**
   * The density cos θ / π cancels the cosine of the rendering equation and the 1/π of a matte
   * surface: only the albedo remains.
   */
  private static boolean sampleDiffuse(
      final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    sampleCosine(rng.nextFloat(), rng.nextFloat(), sample);
    sample.red = point.red;
    sample.green = point.green;
    sample.blue = point.blue;
    return sample.z > 0;
  }

  /** A uniform point of the unit disk, raised to the hemisphere: density cos θ / π. */
  static void sampleCosine(final float a, final float b, final BsdfSample sample) {
    final float radius = (float) Math.sqrt(a);
    sample.x = radius * FastMath.cos(TWO_PI * b);
    sample.y = radius * FastMath.sin(TWO_PI * b);
    sample.z = (float) Math.sqrt(1 - a);
  }
}
