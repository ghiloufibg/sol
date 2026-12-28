package io.github.ghiloufibg.sol.raster;

/**
 * Finds the pixels of one tile that a triangle covers and where it is the nearest surface so far.
 *
 * <p>A pixel is covered when its centre is on the inner side of the three edges. The edge function
 * {@code E(p) = (b - a) × (p - a)} is positive on that side, and changes by a constant from one
 * pixel to the next.
 */
final class TriangleRasterizer {

  private static final int TILE = View.TILE;
  private static final int SUBPIXEL_BITS = TriangleBatch.SUBPIXEL_BITS;
  private static final int HALF_PIXEL = 1 << SUBPIXEL_BITS - 1;

  /** Value of each edge function at the first pixel of the tile, and its steps in x and y. */
  private final int[] edge = new int[3];

  private final int[] stepX = new int[3];
  private final int[] stepY = new int[3];

  private float depthOrigin;
  private float depthStepX;
  private float depthStepY;
  private int minX;
  private int minY;
  private int maxX;
  private int maxY;

  private final RasterKernels kernels;

  TriangleRasterizer(final RasterKernels kernels) {
    this.kernels = kernels;
  }

  /**
   * @param tileX first pixel column of the tile
   * @param tileY first pixel row of the tile
   * @param slot written for each visible pixel
   */
  void draw(
      final TriangleBatch batch,
      final int triangle,
      final int tileX,
      final int tileY,
      final int slot,
      final float[] depth,
      final int[] slots) {
    final int[] screen = batch.screen();
    final int first = triangle * 6;
    if (limitToTile(screen, first, tileX, tileY)
        && setEdge(0, screen, first, first + 2, tileX, tileY)
        && setEdge(1, screen, first + 2, first + 4, tileX, tileY)
        && setEdge(2, screen, first + 4, first, tileX, tileY)) {
      setDepth(screen, first, batch.depths(), triangle * 3, tileX, tileY);
      kernels.fill(this, slot, depth, slots);
    }
  }

  private boolean limitToTile(final int[] s, final int first, final int tileX, final int tileY) {
    final int left = Math.min(s[first], Math.min(s[first + 2], s[first + 4]));
    final int right = Math.max(s[first], Math.max(s[first + 2], s[first + 4]));
    final int top = Math.min(s[first + 1], Math.min(s[first + 3], s[first + 5]));
    final int bottom = Math.max(s[first + 1], Math.max(s[first + 3], s[first + 5]));
    minX = Math.max((left + HALF_PIXEL - 1 >> SUBPIXEL_BITS) - tileX, 0);
    maxX = Math.min((right - HALF_PIXEL >> SUBPIXEL_BITS) - tileX, TILE - 1);
    minY = Math.max((top + HALF_PIXEL - 1 >> SUBPIXEL_BITS) - tileY, 0);
    maxY = Math.min((bottom - HALF_PIXEL >> SUBPIXEL_BITS) - tileY, TILE - 1);
    return minX <= maxX && minY <= maxY;
  }

  /**
   * Prepares the edge from corner a to corner b; false when the whole tile is outside of it.
   *
   * <p>Top-left rule: a pixel centre exactly on an edge belongs to the triangle only if that edge
   * is a top or a left one. Of two triangles sharing an edge, exactly one sees it as such, so the
   * pixel is drawn once. In exact integer arithmetic, excluding the other edges amounts to
   * subtracting 1.
   *
   * <p>Only the sign of the function matters and pixel steps are multiples of 256, so the 8 lowest
   * bits can be dropped (rounding down) without changing any result. This makes values within a
   * tile fit in 32 bits.
   */
  private boolean setEdge(
      final int index,
      final int[] screen,
      final int a,
      final int b,
      final int tileX,
      final int tileY) {
    final int dx = screen[b] - screen[a];
    final int dy = screen[b + 1] - screen[a + 1];
    final boolean topOrLeft = dy < 0 || dy == 0 && dx > 0;
    final long px = ((long) tileX << SUBPIXEL_BITS) + HALF_PIXEL - screen[a];
    final long py = ((long) tileY << SUBPIXEL_BITS) + HALF_PIXEL - screen[a + 1];
    final long origin = dx * py - dy * px - (topOrLeft ? 0 : 1) >> SUBPIXEL_BITS;
    final long acrossX = (long) -dy * (TILE - 1);
    final long acrossY = (long) dx * (TILE - 1);
    if (origin + Math.max(acrossX, 0) + Math.max(acrossY, 0) < 0) {
      return false;
    }
    final boolean everywhereInside = origin + Math.min(acrossX, 0) + Math.min(acrossY, 0) >= 0;
    edge[index] = everywhereInside ? 0 : (int) origin;
    stepX[index] = everywhereInside ? 0 : -dy;
    stepY[index] = everywhereInside ? 0 : dx;
    return true;
  }

  private void setDepth(
      final int[] s,
      final int first,
      final float[] depths,
      final int corner,
      final int tileX,
      final int tileY) {
    final double x1 = s[first + 2] - s[first];
    final double y1 = s[first + 3] - s[first + 1];
    final double x2 = s[first + 4] - s[first];
    final double y2 = s[first + 5] - s[first + 1];
    final double d1 = (double) depths[corner + 1] - depths[corner];
    final double d2 = (double) depths[corner + 2] - depths[corner];
    final double inverseArea = 1 / (x1 * y2 - y1 * x2);
    final double perX = (d1 * y2 - d2 * y1) * inverseArea;
    final double perY = (d2 * x1 - d1 * x2) * inverseArea;
    final double px = (tileX << SUBPIXEL_BITS) + HALF_PIXEL - s[first];
    final double py = (tileY << SUBPIXEL_BITS) + HALF_PIXEL - s[first + 1];
    depthOrigin = (float) (depths[corner] + perX * px + perY * py);
    depthStepX = (float) (perX * (1 << SUBPIXEL_BITS));
    depthStepY = (float) (perY * (1 << SUBPIXEL_BITS));
  }

  /** Tests the pixels one by one. A tie in depth keeps the triangle drawn first. */
  void fillScalar(final int slot, final float[] depth, final int[] slots) {
    for (int y = minY; y <= maxY; y++) {
      final int e0 = rowEdge(0, y);
      final int e1 = rowEdge(1, y);
      final int e2 = rowEdge(2, y);
      final float rowDepth = rowDepth(y);
      for (int x = minX; x <= maxX; x++) {
        // The sign bit of the union is set when any of the values is negative.
        if (((e0 + stepX[0] * x) | (e1 + stepX[1] * x) | (e2 + stepX[2] * x)) >= 0) {
          final int pixel = y * TILE + x;
          final float d = rowDepth + depthStepX * x;
          if (d > depth[pixel]) {
            depth[pixel] = d;
            slots[pixel] = slot;
          }
        }
      }
    }
  }

  int rowEdge(final int index, final int y) {
    return edge[index] + stepY[index] * y;
  }

  float rowDepth(final int y) {
    return depthOrigin + depthStepY * y;
  }

  int stepX(final int index) {
    return stepX[index];
  }

  float depthStepX() {
    return depthStepX;
  }

  int minX() {
    return minX;
  }

  int minY() {
    return minY;
  }

  int maxX() {
    return maxX;
  }

  int maxY() {
    return maxY;
  }
}
