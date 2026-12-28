package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Light;
import java.util.Arrays;

/** The scene seen from a directional light: what the light does not see is in shadow. */
final class ShadowMap {

  private static final int TILE = View.TILE;

  /** Softens edges over a square of this many texels, blended smoothly between texels. */
  private static final int FILTER = 3;

  private static final int BLOCK = 4;

  /**
   * A lit surface is stored at the centre of each texel and would shadow itself between them.
   * Moving the tested point along the normal, by a distance growing with the slope, prevents this.
   */
  private static final float NORMAL_OFFSET_TEXELS = 2.5f;

  private static final float DEPTH_BIAS_TEXELS = 0.75f;

  private final int size;
  private final int blocks;
  private final float[] depth;
  private final float[] nearest;
  private final float[] farthest;
  private final float[] matrix;
  private final float texel;
  private final float bias;
  private final Vec3 toLight;

  private ShadowMap(final int size, final Vec3 toLight, final Aabb bounds) {
    this.size = size;
    this.toLight = toLight;
    this.depth = new float[size * size];
    this.blocks = (size + BLOCK - 1) / BLOCK;
    this.nearest = new float[blocks * blocks];
    this.farthest = new float[blocks * blocks];
    final float radius = Math.max(bounds.size().length() / 2 * 1.01f, 1e-4f);
    final Vec3 center = bounds.isEmpty() ? Vec3.ZERO : bounds.center();
    final Mat4 view = Camera.lookAt(center.add(toLight.scale(2 * radius)), center, 1).view();
    final Mat4 projection = Mat4.orthographic(radius, radius, radius, 3 * radius).multiply(view);
    this.matrix = projection.toColumns();
    this.texel = 2 * radius / size;
    // Depth covers a distance of 2 * radius.
    this.bias = DEPTH_BIAS_TEXELS * texel / (2 * radius);
  }

  static ShadowMap render(
      final RasterScene scene,
      final Light.Directional light,
      final int size,
      final RasterKernels kernels,
      final WorkerPool pool) {
    final ShadowMap map = new ShadowMap(size, light.direction().negate(), scene.bounds());
    final View view = new View(Mat4.ofColumns(map.matrix), false, size, size, 0);
    final GeometryPass geometry = new GeometryPass();
    geometry.run(scene, view, pool);
    final TileBuffers[] buffers = new TileBuffers[pool.workers()];
    Arrays.setAll(buffers, _ -> new TileBuffers(kernels));
    pool.forEach(
        view.tileCount(),
        (worker, tile) -> {
          buffers[worker].draw(geometry, view, tile);
          map.copyTile(buffers[worker].depth(), view, tile);
        });
    map.summarize();
    return map;
  }

  private void copyTile(final float[] tileDepth, final View view, final int tile) {
    final int x0 = tile % view.tilesX() * TILE;
    final int y0 = tile / view.tilesX() * TILE;
    final int width = Math.min(TILE, size - x0);
    for (int y = 0; y < Math.min(TILE, size - y0); y++) {
      System.arraycopy(tileDepth, y * TILE, depth, (y0 + y) * size + x0, width);
    }
  }

  /**
   * Finds the depth range of the texels that a filter starting in each block can reach. Most pixels
   * are clearly lit or clearly in shadow, and are settled by a single comparison with this range.
   */
  private void summarize() {
    for (int by = 0; by < blocks; by++) {
      for (int bx = 0; bx < blocks; bx++) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (int y = by * BLOCK; y < Math.min((by + 1) * BLOCK + FILTER, size); y++) {
          for (int x = bx * BLOCK; x < Math.min((bx + 1) * BLOCK + FILTER, size); x++) {
            min = Math.min(min, depth[y * size + x]);
            max = Math.max(max, depth[y * size + x]);
          }
        }
        farthest[by * blocks + bx] = min;
        nearest[by * blocks + bx] = max;
      }
    }
  }

  /** Computes the visible share of the light for each pixel of a batch. */
  void apply(final PixelBatch p, final RasterKernels kernels) {
    kernels.projectToShadowMap(p, this);
    for (int i = 0; i < p.count; i++) {
      p.visibility[i] = p.facing[i] <= 0 ? 0 : filter(p.shadowX[i], p.shadowY[i], p.shadowZ[i]);
    }
  }

  int size() {
    return size;
  }

  Vec3 toLight() {
    return toLight;
  }

  /** Column-major transform from the world to the clip space of the light. */
  float[] matrix() {
    return matrix;
  }

  /** Distance to move the tested point along its normal, when the light grazes the surface. */
  float normalOffset() {
    return NORMAL_OFFSET_TEXELS * texel;
  }

  float bias() {
    return bias;
  }

  /** Percentage-closer filtering: averages the results of depth tests, not depths. */
  private float filter(final float x, final float y, final float receiver) {
    final float left = x - FILTER * 0.5f;
    final float top = y - FILTER * 0.5f;
    final int x0 = (int) Math.floor(left);
    final int y0 = (int) Math.floor(top);
    if (x0 < 0 || y0 < 0 || x0 + FILTER >= size || y0 + FILTER >= size) {
      return 1;
    }
    final int block = y0 / BLOCK * blocks + x0 / BLOCK;
    if (receiver >= nearest[block]) {
      return 1;
    }
    if (receiver < farthest[block]) {
      return 0;
    }
    final float fx = left - x0;
    final float fy = top - y0;
    float lit = 0;
    for (int row = 0; row <= FILTER; row++) {
      final int offset = (y0 + row) * size + x0;
      float rowLit = 0;
      for (int column = 0; column <= FILTER; column++) {
        if (receiver >= depth[offset + column]) {
          rowLit += weight(column, fx);
        }
      }
      lit += rowLit * weight(row, fy);
    }
    return lit * (1f / (FILTER * FILTER));
  }

  /** Share of a texel covered by a window of FILTER texels starting at a fractional position. */
  private static float weight(final int index, final float fraction) {
    return index == 0 ? 1 - fraction : index == FILTER ? fraction : 1;
  }
}
