package io.github.ghiloufibg.sol.math;

/** A rotation, as a unit quaternion {@code w + xi + yj + zk}. */
public record Quaternion(float x, float y, float z, float w) {

  public static final Quaternion IDENTITY = new Quaternion(0, 0, 0, 1);

  /** Counter-clockwise rotation around {@code axis} when it points towards the viewer. */
  public static Quaternion rotation(final Vec3 axis, final float radians) {
    final Vec3 unit = axis.normalize();
    if (unit.equals(Vec3.ZERO)) {
      throw new IllegalArgumentException("A rotation needs a non-zero, finite axis: " + axis);
    }
    final float sin = (float) StrictMath.sin(radians * 0.5);
    final float cos = (float) StrictMath.cos(radians * 0.5);
    return new Quaternion(unit.x() * sin, unit.y() * sin, unit.z() * sin, cos);
  }

  /** The rotation part of a transform, ignoring its scaling. */
  public static Quaternion fromMatrix(final Mat4 matrix) {
    final Vec3 a = matrix.transformDirection(Vec3.UNIT_X).normalize();
    final Vec3 c = a.cross(matrix.transformDirection(Vec3.UNIT_Y)).normalize();
    final Vec3 b = c.cross(a);
    final float trace = a.x() + b.y() + c.z();
    // Divides by the largest component, to stay accurate for every rotation.
    final Quaternion q;
    if (trace > 0) {
      q = new Quaternion(b.z() - c.y(), c.x() - a.z(), a.y() - b.x(), 1 + trace);
    } else if (a.x() > b.y() && a.x() > c.z()) {
      q = new Quaternion(1 + a.x() - b.y() - c.z(), b.x() + a.y(), c.x() + a.z(), b.z() - c.y());
    } else if (b.y() > c.z()) {
      q = new Quaternion(b.x() + a.y(), 1 + b.y() - a.x() - c.z(), c.y() + b.z(), c.x() - a.z());
    } else {
      q = new Quaternion(c.x() + a.z(), c.y() + b.z(), 1 + c.z() - a.x() - b.y(), a.y() - b.x());
    }
    return q.normalize();
  }

  /** The rotation that applies {@code o} first, then this one. */
  public Quaternion multiply(final Quaternion o) {
    return new Quaternion(
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
        w * o.w - x * o.x - y * o.y - z * o.z);
  }

  public Quaternion conjugate() {
    return new Quaternion(-x, -y, -z, w);
  }

  public Quaternion normalize() {
    final double length =
        Math.sqrt((double) x * x + (double) y * y + (double) z * z + (double) w * w);
    if (!(length > 0) || Double.isInfinite(length)) {
      throw new IllegalArgumentException("Not a rotation: " + this);
    }
    return new Quaternion(
        (float) (x / length), (float) (y / length), (float) (z / length), (float) (w / length));
  }

  public Vec3 rotate(final Vec3 v) {
    final Vec3 axis = new Vec3(x, y, z);
    final Vec3 t = axis.cross(v).scale(2);
    return v.add(t.scale(w)).add(axis.cross(t));
  }
}
