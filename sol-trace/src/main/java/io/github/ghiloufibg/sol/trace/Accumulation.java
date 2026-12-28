package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.SolRenderException;
import java.util.Arrays;

/**
 * The sum of the samples of each pixel, to which more can be added. Sums are in double precision:
 * in single precision, small samples would be lost after a few thousand.
 */
public final class Accumulation {

  private final int width;
  private final int height;
  final double[] sums;
  private int samples;

  public Accumulation(final int width, final int height) {
    if (width < 1 || height < 1) {
      throw new SolRenderException("Invalid image size: %dx%d".formatted(width, height));
    }
    this.width = width;
    this.height = height;
    this.sums = new double[Math.multiplyExact(Math.multiplyExact(width, height), 3)];
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  /** Number of samples per pixel so far. */
  public int samples() {
    return samples;
  }

  void addSamples(final int count) {
    samples += count;
  }

  public void clear() {
    Arrays.fill(sums, 0);
    samples = 0;
  }

  /** Writes the average of the samples, black when there are none. */
  public void resolve(final LinearImage target) {
    if (target.width() != width || target.height() != height) {
      throw new SolRenderException("Resolving needs an image of %dx%d".formatted(width, height));
    }
    final double scale = 1.0 / Math.max(samples, 1);
    for (int i = 0; i < sums.length; i++) {
      target.data()[i] = (float) (sums[i] * scale);
    }
  }
}
