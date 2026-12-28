package io.github.ghiloufibg.sol.core;

/** Conversion between linear light and 8-bit sRGB, through tables so that it is fast and exact. */
public final class Srgb {

  private static final int ENCODE_STEPS = 1 << 14;
  private static final float[] DECODE = new float[256];
  private static final byte[] ENCODE = new byte[ENCODE_STEPS + 1];

  static {
    for (int i = 0; i < DECODE.length; i++) {
      DECODE[i] = (float) decodeExactly(i / 255.0);
    }
    for (int i = 0; i <= ENCODE_STEPS; i++) {
      ENCODE[i] = (byte) StrictMath.round(encodeExactly((double) i / ENCODE_STEPS) * 255.0);
    }
  }

  private Srgb() {}

  /** Linear value of an 8-bit sRGB component. */
  public static float decode(final int component) {
    return DECODE[component & 0xFF];
  }

  /** 8-bit sRGB component of a linear value; out-of-range values are clamped and NaN gives 0. */
  public static int encode(final float linear) {
    // The comparison is written so that NaN falls into the first branch.
    if (!(linear > 0f)) {
      return 0;
    }
    return linear >= 1f ? 255 : ENCODE[(int) (linear * ENCODE_STEPS + 0.5f)] & 0xFF;
  }

  public static int pack(final float r, final float g, final float b) {
    return 0xFF000000 | encode(r) << 16 | encode(g) << 8 | encode(b);
  }

  private static double decodeExactly(final double encoded) {
    return encoded <= 0.04045 ? encoded / 12.92 : StrictMath.pow((encoded + 0.055) / 1.055, 2.4);
  }

  private static double encodeExactly(final double linear) {
    return linear <= 0.0031308 ? linear * 12.92 : 1.055 * StrictMath.pow(linear, 1 / 2.4) - 0.055;
  }
}
