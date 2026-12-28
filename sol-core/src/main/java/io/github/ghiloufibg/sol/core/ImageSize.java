package io.github.ghiloufibg.sol.core;

final class ImageSize {

  private static final int MAX_PIXELS = 1 << 28;

  private ImageSize() {}

  static int checked(final int width, final int height) {
    if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
      throw new SolImageException("Invalid image size: %dx%d".formatted(width, height));
    }
    return width * height;
  }
}
