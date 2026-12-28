package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.SolRenderException;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;

/**
 * Where triangles are projected to.
 *
 * <p>Depth values grow towards the viewer and are linear on the screen. In a perspective view they
 * are {@code 1/w}, which keeps floating-point precision far from the camera.
 *
 * @param emptyDepth depth behind everything that is drawn
 */
record View(Mat4 matrix, boolean perspective, int width, int height, float emptyDepth) {

  static final int TILE = 64;

  /** Largest image side for which fixed-point coordinates cannot overflow. */
  static final int MAX_SIZE = 8192;

  View {
    if (width > MAX_SIZE || height > MAX_SIZE) {
      throw new SolRenderException(
          "The rasterizer draws at most %d pixels per side, got %dx%d"
              .formatted(MAX_SIZE, width, height));
    }
  }

  int tilesX() {
    return (width + TILE - 1) / TILE;
  }

  int tilesY() {
    return (height + TILE - 1) / TILE;
  }

  int tileCount() {
    return tilesX() * tilesY();
  }

  /**
   * True when a box is entirely outside one plane of the view volume. Boxes near a corner may be
   * kept although they are invisible.
   */
  boolean excludes(final Aabb box) {
    if (box.isEmpty()) {
      return true;
    }
    final float[] m = matrix.toColumns();
    int outsideAll = 0x3F;
    for (int corner = 0; corner < 8 && outsideAll != 0; corner++) {
      final Vec3 p =
          new Vec3(
              (corner & 1) == 0 ? box.min().x() : box.max().x(),
              (corner & 2) == 0 ? box.min().y() : box.max().y(),
              (corner & 4) == 0 ? box.min().z() : box.max().z());
      final Vec3 clip = matrix.transformPoint(p);
      final float w = m[3] * p.x() + m[7] * p.y() + m[11] * p.z() + m[15];
      outsideAll &= outcode(clip.x(), clip.y(), clip.z(), w);
    }
    return outsideAll != 0;
  }

  /** One bit for each plane of {@code -w <= x, y, z <= w} that the point is outside of. */
  static int outcode(final float x, final float y, final float z, final float w) {
    return (x < -w ? 1 : 0)
        | (x > w ? 2 : 0)
        | (y < -w ? 4 : 0)
        | (y > w ? 8 : 0)
        | (z < -w ? 16 : 0)
        | (z > w ? 32 : 0);
  }
}
