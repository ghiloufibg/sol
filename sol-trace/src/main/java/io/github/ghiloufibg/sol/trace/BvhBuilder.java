package io.github.ghiloufibg.sol.trace;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Builds a binary tree of bounding boxes from the top. Each split is the one with the lowest
 * expected cost among planes between {@value #BINS} bins, where the chance that a ray enters a box
 * is proportional to its surface area.
 */
final class BvhBuilder {

  /** Below this depth, splits put half of the triangles on each side, which bounds the depth. */
  static final int MEDIAN_SPLIT_DEPTH = 64;

  static final int NODE_FLOATS = 12;
  static final int LEAF_COUNT_BITS = 3;

  private static final int BINS = 16;
  private static final int MAX_LEAF_SIZE = 4;

  /** Cost of visiting a node, relative to intersecting a triangle. */
  private static final float NODE_COST = 1;

  private final float[] triangleBoxes;
  private final int[] order;
  private float[] boxes;
  private int[] children;
  private int nodeCount;

  private final float[] binBoxes = new float[BINS * 6];
  private final int[] binCounts = new int[BINS];
  private final float[] rightAreas = new float[BINS];
  private final float[] centroids = new float[6];
  private final float[] sweep = new float[6];

  private BvhBuilder(final Triangles triangles) {
    this.order =
        IntStream.range(0, triangles.count()).filter(i -> !triangles.isDegenerate(i)).toArray();
    this.triangleBoxes = new float[triangles.count() * 6];
    for (final int t : order) {
      clear(triangleBoxes, t * 6);
      for (int axis = 0; axis < 3; axis++) {
        for (int vertex = 0; vertex < 3; vertex++) {
          final int o = t * 6 + axis;
          triangleBoxes[o] =
              Math.min(triangleBoxes[o], triangles.coordinate(t, vertex, axis, false));
          triangleBoxes[o + 3] =
              Math.max(triangleBoxes[o + 3], triangles.coordinate(t, vertex, axis, true));
        }
      }
    }
    final int capacity = Math.max(order.length, 1);
    this.boxes = new float[capacity * NODE_FLOATS];
    this.children = new int[capacity * 2];
  }

  static Bvh build(final Triangles triangles) {
    final BvhBuilder builder = new BvhBuilder(triangles);
    builder.buildRoot();
    return new Bvh(
        triangles.reordered(builder.order),
        Arrays.copyOf(builder.boxes, builder.nodeCount * NODE_FLOATS),
        Arrays.copyOf(builder.children, builder.nodeCount * 2));
  }

  private void buildRoot() {
    if (order.length == 0) {
      return;
    }
    final int root = build(0, order.length, 0);
    if (root < 0) {
      // A single leaf still needs a node above it: its other child is an empty box.
      nodeCount = 1;
      children[0] = root;
      children[1] = root;
      boundsOf(0, order.length, boxes, 0);
      clear(boxes, 6);
    }
  }

  /** Returns the index of a node, or a negative number describing a leaf. */
  private int build(final int start, final int end, final int depth) {
    final int count = end - start;
    if (count == 1) {
      return leaf(start, count);
    }
    final int middle = split(start, end, depth);
    if (middle == start) {
      return leaf(start, count);
    }
    final int node = nodeCount++;
    boundsOf(start, middle, boxes, node * NODE_FLOATS);
    boundsOf(middle, end, boxes, node * NODE_FLOATS + 6);
    children[node * 2] = build(start, middle, depth + 1);
    children[node * 2 + 1] = build(middle, end, depth + 1);
    return node;
  }

  private static int leaf(final int start, final int count) {
    return ~(start << LEAF_COUNT_BITS | count);
  }

  private void boundsOf(final int start, final int end, final float[] target, final int offset) {
    clear(target, offset);
    for (int i = start; i < end; i++) {
      grow(target, offset, triangleBoxes, order[i] * 6);
    }
  }

  /** Orders the triangles around the best split; returns {@code start} when a leaf is cheaper. */
  private int split(final int start, final int end, final int depth) {
    final int count = end - start;
    clear(centroids, 0);
    for (int i = start; i < end; i++) {
      for (int axis = 0; axis < 3; axis++) {
        final float c = centroid(order[i], axis);
        centroids[axis] = Math.min(centroids[axis], c);
        centroids[axis + 3] = Math.max(centroids[axis + 3], c);
      }
    }
    boundsOf(start, end, sweep, 0);
    final float area = area(sweep, 0);
    float bestCost = count <= MAX_LEAF_SIZE ? count * area : Float.POSITIVE_INFINITY;
    int bestAxis = -1;
    int bestBin = 0;
    if (depth < MEDIAN_SPLIT_DEPTH) {
      for (int axis = 0; axis < 3; axis++) {
        if (!(centroids[axis + 3] > centroids[axis])) {
          continue;
        }
        fillBins(start, end, axis);
        final int bin = cheapestBin();
        final float cost = NODE_COST * area + rightAreas[0];
        if (cost < bestCost) {
          bestCost = cost;
          bestAxis = axis;
          bestBin = bin;
        }
      }
    }
    if (bestAxis >= 0) {
      return partition(start, end, bestAxis, bestBin);
    }
    // Neither the depth limit nor coincident centroids leave a useful plane.
    return count <= MAX_LEAF_SIZE ? start : start + count / 2;
  }

  private void fillBins(final int start, final int end, final int axis) {
    Arrays.fill(binCounts, 0);
    for (int bin = 0; bin < BINS; bin++) {
      clear(binBoxes, bin * 6);
    }
    for (int i = start; i < end; i++) {
      final int bin = binOf(order[i], axis);
      binCounts[bin]++;
      grow(binBoxes, bin * 6, triangleBoxes, order[i] * 6);
    }
  }

  /**
   * Finds the last bin on the left side of the cheapest plane, and leaves its cost, without the
   * cost of the node, in {@code rightAreas[0]}.
   */
  private int cheapestBin() {
    clear(sweep, 0);
    int count = 0;
    for (int bin = BINS - 1; bin > 0; bin--) {
      grow(sweep, 0, binBoxes, bin * 6);
      count += binCounts[bin];
      rightAreas[bin] = count == 0 ? Float.POSITIVE_INFINITY : count * area(sweep, 0);
    }
    clear(sweep, 0);
    count = 0;
    float best = Float.POSITIVE_INFINITY;
    int bestBin = 0;
    for (int bin = 0; bin < BINS - 1; bin++) {
      grow(sweep, 0, binBoxes, bin * 6);
      count += binCounts[bin];
      final float cost =
          count == 0 ? Float.POSITIVE_INFINITY : count * area(sweep, 0) + rightAreas[bin + 1];
      if (cost < best) {
        best = cost;
        bestBin = bin;
      }
    }
    rightAreas[0] = best;
    return bestBin;
  }

  private int partition(final int start, final int end, final int axis, final int lastLeftBin) {
    int left = start;
    int right = end - 1;
    while (left <= right) {
      if (binOf(order[left], axis) <= lastLeftBin) {
        left++;
      } else {
        final int swapped = order[left];
        order[left] = order[right];
        order[right--] = swapped;
      }
    }
    return left;
  }

  private int binOf(final int triangle, final int axis) {
    final float min = centroids[axis];
    final float share = (centroid(triangle, axis) - min) / (centroids[axis + 3] - min);
    return Math.min((int) (share * BINS), BINS - 1);
  }

  private float centroid(final int triangle, final int axis) {
    return triangleBoxes[triangle * 6 + axis] * 0.5f
        + triangleBoxes[triangle * 6 + axis + 3] * 0.5f;
  }

  private static void clear(final float[] box, final int offset) {
    Arrays.fill(box, offset, offset + 3, Float.POSITIVE_INFINITY);
    Arrays.fill(box, offset + 3, offset + 6, Float.NEGATIVE_INFINITY);
  }

  private static void grow(
      final float[] box, final int offset, final float[] other, final int otherOffset) {
    for (int axis = 0; axis < 3; axis++) {
      box[offset + axis] = Math.min(box[offset + axis], other[otherOffset + axis]);
      box[offset + axis + 3] = Math.max(box[offset + axis + 3], other[otherOffset + axis + 3]);
    }
  }

  /** Half of the surface area; 0 for an empty box. */
  private static float area(final float[] box, final int o) {
    final float x = box[o + 3] - box[o];
    final float y = box[o + 4] - box[o + 1];
    final float z = box[o + 5] - box[o + 2];
    return x < 0 ? 0 : x * y + y * z + z * x;
  }
}
