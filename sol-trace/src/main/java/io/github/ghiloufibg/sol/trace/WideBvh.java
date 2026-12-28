package io.github.ghiloufibg.sol.trace;

import java.util.Arrays;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

/**
 * A tree whose nodes have up to 8 children, all tested against a ray at once. It is made from a
 * {@link Bvh} by replacing children with grandchildren, largest boxes first.
 *
 * <p>Each node holds 6 groups of 8 values: the minimum x, y and z of its children, then their
 * maximums. Missing children have boxes that no ray enters.
 */
final class WideBvh implements Intersector {

  static final int WIDTH = 8;

  private static final VectorSpecies<Float> SPECIES = FloatVector.SPECIES_256;
  private static final int NODE_FLOATS = 6 * WIDTH;

  private final Triangles triangles;
  private float[] boxes = new float[NODE_FLOATS * 16];
  private int[] children = new int[WIDTH * 16];
  private int nodeCount;

  WideBvh(final Bvh source) {
    this.triangles = source.triangles();
    if (source.nodeCount() > 0) {
      collapse(source, 0);
    }
    this.boxes = Arrays.copyOf(boxes, nodeCount * NODE_FLOATS);
    this.children = Arrays.copyOf(children, nodeCount * WIDTH);
  }

  /**
   * Whether 8 boxes can be tested at once here. Without the hardware for it, vectors would be
   * emulated by objects, much slower than a {@link Bvh}. Both find exactly the same hits.
   */
  static boolean isSupported() {
    return FloatVector.SPECIES_PREFERRED.length() >= WIDTH;
  }

  private int collapse(final Bvh source, final int root) {
    // Places in the binary tree: node × 2 + side.
    final int[] places = new int[WIDTH];
    places[0] = root * 2;
    places[1] = root * 2 + 1;
    int count = 2;
    while (count < WIDTH) {
      int largest = -1;
      for (int i = 0; i < count; i++) {
        if (source.child(places[i]) >= 0
            && (largest < 0 || source.area(places[i]) > source.area(places[largest]))) {
          largest = i;
        }
      }
      if (largest < 0) {
        break;
      }
      final int node = source.child(places[largest]);
      places[largest] = node * 2;
      places[count++] = node * 2 + 1;
    }
    final int result = nodeCount++;
    if (nodeCount * WIDTH > children.length) {
      boxes = Arrays.copyOf(boxes, boxes.length * 2);
      children = Arrays.copyOf(children, children.length * 2);
    }
    final int o = result * NODE_FLOATS;
    Arrays.fill(boxes, o, o + 3 * WIDTH, Float.POSITIVE_INFINITY);
    Arrays.fill(boxes, o + 3 * WIDTH, o + 6 * WIDTH, Float.NEGATIVE_INFINITY);
    for (int i = 0; i < count; i++) {
      for (int bound = 0; bound < 6; bound++) {
        boxes[o + bound * WIDTH + i] = source.bound(places[i], bound);
      }
      final int child = source.child(places[i]);
      // Not in one statement: the recursion may replace the array.
      final int converted = child < 0 ? child : collapse(source, child);
      children[result * WIDTH + i] = converted;
    }
    return result;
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
    final float ix = Bvh.inverse(dx);
    final float iy = Bvh.inverse(dy);
    final float iz = Bvh.inverse(dz);
    final int nearX = ix < 0 ? 3 * WIDTH : 0;
    final int nearY = iy < 0 ? 4 * WIDTH : WIDTH;
    final int nearZ = iz < 0 ? 5 * WIDTH : 2 * WIDTH;
    final int farX = 3 * WIDTH - nearX;
    final int farY = 5 * WIDTH - nearY;
    final int farZ = 7 * WIDTH - nearZ;
    final int[] stack = hit.stack;
    final float[] stackDistance = hit.stackDistance;
    final float[] distances = hit.childDistances;
    int depth = 1;
    stack[0] = 0;
    stackDistance[0] = 0;
    while (depth > 0) {
      depth--;
      if (stackDistance[depth] > hit.distance * Bvh.MARGIN) {
        continue;
      }
      final int node = stack[depth];
      if (node < 0) {
        final int leaf = ~node;
        final int first = leaf >>> BvhBuilder.LEAF_COUNT_BITS;
        final int end = first + (leaf & Bvh.LEAF_COUNT_MASK);
        for (int i = first; i < end; i++) {
          triangles.intersect(i, ox, oy, oz, dx, dy, dz, hit);
        }
        if (anyHit && hit.isFound()) {
          return;
        }
        continue;
      }
      final int o = node * NODE_FLOATS;
      final FloatVector near =
          FloatVector.fromArray(SPECIES, boxes, o + nearX)
              .sub(ox)
              .mul(ix)
              .max(FloatVector.fromArray(SPECIES, boxes, o + nearY).sub(oy).mul(iy))
              .max(FloatVector.fromArray(SPECIES, boxes, o + nearZ).sub(oz).mul(iz))
              .max(0f);
      final FloatVector far =
          FloatVector.fromArray(SPECIES, boxes, o + farX)
              .sub(ox)
              .mul(ix)
              .min(FloatVector.fromArray(SPECIES, boxes, o + farY).sub(oy).mul(iy))
              .min(FloatVector.fromArray(SPECIES, boxes, o + farZ).sub(oz).mul(iz))
              .min(hit.distance)
              .mul(Bvh.MARGIN);
      long entered = near.compare(VectorOperators.LE, far).toLong();
      near.intoArray(distances, 0);
      // Insertion sort, so that the closest child is on top of the stack.
      final int base = depth;
      while (entered != 0) {
        final int i = Long.numberOfTrailingZeros(entered);
        entered &= entered - 1;
        final float distance = distances[i];
        int position = depth++;
        while (position > base && stackDistance[position - 1] < distance) {
          stackDistance[position] = stackDistance[position - 1];
          stack[position] = stack[position - 1];
          position--;
        }
        stackDistance[position] = distance;
        stack[position] = children[node * WIDTH + i];
      }
    }
  }
}
