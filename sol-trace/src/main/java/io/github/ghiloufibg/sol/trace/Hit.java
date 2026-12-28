package io.github.ghiloufibg.sol.trace;

/**
 * The closest intersection found so far along a ray, and the memory needed to search for it. Each
 * thread reuses its own.
 */
final class Hit {

  static final int NONE = -1;

  /** Up to 7 children wait at each level of the deepest tree. */
  private static final int STACK_SIZE = 7 * 96;

  final int[] stack = new int[STACK_SIZE];
  final float[] stackDistance = new float[STACK_SIZE];

  final float[] childDistances = new float[WideBvh.WIDTH];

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
