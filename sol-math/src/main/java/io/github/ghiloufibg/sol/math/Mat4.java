package io.github.ghiloufibg.sol.math;

import java.util.Arrays;

/** An immutable 4×4 matrix for column vectors, stored column by column as in glTF. */
public final class Mat4 {

  public static final Mat4 IDENTITY = scaling(Vec3.ONE);

  private final float[] m;

  private Mat4(final float[] columns) {
    this.m = columns;
  }

  public static Mat4 ofColumns(final float... values) {
    if (values.length != 16) {
      throw new IllegalArgumentException("A 4x4 matrix needs 16 values, got " + values.length);
    }
    return new Mat4(values.clone());
  }

  public static Mat4 translation(final Vec3 t) {
    return new Mat4(new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, t.x(), t.y(), t.z(), 1});
  }

  public static Mat4 scaling(final Vec3 s) {
    return new Mat4(new float[] {s.x(), 0, 0, 0, 0, s.y(), 0, 0, 0, 0, s.z(), 0, 0, 0, 0, 1});
  }

  public static Mat4 rotation(final Quaternion rotation) {
    final Quaternion q = rotation.normalize();
    final Vec3 x = q.rotate(Vec3.UNIT_X);
    final Vec3 y = q.rotate(Vec3.UNIT_Y);
    final Vec3 z = q.rotate(Vec3.UNIT_Z);
    return new Mat4(
        new float[] {
          x.x(), x.y(), x.z(), 0, y.x(), y.y(), y.z(), 0, z.x(), z.y(), z.z(), 0, 0, 0, 0, 1
        });
  }

  /** Scales, then rotates, then translates. */
  public static Mat4 transform(final Vec3 translation, final Quaternion rotation, final Vec3 s) {
    return translation(translation).multiply(rotation(rotation)).multiply(scaling(s));
  }

  /**
   * Perspective projection of a camera looking down −Z. After the division, z goes from −1 on the
   * near plane to 1 on the far plane, and {@code w} is the distance along the view axis.
   */
  public static Mat4 perspective(
      final float verticalFov, final float aspect, final float near, final float far) {
    if (!(verticalFov > 0 && verticalFov < Math.PI && aspect > 0 && near > 0 && far > near)) {
      throw new IllegalArgumentException(
          "Invalid perspective: fov %s, aspect %s, near %s, far %s"
              .formatted(verticalFov, aspect, near, far));
    }
    final double focal = 1 / StrictMath.tan(verticalFov * 0.5);
    final float[] r = new float[16];
    r[0] = (float) (focal / aspect);
    r[5] = (float) focal;
    r[10] = (float) (((double) far + near) / ((double) near - far));
    r[11] = -1;
    r[14] = (float) (2.0 * far * near / ((double) near - far));
    return new Mat4(r);
  }

  /** Orthographic projection of a camera looking down −Z, with z going from −1 to 1. */
  public static Mat4 orthographic(
      final float halfWidth, final float halfHeight, final float near, final float far) {
    if (!(halfWidth > 0 && halfHeight > 0 && far > near)) {
      throw new IllegalArgumentException("Invalid orthographic volume");
    }
    final float[] r = new float[16];
    r[0] = 1 / halfWidth;
    r[5] = 1 / halfHeight;
    r[10] = -2 / (far - near);
    r[14] = -(far + near) / (far - near);
    r[15] = 1;
    return new Mat4(r);
  }

  public float get(final int row, final int column) {
    return m[column * 4 + row];
  }

  public float[] toColumns() {
    return m.clone();
  }

  /** The transform that applies {@code o} first, then this one. */
  public Mat4 multiply(final Mat4 o) {
    final float[] r = new float[16];
    for (int column = 0; column < 4; column++) {
      for (int row = 0; row < 4; row++) {
        double sum = 0;
        for (int k = 0; k < 4; k++) {
          sum += (double) m[k * 4 + row] * o.m[column * 4 + k];
        }
        r[column * 4 + row] = (float) sum;
      }
    }
    return new Mat4(r);
  }

  public Vec3 transformPoint(final Vec3 p) {
    return new Vec3(
        m[0] * p.x() + m[4] * p.y() + m[8] * p.z() + m[12],
        m[1] * p.x() + m[5] * p.y() + m[9] * p.z() + m[13],
        m[2] * p.x() + m[6] * p.y() + m[10] * p.z() + m[14]);
  }

  public Vec3 transformDirection(final Vec3 d) {
    return new Vec3(
        m[0] * d.x() + m[4] * d.y() + m[8] * d.z(),
        m[1] * d.x() + m[5] * d.y() + m[9] * d.z(),
        m[2] * d.x() + m[6] * d.y() + m[10] * d.z());
  }

  /** Transforms a point and divides by {@code w}. */
  public Vec3 project(final Vec3 p) {
    final float w = m[3] * p.x() + m[7] * p.y() + m[11] * p.z() + m[15];
    return transformPoint(p).scale(1 / w);
  }

  public Mat4 transpose() {
    final float[] r = new float[16];
    for (int i = 0; i < 16; i++) {
      r[i] = m[(i % 4) * 4 + i / 4];
    }
    return new Mat4(r);
  }

  /**
   * Matrix to apply to normals so that they stay perpendicular to a surface under any scaling: the
   * cofactors of the upper 3×3 part. Unlike the inverse transpose, it exists for singular matrices.
   * The results are not unit vectors.
   */
  public Mat4 normalMatrix() {
    final Vec3 x = new Vec3(m[0], m[1], m[2]);
    final Vec3 y = new Vec3(m[4], m[5], m[6]);
    final Vec3 z = new Vec3(m[8], m[9], m[10]);
    final Vec3 a = y.cross(z);
    final Vec3 b = z.cross(x);
    final Vec3 c = x.cross(y);
    // Cofactors of a mirroring transform point inwards.
    final float s = x.dot(a) < 0 ? -1 : 1;
    return new Mat4(
        new float[] {
          s * a.x(), s * a.y(), s * a.z(), 0, s * b.x(), s * b.y(), s * b.z(), 0, s * c.x(),
          s * c.y(), s * c.z(), 0, 0, 0, 0, 1
        });
  }

  /** True when the transform mirrors, which reverses the winding of triangles. */
  public boolean isMirroring() {
    final Vec3 x = new Vec3(m[0], m[1], m[2]);
    final Vec3 y = new Vec3(m[4], m[5], m[6]);
    final Vec3 z = new Vec3(m[8], m[9], m[10]);
    return x.dot(y.cross(z)) < 0;
  }

  /**
   * Gauss–Jordan elimination with partial pivoting, in double precision.
   *
   * @throws ArithmeticException if the matrix is singular or not finite
   */
  public Mat4 inverse() {
    final double[][] a = new double[4][8];
    double largest = 0;
    for (int row = 0; row < 4; row++) {
      for (int column = 0; column < 4; column++) {
        a[row][column] = get(row, column);
        largest = Math.max(largest, Math.abs(a[row][column]));
      }
      a[row][4 + row] = 1;
    }
    for (int column = 0; column < 4; column++) {
      swapPivotRow(a, column);
      final double pivot = a[column][column];
      // Written so that NaN is rejected too.
      if (!(Math.abs(pivot) > largest * 1e-14) || Double.isInfinite(largest)) {
        throw new ArithmeticException("Matrix has no inverse: " + this);
      }
      eliminate(a, column, pivot);
    }
    final float[] r = new float[16];
    for (int i = 0; i < 16; i++) {
      r[i] = (float) a[i % 4][4 + i / 4];
    }
    return new Mat4(r);
  }

  private static void swapPivotRow(final double[][] a, final int column) {
    int best = column;
    for (int row = column + 1; row < 4; row++) {
      if (Math.abs(a[row][column]) > Math.abs(a[best][column])) {
        best = row;
      }
    }
    final double[] row = a[column];
    a[column] = a[best];
    a[best] = row;
  }

  private static void eliminate(final double[][] a, final int column, final double pivot) {
    for (int k = 0; k < 8; k++) {
      a[column][k] /= pivot;
    }
    for (int row = 0; row < 4; row++) {
      final double factor = a[row][column];
      if (row != column) {
        for (int k = 0; k < 8; k++) {
          a[row][k] -= factor * a[column][k];
        }
      }
    }
  }

  @Override
  public boolean equals(final Object other) {
    return other instanceof final Mat4 o && Arrays.equals(m, o.m);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(m);
  }

  @Override
  public String toString() {
    return "Mat4" + Arrays.toString(m);
  }
}
