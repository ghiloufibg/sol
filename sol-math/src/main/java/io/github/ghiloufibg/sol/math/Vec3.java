package io.github.ghiloufibg.sol.math;

public record Vec3(float x, float y, float z) {

  public static final Vec3 ZERO = new Vec3(0, 0, 0);
  public static final Vec3 ONE = new Vec3(1, 1, 1);
  public static final Vec3 UNIT_X = new Vec3(1, 0, 0);
  public static final Vec3 UNIT_Y = new Vec3(0, 1, 0);
  public static final Vec3 UNIT_Z = new Vec3(0, 0, 1);

  public static Vec3 splat(final float value) {
    return new Vec3(value, value, value);
  }

  public Vec3 add(final Vec3 o) {
    return new Vec3(x + o.x, y + o.y, z + o.z);
  }

  public Vec3 subtract(final Vec3 o) {
    return new Vec3(x - o.x, y - o.y, z - o.z);
  }

  public Vec3 multiply(final Vec3 o) {
    return new Vec3(x * o.x, y * o.y, z * o.z);
  }

  public Vec3 scale(final float factor) {
    return new Vec3(x * factor, y * factor, z * factor);
  }

  public Vec3 negate() {
    return new Vec3(-x, -y, -z);
  }

  public float dot(final Vec3 o) {
    return x * o.x + y * o.y + z * o.z;
  }

  public Vec3 cross(final Vec3 o) {
    return new Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
  }

  public float length() {
    // Squared in double so that very large and very small vectors keep their length.
    return (float) Math.sqrt((double) x * x + (double) y * y + (double) z * z);
  }

  /** A unit vector in the same direction, or zero when there is no direction to keep. */
  public Vec3 normalize() {
    final double length = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
    if (!(length > 0) || Double.isInfinite(length)) {
      return ZERO;
    }
    return new Vec3((float) (x / length), (float) (y / length), (float) (z / length));
  }

  public float maxComponent() {
    return Math.max(x, Math.max(y, z));
  }

  public boolean isFinite() {
    return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
  }

  public float component(final int axis) {
    return switch (axis) {
      case 0 -> x;
      case 1 -> y;
      case 2 -> z;
      default -> throw new IndexOutOfBoundsException(axis);
    };
  }
}
