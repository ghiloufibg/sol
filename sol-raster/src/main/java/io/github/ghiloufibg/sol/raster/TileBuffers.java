package io.github.ghiloufibg.sol.raster;

import java.util.Arrays;

/** Depth buffer and visible triangle of each pixel of a tile, reused from tile to tile. */
final class TileBuffers {

  static final int EMPTY = -1;
  private static final int PIXELS = View.TILE * View.TILE;

  private final float[] depth = new float[PIXELS];
  private final int[] slots = new int[PIXELS];
  private final TriangleSlots triangles = new TriangleSlots();
  private final TriangleRasterizer rasterizer;

  TileBuffers(final RasterKernels kernels) {
    this.rasterizer = new TriangleRasterizer(kernels);
  }

  void draw(final GeometryPass geometry, final View view, final int tile) {
    Arrays.fill(depth, view.emptyDepth());
    Arrays.fill(slots, EMPTY);
    triangles.clear();
    final int tileX = tile % view.tilesX() * View.TILE;
    final int tileY = tile / view.tilesX() * View.TILE;
    for (int i = 0; i < geometry.batchCount(); i++) {
      final TriangleBatch batch = geometry.batch(i);
      for (int entry = batch.firstEntry(tile); entry >= 0; entry = batch.nextEntry(entry)) {
        final int triangle = batch.triangleOf(entry);
        rasterizer.draw(
            batch, triangle, tileX, tileY, triangles.add(batch, triangle), depth, slots);
      }
    }
  }

  float[] depth() {
    return depth;
  }

  int[] slots() {
    return slots;
  }

  TriangleSlots triangles() {
    return triangles;
  }
}
