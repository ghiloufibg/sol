package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Rng;

/** How materials scatter light. Directions are in the frame of the surface, z being the normal. */
final class Bsdf {

  private static final float TWO_PI = 2 * FastMath.PI;
  private static final float INVERSE_PI = 1 / FastMath.PI;

  private final boolean energyCompensation;

  Bsdf(final boolean energyCompensation) {
    this.energyCompensation = energyCompensation;
  }

  /** Chooses a direction; false when the path ends here. */
  boolean sample(final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    sample.single = false;
    sample.transmitted = false;
    sample.radianceScale = 1;
    return switch (point.material.kind()) {
      case DIFFUSE -> sampleDiffuse(point, rng, sample);
      case METAL -> sampleMetal(point, rng, sample);
      case GLASS -> sampleGlass(point, rng, sample);
      case LIGHT -> false;
    };
  }

  /**
   * Computes what the material does with light from the direction already in the sample; false when
   * nothing is kept, or when only a single direction would be.
   */
  boolean evaluate(final SurfacePoint point, final BsdfSample sample) {
    if (!(sample.z > 0)) {
      return false;
    }
    return switch (point.material.kind()) {
      case DIFFUSE -> evaluateDiffuse(point, sample);
      case METAL -> evaluateMetal(point, sample);
      case GLASS, LIGHT -> false;
    };
  }

  /**
   * The density cos θ / π cancels the cosine of the rendering equation and the 1/π of a matte
   * surface: only the albedo remains.
   */
  private static boolean sampleDiffuse(
      final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    sampleCosine(rng.nextFloat(), rng.nextFloat(), sample);
    sample.density = sample.z * INVERSE_PI;
    sample.setColor(point.red, point.green, point.blue);
    return sample.z > 0;
  }

  private static boolean evaluateDiffuse(final SurfacePoint point, final BsdfSample sample) {
    final float share = sample.z * INVERSE_PI;
    sample.density = share;
    sample.setColor(point.red * share, point.green * share, point.blue * share);
    return true;
  }

  /** A uniform point of the unit disk, raised to the hemisphere: density cos θ / π. */
  static void sampleCosine(final float a, final float b, final BsdfSample sample) {
    final float radius = (float) Math.sqrt(a);
    sample.x = radius * FastMath.cos(TWO_PI * b);
    sample.y = radius * FastMath.sin(TWO_PI * b);
    sample.z = (float) Math.sqrt(1 - a);
  }

  private boolean sampleMetal(final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    final float alpha = point.material.alpha();
    Ggx.reflect(
        point.outX, point.outY, point.outZ, alpha, rng.nextFloat(), rng.nextFloat(), sample);
    if (!evaluate(point, sample)) {
      return false;
    }
    final float scale = 1 / sample.density;
    sample.setColor(sample.red * scale, sample.green * scale, sample.blue * scale);
    return true;
  }

  /**
   * Fresnel × distribution × visibility / (4 cos θo cos θi), times cos θi. Choosing facets among
   * the visible ones gives the same expression without the Fresnel term and the visibility from θi.
   */
  private boolean evaluateMetal(final SurfacePoint point, final BsdfSample sample) {
    final float alpha = point.material.alpha();
    float hx = point.outX + sample.x;
    float hy = point.outY + sample.y;
    float hz = point.outZ + sample.z;
    final float length = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
    hx /= length;
    hy /= length;
    hz /= length;
    sample.density =
        Ggx.distribution(hx, hy, hz, alpha)
            * Ggx.visibilityOverTwiceCosine(point.outZ, alpha)
            * 0.5f;
    if (!(sample.density > 0)) {
      return false;
    }
    final float cosine = Math.min(point.outX * hx + point.outY * hy + point.outZ * hz, 1f);
    final float grazing = 1 - cosine;
    final float grazing2 = grazing * grazing;
    final float schlick = grazing2 * grazing2 * grazing;
    final float share = sample.density * Ggx.visibility(sample.z, alpha);
    final float lost = energyCompensation ? 1 / GgxAlbedo.get(point.outZ, alpha) - 1 : 0;
    sample.setColor(
        share * reflect(point.red, schlick, lost),
        share * reflect(point.green, schlick, lost),
        share * reflect(point.blue, schlick, lost));
    return true;
  }

  private static float reflect(final float normal, final float schlick, final float lost) {
    return (normal + (1 - normal) * schlick) * (1 + normal * lost);
  }

  /** Reflection or refraction, chosen in proportion to the light that each one carries. */
  private static boolean sampleGlass(
      final SurfacePoint point, final Rng rng, final BsdfSample sample) {
    sample.single = true;
    sample.setColor(1, 1, 1);
    final float index = point.material.indexOfRefraction();
    // Ratio between the side of the arriving ray and the other one.
    final float ratio = point.front ? 1 / index : index;
    final float cosine = Math.min(point.outZ, 1f);
    final float sine2 = ratio * ratio * (1 - cosine * cosine);
    final float refracted = (float) Math.sqrt(Math.max(1 - sine2, 0f));
    if (sine2 >= 1 || rng.nextFloat() < fresnel(cosine, refracted, ratio)) {
      sample.x = -point.outX;
      sample.y = -point.outY;
      sample.z = point.outZ;
      return true;
    }
    sample.transmitted = true;
    sample.x = -point.outX * ratio;
    sample.y = -point.outY * ratio;
    sample.z = -refracted;
    // The same light in a wider cone has a lower radiance.
    final float squeezed = ratio * ratio;
    sample.setColor(squeezed, squeezed, squeezed);
    sample.radianceScale = 1 / squeezed;
    return true;
  }

  /** Share of unpolarized light that is reflected. */
  static float fresnel(final float cosine, final float refracted, final float ratio) {
    final float parallel = (cosine - ratio * refracted) / (cosine + ratio * refracted);
    final float perpendicular = (ratio * cosine - refracted) / (ratio * cosine + refracted);
    return 0.5f * (parallel * parallel + perpendicular * perpendicular);
  }
}
