package io.github.ghiloufibg.sol.trace;

/**
 * Moves the origin of a ray just off the surface that it leaves, so that it does not hit that
 * surface again. The step follows the precision of each coordinate: a fixed distance would be too
 * small far from the origin of the world, and visible on small objects. See C. Wächter and N.
 * Binder, "A Fast and Robust Method for Avoiding Self-Intersection", Ray Tracing Gems, chapter 6.
 */
final class RayOffset {

  private static final float NEAR_ORIGIN = 1f / 32;
  private static final float ABSOLUTE_STEP = 1f / 65536;
  private static final float UNITS_IN_LAST_PLACE = 256;

  private RayOffset() {}

  /**
   * Moves one coordinate.
   *
   * @param normal coordinate of the unit geometric normal on the side of the new ray
   */
  static float move(final float position, final float normal) {
    if (Math.abs(position) < NEAR_ORIGIN) {
      return position + ABSOLUTE_STEP * normal;
    }
    final int units = (int) (UNITS_IN_LAST_PLACE * normal);
    return Float.intBitsToFloat(
        Float.floatToRawIntBits(position) + (position < 0 ? -units : units));
  }
}
