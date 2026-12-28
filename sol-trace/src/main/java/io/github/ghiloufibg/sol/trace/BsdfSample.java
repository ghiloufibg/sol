package io.github.ghiloufibg.sol.trace;

/** A direction for the rest of a path, and what a material does with the light from there. */
final class BsdfSample {

  /** Unit direction in the frame of the {@link SurfacePoint}. */
  float x;

  float y;
  float z;

  /**
   * After {@link Bsdf#sample}: share of the light kept, divided by the density of the direction.
   * After {@link Bsdf#evaluate}: share of the light kept, including the cosine.
   */
  float red;

  float green;
  float blue;

  /** Probability per unit of solid angle of choosing this direction; unused for single ones. */
  float density;

  /** Whether the direction is one of a few possible ones, as with a mirror. */
  boolean single;

  /** Whether the path goes through the surface. */
  boolean transmitted;

  /** Factor undoing the change of radiance caused by refraction, which is not a loss of light. */
  float radianceScale;

  void setColor(final float r, final float g, final float b) {
    red = r;
    green = g;
    blue = b;
  }
}
