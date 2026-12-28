package io.github.ghiloufibg.sol.core;

/**
 * A mutable image of sRGB pixels packed as {@code 0xAARRGGBB}, stored row by row from the top left
 * corner. {@link #pixels()} exposes the backing array.
 */
public final class PackedImage {

  private final int width;
  private final int height;
  private final int[] pixels;

  public PackedImage(final int width, final int height) {
    this(width, height, new int[ImageSize.checked(width, height)]);
  }

  public PackedImage(final int width, final int height, final int[] pixels) {
    if (pixels.length != ImageSize.checked(width, height)) {
      throw new SolImageException(
          "Expected %d pixels for a %dx%d image, got %d"
              .formatted(width * height, width, height, pixels.length));
    }
    this.width = width;
    this.height = height;
    this.pixels = pixels;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public int[] pixels() {
    return pixels;
  }

  public int get(final int x, final int y) {
    return pixels[y * width + x];
  }

  public void set(final int x, final int y, final int argb) {
    pixels[y * width + x] = argb;
  }
}
