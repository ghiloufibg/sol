package io.github.ghiloufibg.sol.trace;

/**
 * A bounding volume hierarchy in flat arrays. Each node holds the boxes of its two children: 3
 * minimums then 3 maximums for each. A negative child is a leaf, see {@link BvhBuilder}.
 */
final class Bvh implements Intersector {

  /** Avoids 0 × ∞ in the box test, without ever excluding a box that the ray touches. */
  private static final float SMALLEST_DIRECTION = 1e-20f;

  /** Larger than the rounding errors of the box test, so that it never misses. */
  static final float MARGIN = 1 + 1e-6f;

  static final int LEAF_COUNT_MASK = (1 << BvhBuilder.LEAF_COUNT_BITS) - 1;

  private final Triangles triangles;
  private final float[] boxes;
  private final int[] children;

  Bvh(final Triangles triangles, final float[] boxes, final int[] children) {
    this.triangles = triangles;
    this.boxes = boxes;
    this.children = children;
  }

  int nodeCount() {
    return children.length / 2;
  }

  Triangles triangles() {
    return triangles;
  }

  /** The child at a place of the tree, given by node × 2 + side. */
  int child(final int place) {
    return children[place];
  }

  /** One of the 6 bounds of a child: minimums, then maximums. */
  float bound(final int place, final int index) {
    return boxes[place * 6 + index];
  }

  float area(final int place) {
    final float x = bound(place, 3) - bound(place, 0);
    final float y = bound(place, 4) - bound(place, 1);
    final float z = bound(place, 5) - bound(place, 2);
    return x * y + y * z + z * x;
  }

  @Override
  public boolean findClosest(
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final float limit,
      final Hit hit) {
    hit.reset(limit);
    traverse(ox, oy, oz, dx, dy, dz, hit, false);
    return hit.isFound();
  }

  @Override
  public boolean isBlocked(
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final float limit,
      final Hit scratch) {
    scratch.reset(Math.nextDown(limit));
    traverse(ox, oy, oz, dx, dy, dz, scratch, true);
    return scratch.isFound();
  }

  private void traverse(
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final Hit hit,
      final boolean anyHit) {
    if (children.length == 0) {
      return;
    }
    final float ix = inverse(dx);
    final float iy = inverse(dy);
    final float iz = inverse(dz);
    final int[] stack = hit.stack;
    final float[] stackDistance = hit.stackDistance;
    int depth = 0;
    int node = 0;
    while (true) {
      if (node < 0) {
        final int leaf = ~node;
        final int first = leaf >>> BvhBuilder.LEAF_COUNT_BITS;
        final int end = first + (leaf & LEAF_COUNT_MASK);
        for (int i = first; i < end; i++) {
          triangles.intersect(i, ox, oy, oz, dx, dy, dz, hit);
        }
        if (anyHit && hit.isFound()) {
          return;
        }
      } else {
        final int o = node * BvhBuilder.NODE_FLOATS;
        final float limit = hit.distance * MARGIN;
        final float first = enter(o, ox, oy, oz, ix, iy, iz, limit);
        final float second = enter(o + 6, ox, oy, oz, ix, iy, iz, limit);
        final boolean firstCloser = first <= second;
        final float near = firstCloser ? first : second;
        final float far = firstCloser ? second : first;
        if (near != Float.POSITIVE_INFINITY) {
          if (far != Float.POSITIVE_INFINITY) {
            stack[depth] = children[node * 2 + (firstCloser ? 1 : 0)];
            stackDistance[depth++] = far;
          }
          node = children[node * 2 + (firstCloser ? 0 : 1)];
          continue;
        }
      }
      do {
        if (depth == 0) {
          return;
        }
        depth--;
      } while (stackDistance[depth] > hit.distance * MARGIN);
      node = stack[depth];
    }
  }

  static float inverse(final float direction) {
    return 1
        / (Math.abs(direction) < SMALLEST_DIRECTION
            ? Math.copySign(SMALLEST_DIRECTION, direction)
            : direction);
  }

  /** Distance at which the ray enters a box, or infinity when it misses it. */
  private float enter(
      final int o,
      final float ox,
      final float oy,
      final float oz,
      final float ix,
      final float iy,
      final float iz,
      final float limit) {
    final float x0 = (boxes[o] - ox) * ix;
    final float y0 = (boxes[o + 1] - oy) * iy;
    final float z0 = (boxes[o + 2] - oz) * iz;
    final float x1 = (boxes[o + 3] - ox) * ix;
    final float y1 = (boxes[o + 4] - oy) * iy;
    final float z1 = (boxes[o + 5] - oz) * iz;
    final float near =
        Math.max(Math.max(Math.min(x0, x1), Math.min(y0, y1)), Math.max(Math.min(z0, z1), 0));
    final float far =
        Math.min(Math.min(Math.max(x0, x1), Math.max(y0, y1)), Math.max(z0, z1)) * MARGIN;
    return near <= far && near <= limit ? near : Float.POSITIVE_INFINITY;
  }
}
