package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Vec3;

/** Derives per-vertex tangents, the direction in which the u texture coordinate grows. */
final class Tangents {

  private Tangents() {}

  static float[] compute(
      final float[] positions, final float[] normals, final float[] uvs, final int[] indices) {
    final int vertices = positions.length / 3;
    final float[] tangents = new float[vertices * 3];
    final float[] bitangents = new float[vertices * 3];
    for (int i = 0; i < indices.length; i += 3) {
      accumulate(positions, uvs, indices, i, tangents, bitangents);
    }
    final float[] result = new float[vertices * 4];
    for (int v = 0; v < vertices; v++) {
      final Vec3 n = vector(normals, v);
      final Vec3 sum = vector(tangents, v);
      Vec3 t = sum.subtract(n.scale(n.dot(sum))).normalize();
      if (t.equals(Vec3.ZERO)) {
        t = anyPerpendicular(n);
      }
      result[v * 4] = t.x();
      result[v * 4 + 1] = t.y();
      result[v * 4 + 2] = t.z();
      result[v * 4 + 3] = n.cross(t).dot(vector(bitangents, v)) < 0 ? -1 : 1;
    }
    return result;
  }

  private static void accumulate(
      final float[] positions,
      final float[] uvs,
      final int[] indices,
      final int first,
      final float[] tangents,
      final float[] bitangents) {
    final int a = indices[first];
    final int b = indices[first + 1];
    final int c = indices[first + 2];
    final Vec3 e1 = vector(positions, b).subtract(vector(positions, a));
    final Vec3 e2 = vector(positions, c).subtract(vector(positions, a));
    final float du1 = uvs[b * 2] - uvs[a * 2];
    final float dv1 = uvs[b * 2 + 1] - uvs[a * 2 + 1];
    final float du2 = uvs[c * 2] - uvs[a * 2];
    final float dv2 = uvs[c * 2 + 1] - uvs[a * 2 + 1];
    final float determinant = du1 * dv2 - du2 * dv1;
    final Vec3 t = e1.scale(dv2).subtract(e2.scale(dv1)).scale(1 / determinant);
    // Points towards decreasing v: the "up" of a normal map, as v grows downwards.
    final Vec3 s = e1.scale(du2).subtract(e2.scale(du1)).scale(1 / determinant);
    if (determinant == 0 || !t.isFinite() || !s.isFinite()) {
      return;
    }
    for (int corner = 0; corner < 3; corner++) {
      add(tangents, indices[first + corner], t);
      add(bitangents, indices[first + corner], s);
    }
  }

  private static Vec3 anyPerpendicular(final Vec3 n) {
    final Vec3 axis = Math.abs(n.x()) < 0.5f ? Vec3.UNIT_X : Vec3.UNIT_Y;
    final Vec3 t = axis.cross(n).normalize();
    return t.equals(Vec3.ZERO) ? Vec3.UNIT_X : t;
  }

  private static Vec3 vector(final float[] values, final int index) {
    return new Vec3(values[index * 3], values[index * 3 + 1], values[index * 3 + 2]);
  }

  private static void add(final float[] values, final int index, final Vec3 v) {
    values[index * 3] += v.x();
    values[index * 3 + 1] += v.y();
    values[index * 3 + 2] += v.z();
  }
}
