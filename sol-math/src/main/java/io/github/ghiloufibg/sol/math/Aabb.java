package io.github.ghiloufibg.sol.math;

/** An axis-aligned bounding box. */
public record Aabb(Vec3 min, Vec3 max) {

  /** Contains nothing; the neutral element of {@link #union}. */
  public static final Aabb EMPTY =
      new Aabb(Vec3.splat(Float.POSITIVE_INFINITY), Vec3.splat(Float.NEGATIVE_INFINITY));

  public boolean isEmpty() {
    return !(min.x() <= max.x() && min.y() <= max.y() && min.z() <= max.z());
  }

  public Aabb include(final Vec3 p) {
    return new Aabb(
        new Vec3(Math.min(min.x(), p.x()), Math.min(min.y(), p.y()), Math.min(min.z(), p.z())),
        new Vec3(Math.max(max.x(), p.x()), Math.max(max.y(), p.y()), Math.max(max.z(), p.z())));
  }

  public Aabb union(final Aabb o) {
    return include(o.min).include(o.max);
  }

  public Vec3 center() {
    return min.scale(0.5f).add(max.scale(0.5f));
  }

  public Vec3 size() {
    return isEmpty() ? Vec3.ZERO : max.subtract(min);
  }

  public float surfaceArea() {
    final Vec3 s = size();
    return 2 * (s.x() * s.y() + s.y() * s.z() + s.z() * s.x());
  }

  public boolean contains(final Vec3 p) {
    return p.x() >= min.x()
        && p.x() <= max.x()
        && p.y() >= min.y()
        && p.y() <= max.y()
        && p.z() >= min.z()
        && p.z() <= max.z();
  }

  /** The smallest box around the eight transformed corners. */
  public Aabb transform(final Mat4 matrix) {
    if (isEmpty()) {
      return EMPTY;
    }
    Aabb result = EMPTY;
    for (int corner = 0; corner < 8; corner++) {
      result =
          result.include(
              matrix.transformPoint(
                  new Vec3(
                      (corner & 1) == 0 ? min.x() : max.x(),
                      (corner & 2) == 0 ? min.y() : max.y(),
                      (corner & 4) == 0 ? min.z() : max.z())));
    }
    return result;
  }

  /** Whether the ray touches the box at a distance in {@code [0, maxDistance]}. */
  public boolean intersects(final Ray ray, final float maxDistance) {
    float near = 0;
    float far = maxDistance;
    for (int axis = 0; axis < 3; axis++) {
      final float origin = ray.origin().component(axis);
      final float direction = ray.direction().component(axis);
      if (direction == 0) {
        if (origin < min.component(axis) || origin > max.component(axis)) {
          return false;
        }
        continue;
      }
      final float a = (min.component(axis) - origin) / direction;
      final float b = (max.component(axis) - origin) / direction;
      near = Math.max(near, Math.min(a, b));
      far = Math.min(far, Math.max(a, b));
    }
    return near <= far;
  }
}
