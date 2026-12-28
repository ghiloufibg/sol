package io.github.ghiloufibg.sol.math;

/** A half-line; {@code direction} is not necessarily a unit vector. */
public record Ray(Vec3 origin, Vec3 direction) {

  public Vec3 at(final float distance) {
    return origin.add(direction.scale(distance));
  }
}
