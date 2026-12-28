package io.github.ghiloufibg.sol.raster;

/**
 * Pixels of a single material waiting to be shaded, with one array per value so that several pixels
 * can be processed per instruction. The arrays are longer than {@link #CAPACITY}: kernels always
 * write whole vectors and may overrun the last pixel.
 */
final class PixelBatch {

  static final int CAPACITY = 512;
  private static final int LENGTH = CAPACITY + 64;

  final int[] target = new int[LENGTH];

  final float[] px = new float[LENGTH];
  final float[] py = new float[LENGTH];
  final float[] pz = new float[LENGTH];
  final float[] nx = new float[LENGTH];
  final float[] ny = new float[LENGTH];
  final float[] nz = new float[LENGTH];

  /** Normals of the surface itself, before the normal map bends them. */
  final float[] gx = new float[LENGTH];

  final float[] gy = new float[LENGTH];
  final float[] gz = new float[LENGTH];

  final float[] u = new float[LENGTH];
  final float[] v = new float[LENGTH];
  final float[] tx = new float[LENGTH];
  final float[] ty = new float[LENGTH];
  final float[] tz = new float[LENGTH];
  final float[] ts = new float[LENGTH];

  /** Base-2 logarithm of the texels per pixel, for a texture of one texel. */
  final float[] lod = new float[LENGTH];

  /** Raw content of the normal map. */
  final float[] mx = new float[LENGTH];

  final float[] my = new float[LENGTH];
  final float[] mz = new float[LENGTH];

  final float[] albedoR = new float[LENGTH];
  final float[] albedoG = new float[LENGTH];
  final float[] albedoB = new float[LENGTH];
  final float[] visibility = new float[LENGTH];
  final float[] r = new float[LENGTH];
  final float[] g = new float[LENGTH];
  final float[] b = new float[LENGTH];

  int count;
  SurfaceShader shader;
}
