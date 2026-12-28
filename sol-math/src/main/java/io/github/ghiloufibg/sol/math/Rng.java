package io.github.ghiloufibg.sol.math;

/**
 * A small random number generator (SplitMix64) that can be restarted cheaply for each sample of
 * each pixel, so that results do not depend on which thread computes them. Not thread-safe.
 */
public final class Rng {

  private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;
  private static final float UNIT = 0x1p-24f;

  private long state;

  /** Starts a sequence unrelated to those of other streams and indices. */
  public void seed(final long seed, final long stream, final long index) {
    state = mix(mix(mix(seed + GOLDEN_GAMMA) + stream * GOLDEN_GAMMA) + index * GOLDEN_GAMMA);
  }

  /** Uniform in {@code [0, 1)}. */
  public float nextFloat() {
    state += GOLDEN_GAMMA;
    return (mix(state) >>> 40) * UNIT;
  }

  private static long mix(final long value) {
    final long a = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
    final long b = (a ^ a >>> 27) * 0x94D049BB133111EBL;
    return b ^ b >>> 31;
  }
}
