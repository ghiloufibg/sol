package io.github.ghiloufibg.sol.trace;

/**
 * Share of the light reflected by a perfectly reflecting GGX surface, tabulated by angle and
 * roughness. The rest is lost by the model, which ignores light bouncing between facets. Dividing
 * by this share gives it back: see E. Turquin, "Practical multiple scattering compensation for
 * microfacet models".
 */
final class GgxAlbedo {

  private static final int SIZE = 48;
  private static final int SAMPLES = 32;
  private static final float[] TABLE = compute();

  private GgxAlbedo() {}

  /** Both axes are square roots, because the function varies fastest near zero. */
  private static float[] compute() {
    final float[] table = new float[SIZE * SIZE];
    final BsdfSample sample = new BsdfSample();
    for (int row = 0; row < SIZE; row++) {
      final float root = row / (SIZE - 1f);
      final float alpha = Math.max(root * root, 1e-4f);
      for (int column = 0; column < SIZE; column++) {
        final float rootZ = column / (SIZE - 1f);
        final float z = Math.max(rootZ * rootZ, 1e-4f);
        table[row * SIZE + column] = average(z, alpha, sample);
      }
    }
    return table;
  }

  private static float average(final float z, final float alpha, final BsdfSample sample) {
    final float x = (float) Math.sqrt(1 - z * z);
    double sum = 0;
    for (int i = 0; i < SAMPLES * SAMPLES; i++) {
      final float a = (i % SAMPLES + 0.5f) / SAMPLES;
      final float b = (i / SAMPLES + 0.5f) / SAMPLES;
      Ggx.reflect(x, 0, z, alpha, a, b, sample);
      sum += sample.z > 0 ? Ggx.visibility(sample.z, alpha) : 0;
    }
    return (float) (sum / (SAMPLES * SAMPLES));
  }

  static float get(final float z, final float alpha) {
    final float x = (float) Math.sqrt(Math.min(z, 1f)) * (SIZE - 1);
    final float y = (float) Math.sqrt(Math.min(alpha, 1f)) * (SIZE - 1);
    final int column = Math.min((int) x, SIZE - 2);
    final int row = Math.min((int) y, SIZE - 2);
    final float fx = x - column;
    final float fy = y - row;
    final int o = row * SIZE + column;
    return (TABLE[o] * (1 - fx) + TABLE[o + 1] * fx) * (1 - fy)
        + (TABLE[o + SIZE] * (1 - fx) + TABLE[o + SIZE + 1] * fx) * fy;
  }
}
