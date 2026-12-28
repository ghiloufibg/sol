package io.github.ghiloufibg.sol.trace;

import java.util.Arrays;

/** Triangles in world space, stored for intersection: a vertex and the two edges leaving it. */
final class Triangles {

  private static final int STRIDE = 9;

  private final float[] data;
  private final int[] ids;

  private Triangles(final float[] data, final int[] ids) {
    this.data = data;
    this.ids = ids;
  }

  /** Triangles without area or with non-finite vertices are kept, but nothing ever hits them. */
  static Triangles of(final float[] positions, final int[] indices) {
    final int count = indices.length / 3;
    final float[] data = new float[count * STRIDE];
    final int[] ids = new int[count];
    for (int t = 0; t < count; t++) {
      ids[t] = t;
      final int o = t * STRIDE;
      for (int axis = 0; axis < 3; axis++) {
        final float origin = positions[indices[t * 3] * 3 + axis];
        data[o + axis] = origin;
        data[o + 3 + axis] = positions[indices[t * 3 + 1] * 3 + axis] - origin;
        data[o + 6 + axis] = positions[indices[t * 3 + 2] * 3 + axis] - origin;
      }
      if (!hasArea(data, o)) {
        Arrays.fill(data, o, o + STRIDE, 0);
      }
    }
    return new Triangles(data, ids);
  }

  private static boolean hasArea(final float[] d, final int o) {
    final double x = (double) d[o + 4] * d[o + 8] - (double) d[o + 5] * d[o + 7];
    final double y = (double) d[o + 5] * d[o + 6] - (double) d[o + 3] * d[o + 8];
    final double z = (double) d[o + 3] * d[o + 7] - (double) d[o + 4] * d[o + 6];
    final double squared = x * x + y * y + z * z;
    return squared > 0 && Double.isFinite(squared) && Float.isFinite(d[o] + d[o + 1] + d[o + 2]);
  }

  /** The same triangles in another order, keeping their indices. Some may be left out. */
  Triangles reordered(final int[] order) {
    final float[] newData = new float[order.length * STRIDE];
    final int[] newIds = new int[order.length];
    for (int i = 0; i < order.length; i++) {
      System.arraycopy(data, order[i] * STRIDE, newData, i * STRIDE, STRIDE);
      newIds[i] = ids[order[i]];
    }
    return new Triangles(newData, newIds);
  }

  int count() {
    return ids.length;
  }

  boolean isDegenerate(final int slot) {
    for (int i = 3; i < STRIDE; i++) {
      if (data[slot * STRIDE + i] != 0) {
        return false;
      }
    }
    return true;
  }

  /** Coordinate of a vertex, rounded down or up so that bounds contain the exact triangle. */
  float coordinate(final int slot, final int vertex, final int axis, final boolean up) {
    final int o = slot * STRIDE;
    final float origin = data[o + axis];
    if (vertex == 0) {
      return origin;
    }
    final float sum = origin + data[o + vertex * 3 + axis];
    return up ? Math.nextUp(sum) : Math.nextDown(sum);
  }

  /**
   * Möller–Trumbore. Replaces the hit when this triangle is closer, or as close with a lower index.
   *
   * <p>Computed in double precision: its error is then far smaller than the margins of the bounding
   * boxes, so a tree never misses a triangle that a plain loop would find.
   */
  void intersect(
      final int slot,
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final Hit hit) {
    final int o = slot * STRIDE;
    final double e1x = data[o + 3];
    final double e1y = data[o + 4];
    final double e1z = data[o + 5];
    final double e2x = data[o + 6];
    final double e2y = data[o + 7];
    final double e2z = data[o + 8];
    final double px = dy * e2z - dz * e2y;
    final double py = dz * e2x - dx * e2z;
    final double pz = dx * e2y - dy * e2x;
    final double determinant = e1x * px + e1y * py + e1z * pz;
    if (determinant == 0) {
      return;
    }
    final double inverse = 1 / determinant;
    final double sx = (double) ox - data[o];
    final double sy = (double) oy - data[o + 1];
    final double sz = (double) oz - data[o + 2];
    final double u = (sx * px + sy * py + sz * pz) * inverse;
    if (!(u >= 0 && u <= 1)) {
      return;
    }
    final double qx = sy * e1z - sz * e1y;
    final double qy = sz * e1x - sx * e1z;
    final double qz = sx * e1y - sy * e1x;
    final double v = (dx * qx + dy * qy + dz * qz) * inverse;
    if (!(v >= 0 && u + v <= 1)) {
      return;
    }
    final float t = (float) ((e2x * qx + e2y * qy + e2z * qz) * inverse);
    if (t > 0
        && (t < hit.distance
            || t == hit.distance && (hit.triangle == Hit.NONE || ids[slot] < hit.triangle))) {
      hit.distance = t;
      hit.triangle = ids[slot];
      hit.u = (float) u;
      hit.v = (float) v;
    }
  }
}
