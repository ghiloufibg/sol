package io.github.ghiloufibg.sol.math;

/**
 * Approximations of transcendental functions built only from exactly specified operations, so that
 * rendered images are identical on every machine. {@link Math} gives no such guarantee, and {@link
 * StrictMath} is too slow per pixel.
 */
public final class FastMath {

  public static final float PI = (float) Math.PI;

  // Coefficients of log2 as an odd series in (m - 1) / (m + 1): 2 / (ln 2 * (2k + 1)).
  public static final float LOG2_C1 = 2.8853900818f;
  public static final float LOG2_C3 = 0.9617966939f;
  public static final float LOG2_C5 = 0.5770780164f;
  public static final float LOG2_C7 = 0.4121985831f;

  /** Bits of sqrt(1/2): the mantissa is reduced to [sqrt(1/2), sqrt(2)). */
  public static final int SQRT_HALF_BITS = 0x3F3504F3;

  // Taylor coefficients of 2^x: ln(2)^k / k!.
  public static final float EXP2_C1 = 0.6931471806f;
  public static final float EXP2_C2 = 0.2402265070f;
  public static final float EXP2_C3 = 0.0555041087f;
  public static final float EXP2_C4 = 0.0096181291f;
  public static final float EXP2_C5 = 0.0013333558f;
  public static final float EXP2_C6 = 0.0001540353f;

  /**
   * Adding 1.5 * 2^23 rounds a small number to an integer, which ends up in the lowest bits of the
   * result. The extra 127 is the bias of floating-point exponents.
   */
  public static final float ROUNDING_SHIFT = 0x1.8p23f + 127;

  private static final double TWO_OVER_PI = 2 / Math.PI;
  private static final double HALF_PI = Math.PI / 2;

  private FastMath() {}

  public static float sin(final float x) {
    final double quarter = Math.rint(x * TWO_OVER_PI);
    return quarterTurn((long) quarter, x - quarter * HALF_PI);
  }

  public static float cos(final float x) {
    final double quarter = Math.rint(x * TWO_OVER_PI);
    return quarterTurn((long) quarter + 1, x - quarter * HALF_PI);
  }

  /** {@code sin(quarter * π/2 + r)} for {@code |r| <= π/4}. */
  private static float quarterTurn(final long quarter, final double r) {
    final double r2 = r * r;
    final double value =
        (quarter & 1) == 0
            ? r * (1 + r2 * (-1.0 / 6 + r2 * (1.0 / 120 + r2 * (-1.0 / 5040 + r2 / 362880))))
            : 1 + r2 * (-0.5 + r2 * (1.0 / 24 + r2 * (-1.0 / 720 + r2 / 40320)));
    return (float) ((quarter & 2) == 0 ? value : -value);
  }

  /** Base-2 logarithm of a positive, normal number. */
  public static float log2(final float x) {
    final int bits = Float.floatToRawIntBits(x);
    final int exponent = (bits - SQRT_HALF_BITS) >> 23;
    final float mantissa = Float.intBitsToFloat(bits - (exponent << 23));
    final float s = (mantissa - 1f) / (mantissa + 1f);
    final float s2 = s * s;
    return exponent + s * (LOG2_C1 + s2 * (LOG2_C3 + s2 * (LOG2_C5 + s2 * LOG2_C7)));
  }

  /** {@code 2^x}, clamped to the range of normal numbers. */
  public static float exp2(final float x) {
    final float clamped = Math.min(Math.max(x, -126f), 127f);
    final float shifted = clamped + ROUNDING_SHIFT;
    final float f = clamped - (shifted - ROUNDING_SHIFT);
    final float fraction =
        1f
            + f
                * (EXP2_C1
                    + f * (EXP2_C2 + f * (EXP2_C3 + f * (EXP2_C4 + f * (EXP2_C5 + f * EXP2_C6)))));
    return fraction * Float.intBitsToFloat(Float.floatToRawIntBits(shifted) << 23);
  }

  /** {@code base^exponent}; 0 when the base is not a positive, normal number. */
  public static float pow(final float base, final float exponent) {
    return base >= Float.MIN_NORMAL ? exp2(exponent * log2(base)) : 0f;
  }
}
