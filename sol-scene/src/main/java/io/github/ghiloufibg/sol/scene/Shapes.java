package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Vec3;

/** Simple procedural meshes. */
public final class Shapes {

  private static final float[] NONE = {};

  private Shapes() {}

  /** A parallelogram whose front face looks along {@code u × v}. */
  public static Mesh quad(final Vec3 corner, final Vec3 u, final Vec3 v) {
    return grid(corner, u, v, 1, 1);
  }

  /** A parallelogram divided into {@code 2 * columns * rows} triangles. */
  public static Mesh grid(
      final Vec3 corner, final Vec3 u, final Vec3 v, final int columns, final int rows) {
    final int vertices = (columns + 1) * (rows + 1);
    final float[] positions = new float[vertices * 3];
    final float[] normals = new float[vertices * 3];
    final float[] uvs = new float[vertices * 2];
    final Vec3 normal = u.cross(v).normalize();
    for (int i = 0; i < vertices; i++) {
      final float s = (float) (i % (columns + 1)) / columns;
      final float t = (float) (i / (columns + 1)) / rows;
      put(positions, i, corner.add(u.scale(s)).add(v.scale(t)));
      put(normals, i, normal);
      uvs[i * 2] = s;
      uvs[i * 2 + 1] = 1 - t;
    }
    return new Mesh(positions, normals, uvs, NONE, gridIndices(columns, rows));
  }

  /** A box centred on the origin, with the full texture on each side. */
  public static Mesh box(final Vec3 size) {
    final Vec3 h = size.scale(0.5f);
    final Vec3[][] sides = {
      {new Vec3(-h.x(), -h.y(), h.z()), new Vec3(size.x(), 0, 0), new Vec3(0, size.y(), 0)},
      {new Vec3(h.x(), -h.y(), -h.z()), new Vec3(-size.x(), 0, 0), new Vec3(0, size.y(), 0)},
      {new Vec3(h.x(), -h.y(), h.z()), new Vec3(0, 0, -size.z()), new Vec3(0, size.y(), 0)},
      {new Vec3(-h.x(), -h.y(), -h.z()), new Vec3(0, 0, size.z()), new Vec3(0, size.y(), 0)},
      {new Vec3(-h.x(), h.y(), h.z()), new Vec3(size.x(), 0, 0), new Vec3(0, 0, -size.z())},
      {new Vec3(-h.x(), -h.y(), -h.z()), new Vec3(size.x(), 0, 0), new Vec3(0, 0, size.z())}
    };
    final float[] positions = new float[24 * 3];
    final float[] normals = new float[24 * 3];
    final float[] uvs = new float[24 * 2];
    final int[] indices = new int[36];
    for (int side = 0; side < 6; side++) {
      final Mesh quad = quad(sides[side][0], sides[side][1], sides[side][2]);
      System.arraycopy(quad.positions(), 0, positions, side * 12, 12);
      System.arraycopy(quad.normals(), 0, normals, side * 12, 12);
      System.arraycopy(quad.uvs(), 0, uvs, side * 8, 8);
      for (int i = 0; i < 6; i++) {
        indices[side * 6 + i] = side * 4 + quad.indices()[i];
      }
    }
    return new Mesh(positions, normals, uvs, NONE, indices);
  }

  /** A smooth sphere centred on the origin, made of rings from pole to pole. */
  public static Mesh sphere(final float radius, final int segments, final int rings) {
    final int vertices = (segments + 1) * (rings + 1);
    final float[] positions = new float[vertices * 3];
    final float[] normals = new float[vertices * 3];
    final float[] uvs = new float[vertices * 2];
    for (int i = 0; i < vertices; i++) {
      final int segment = i % (segments + 1);
      final int ring = i / (segments + 1);
      // Starts from the south pole; the last segment reuses the angle of the first one.
      final double theta = Math.PI * (rings - ring) / rings;
      final double phi = 2 * Math.PI * (segment % segments) / segments;
      final double sin = ring == 0 || ring == rings ? 0 : StrictMath.sin(theta);
      final Vec3 n =
          new Vec3(
              (float) (sin * StrictMath.sin(phi)),
              (float) StrictMath.cos(theta),
              (float) (sin * StrictMath.cos(phi)));
      put(positions, i, n.scale(radius));
      put(normals, i, n);
      uvs[i * 2] = (float) segment / segments;
      uvs[i * 2 + 1] = 1 - (float) ring / rings;
    }
    return new Mesh(
        positions, normals, uvs, NONE, withoutPoles(gridIndices(segments, rings), segments));
  }

  /** The same triangles without shared vertices, each with the normal of its plane. */
  public static Mesh faceted(final Mesh mesh) {
    final int count = mesh.indices().length;
    final float[] positions = new float[count * 3];
    final float[] normals = new float[count * 3];
    final float[] uvs = new float[count * 2];
    final int[] indices = new int[count];
    for (int i = 0; i < count; i++) {
      final int first = i / 3 * 3;
      final Vec3 a = mesh.position(mesh.indices()[first]);
      final Vec3 b = mesh.position(mesh.indices()[first + 1]);
      final Vec3 c = mesh.position(mesh.indices()[first + 2]);
      put(positions, i, mesh.position(mesh.indices()[i]));
      put(normals, i, b.subtract(a).cross(c.subtract(a)).normalize());
      uvs[i * 2] = mesh.uvs()[mesh.indices()[i] * 2];
      uvs[i * 2 + 1] = mesh.uvs()[mesh.indices()[i] * 2 + 1];
      indices[i] = i;
    }
    return new Mesh(positions, normals, uvs, NONE, indices);
  }

  private static int[] gridIndices(final int columns, final int rows) {
    final int[] indices = new int[columns * rows * 6];
    int next = 0;
    for (int row = 0; row < rows; row++) {
      for (int column = 0; column < columns; column++) {
        final int a = row * (columns + 1) + column;
        final int b = a + 1;
        final int c = b + columns + 1;
        final int d = a + columns + 1;
        for (final int index : new int[] {a, b, c, a, c, d}) {
          indices[next++] = index;
        }
      }
    }
    return indices;
  }

  /** Drops the triangles that have two corners on the same pole. */
  private static int[] withoutPoles(final int[] grid, final int segments) {
    final int[] indices = new int[grid.length - segments * 6];
    int next = 0;
    for (int triangle = 0; triangle < grid.length / 3; triangle++) {
      final boolean firstRing = triangle < segments * 2;
      final boolean lastRing = triangle >= grid.length / 3 - segments * 2;
      final boolean degenerate = firstRing && triangle % 2 == 0 || lastRing && triangle % 2 == 1;
      if (!degenerate) {
        System.arraycopy(grid, triangle * 3, indices, next, 3);
        next += 3;
      }
    }
    return indices;
  }

  private static void put(final float[] values, final int index, final Vec3 v) {
    values[index * 3] = v.x();
    values[index * 3 + 1] = v.y();
    values[index * 3 + 2] = v.z();
  }
}
