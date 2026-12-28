package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.SolImageException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Radiance images: linear light with three 8-bit mantissas and a shared exponent per pixel, read by
 * most image editors. Pixels are not compressed.
 */
public final class HdrFiles {

  private static final int EXPONENT_BIAS = 128;
  private static final float SMALLEST = 1e-32f;

  private HdrFiles() {}

  public static void write(final LinearImage image, final Path file) {
    final byte[] header =
        "#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y %d +X %d\n"
            .formatted(image.height(), image.width())
            .getBytes(StandardCharsets.US_ASCII);
    final float[] data = image.data();
    final ByteBuffer buffer = ByteBuffer.allocate(header.length + data.length / 3 * 4).put(header);
    for (int i = 0; i < data.length; i += 3) {
      buffer.putInt(encode(data[i], data[i + 1], data[i + 2]));
    }
    try {
      ImageFiles.createParent(file);
      Files.write(file, buffer.array());
    } catch (final IOException e) {
      throw new SolImageException("Cannot write " + file, e);
    }
  }

  /** Red, green, blue, exponent; negative and non-finite components become 0 or the maximum. */
  static int encode(final float r, final float g, final float b) {
    final float red = clean(r);
    final float green = clean(g);
    final float blue = clean(b);
    final float max = Math.max(red, Math.max(green, blue));
    if (max < SMALLEST) {
      return 0;
    }
    // The largest mantissa falls in [128, 256).
    final int exponent = Math.getExponent(max) + 1;
    final float scale = Math.scalb(256f, -exponent);
    return (int) (red * scale) << 24
        | (int) (green * scale) << 16
        | (int) (blue * scale) << 8
        | exponent + EXPONENT_BIAS;
  }

  private static float clean(final float value) {
    return value > 0 ? Math.min(value, 0x1p126f) : 0;
  }
}
