package io.github.ghiloufibg.sol.raster;

import java.util.Arrays;

/**
 * The triangles of the tile being drawn. The data needed for shading is prepared only for those
 * that are still visible once the whole tile has been rasterized.
 *
 * <p>Attributes are not linear on the screen in perspective: textures would bend. But attributes
 * divided by w are, and so is 1/w. So the pipeline interpolates {@code 1/w} and the barycentric
 * coordinates divided by w, and divides them for each pixel.
 */
final class TriangleSlots {

  /** Plane equations: value at the first pixel of the tile, step in x, step in y. */
  static final int INVERSE_W = 0;

  static final int BARYCENTRIC_1 = 3;
  static final int BARYCENTRIC_2 = 6;

  /** Attributes of the first corner, then differences between the two others and it. */
  static final int BASE = 9;

  static final int DELTA_1 = BASE + Attributes.COUNT;
  static final int DELTA_2 = DELTA_1 + Attributes.COUNT;
  static final int STRIDE = DELTA_2 + Attributes.COUNT;

  private static final int SUBPIXEL_BITS = TriangleBatch.SUBPIXEL_BITS;

  private int count;
  private TriangleBatch[] batches = new TriangleBatch[256];
  private int[] triangles = new int[256];
  private boolean[] ready = new boolean[256];
  private float[] data = new float[0];

  void clear() {
    Arrays.fill(batches, 0, count, null);
    Arrays.fill(ready, 0, count, false);
    count = 0;
  }

  int add(final TriangleBatch batch, final int triangle) {
    if (count == triangles.length) {
      batches = Arrays.copyOf(batches, count * 2);
      triangles = Arrays.copyOf(triangles, count * 2);
      ready = Arrays.copyOf(ready, count * 2);
    }
    batches[count] = batch;
    triangles[count] = triangle;
    return count++;
  }

  SurfaceShader shader(final int slot) {
    return batches[slot].part().shader();
  }

  float[] data() {
    return data;
  }

  void prepare(final RasterScene scene, final int slot, final int tileX, final int tileY) {
    if (ready[slot]) {
      return;
    }
    ready[slot] = true;
    if (data.length < count * STRIDE) {
      data = Arrays.copyOf(data, count * 2 * STRIDE);
    }
    setPlanes(slot, tileX, tileY);
    setAttributes(scene, slot);
  }

  private void setPlanes(final int slot, final int tileX, final int tileY) {
    final int[] s = batches[slot].screen();
    final int first = triangles[slot] * 6;
    final double x1 = s[first + 2] - s[first];
    final double y1 = s[first + 3] - s[first + 1];
    final double x2 = s[first + 4] - s[first];
    final double y2 = s[first + 5] - s[first + 1];
    final double scale = 1 / (x1 * y2 - y1 * x2);
    final double px = (tileX << SUBPIXEL_BITS) + (1 << SUBPIXEL_BITS - 1) - s[first];
    final double py = (tileY << SUBPIXEL_BITS) + (1 << SUBPIXEL_BITS - 1) - s[first + 1];
    // Barycentric coordinates of the second and third corners, linear on the screen.
    final double b1 = (px * y2 - py * x2) * scale;
    final double b1x = y2 * scale;
    final double b1y = -x2 * scale;
    final double b2 = (py * x1 - px * y1) * scale;
    final double b2x = -y1 * scale;
    final double b2y = x1 * scale;

    final float[] inverseW = batches[slot].inverseW();
    final double w0 = inverseW[triangles[slot] * 3];
    final double w1 = inverseW[triangles[slot] * 3 + 1];
    final double w2 = inverseW[triangles[slot] * 3 + 2];
    final int offset = slot * STRIDE;
    setPlane(
        offset + INVERSE_W,
        w0 + b1 * (w1 - w0) + b2 * (w2 - w0),
        b1x * (w1 - w0) + b2x * (w2 - w0),
        b1y * (w1 - w0) + b2y * (w2 - w0));
    setPlane(offset + BARYCENTRIC_1, b1 * w1, b1x * w1, b1y * w1);
    setPlane(offset + BARYCENTRIC_2, b2 * w2, b2x * w2, b2y * w2);
  }

  private void setPlane(
      final int offset, final double origin, final double stepX, final double stepY) {
    data[offset] = (float) origin;
    data[offset + 1] = (float) (stepX * (1 << SUBPIXEL_BITS));
    data[offset + 2] = (float) (stepY * (1 << SUBPIXEL_BITS));
  }

  private void setAttributes(final RasterScene scene, final int slot) {
    final TriangleBatch batch = batches[slot];
    final int offset = slot * STRIDE;
    batch.copyAttributes(scene, triangles[slot], 0, data, offset + BASE);
    batch.copyAttributes(scene, triangles[slot], 1, data, offset + DELTA_1);
    batch.copyAttributes(scene, triangles[slot], 2, data, offset + DELTA_2);
    if (batch.isBackFacing(triangles[slot])) {
      negateNormal(offset + BASE);
      negateNormal(offset + DELTA_1);
      negateNormal(offset + DELTA_2);
    }
    for (int i = 0; i < Attributes.COUNT; i++) {
      data[offset + DELTA_1 + i] -= data[offset + BASE + i];
      data[offset + DELTA_2 + i] -= data[offset + BASE + i];
    }
  }

  private void negateNormal(final int offset) {
    for (int i = 0; i < 3; i++) {
      data[offset + Attributes.NORMAL + i] = -data[offset + Attributes.NORMAL + i];
    }
  }
}
