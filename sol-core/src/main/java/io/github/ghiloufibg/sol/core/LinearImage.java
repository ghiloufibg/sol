package io.github.ghiloufibg.sol.core;

/**
 * A mutable image of linear, unbounded RGB values, stored row by row from the top left corner.
 *
 * <p>{@link #data()} exposes the backing array: rendering passes and file writers work on it
 * directly.
 */
public final class LinearImage {

  private final int width;
  private final int height;
  private final float[] data;

  public LinearImage(final int width, final int height) {
    this(width, height, new float[ImageSize.checked(width, height) * 3]);
  }

  public LinearImage(final int width, final int height, final float[] data) {
    if (data.length != ImageSize.checked(width, height) * 3) {
      throw new SolImageException(
          "Expected %d values for a %dx%d image, got %d"
              .formatted(width * height * 3, width, height, data.length));
    }
    this.width = width;
    this.height = height;
    this.data = data;
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public float[] data() {
    return data;
  }

  public float get(final int x, final int y, final int channel) {
    return data[(y * width + x) * 3 + channel];
  }

  public void set(final int x, final int y, final float r, final float g, final float b) {
    final int offset = (y * width + x) * 3;
    data[offset] = r;
    data[offset + 1] = g;
    data[offset + 2] = b;
  }
}
