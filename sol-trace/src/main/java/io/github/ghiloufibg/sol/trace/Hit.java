package io.github.ghiloufibg.sol.trace;

/**
 * The closest intersection found so far along a ray, and the memory needed to search for it. Each
 * thread reuses its own.
 */
final class Hit {

  static final int NONE = -1;

  /** Deeper than any tree, see {@link BvhBuilder#MEDIAN_SPLIT_DEPTH}. */
  private static final int STACK_SIZE = 96;

  final int[] stack = new int[STACK_SIZE];
  final float[] stackDistance = new float[STACK_SIZE];

  float distance;
  int triangle;

  /** Weights of the second and third vertices. */
  float u;

  float v;

  void reset(final float limit) {
    distance = limit;
    triangle = NONE;
  }

  boolean isFound() {
    return triangle != NONE;
  }
}
