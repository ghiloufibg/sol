package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolImageException;

/** Measures how much two images differ. */
public final class ImageComparison {

  private ImageComparison() {}

  public static int differentPixels(final PackedImage actual, final PackedImage expected) {
    requireSameSize(actual.width(), actual.height(), expected.width(), expected.height());
    int count = 0;
    for (int i = 0; i < actual.pixels().length; i++) {
      if (rgb(actual.pixels()[i]) != rgb(expected.pixels()[i])) {
        count++;
      }
    }
    return count;
  }

  /** The expected image darkened to grey, with every differing pixel in bright red. */
  public static PackedImage difference(final PackedImage actual, final PackedImage expected) {
    requireSameSize(actual.width(), actual.height(), expected.width(), expected.height());
    final PackedImage result = new PackedImage(actual.width(), actual.height());
    for (int i = 0; i < actual.pixels().length; i++) {
      final int e = rgb(expected.pixels()[i]);
      final int grey = ((e >> 16 & 0xFF) + (e >> 8 & 0xFF) + (e & 0xFF)) / 9;
      result.pixels()[i] = rgb(actual.pixels()[i]) == e ? 0xFF000000 | grey * 0x010101 : 0xFFFF0000;
    }
    return result;
  }

  /** Root mean square error over all components, in linear light. */
  public static double rmse(final LinearImage actual, final LinearImage expected) {
    requireSameSize(actual.width(), actual.height(), expected.width(), expected.height());
    double sum = 0;
    for (int i = 0; i < actual.data().length; i++) {
      final double d = (double) actual.data()[i] - expected.data()[i];
      sum += d * d;
    }
    return Math.sqrt(sum / actual.data().length);
  }

  /** Largest absolute difference of any component; NaN if any component is NaN. */
  public static double maxError(final LinearImage actual, final LinearImage expected) {
    requireSameSize(actual.width(), actual.height(), expected.width(), expected.height());
    double max = 0;
    for (int i = 0; i < actual.data().length; i++) {
      max = Math.max(max, Math.abs((double) actual.data()[i] - expected.data()[i]));
    }
    return max;
  }

  private static int rgb(final int argb) {
    return argb & 0xFFFFFF;
  }

  private static void requireSameSize(final int w, final int h, final int ew, final int eh) {
    if (w != ew || h != eh) {
      throw new SolImageException(
          "Image sizes differ: got %dx%d, expected %dx%d".formatted(w, h, ew, eh));
    }
  }
}
