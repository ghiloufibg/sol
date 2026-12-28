package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Vec3;

/**
 * The inner loops of the pipeline. All implementations perform the same operations in the same
 * order, and so give exactly the same results.
 */
interface RasterKernels {

  void fill(TriangleRasterizer triangle, int slot, float[] depth, int[] slots);

  /**
   * Computes the attributes of consecutive pixels of a row and appends them to a batch.
   *
   * @param slots plane equations and attributes laid out by {@link TriangleSlots}
   * @param x first pixel, relative to the tile
   * @param y row, relative to the tile
   */
  void interpolate(PixelBatch batch, int length, float[] slots, int slot, int x, int y);

  /** Makes the normals unit vectors, after bending them with the normal map if asked to. */
  void prepareNormals(PixelBatch batch, boolean mapped);

  /**
   * Finds the texel and the depth to test in a shadow map, and the cosine between surface and
   * light.
   */
  void projectToShadowMap(PixelBatch batch, ShadowMap map);

  /**
   * Adds the light coming from one direction.
   *
   * @param toLight unit vector towards the light
   */
  void addDirectional(PixelBatch batch, Vec3 eye, Vec3 toLight, Vec3 irradiance);

  void addPoint(PixelBatch batch, Vec3 eye, Vec3 position, Vec3 intensity);
}
