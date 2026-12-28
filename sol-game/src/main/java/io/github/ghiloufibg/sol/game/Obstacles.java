package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Vec3;
import java.util.List;

/** Walls that a walker, seen from above as a circle, cannot enter. */
final class Obstacles {

  /** Enough for a corner between several walls. */
  private static final int CORRECTIONS = 4;

  private final List<Aabb> walls;

  Obstacles(final List<Aabb> walls) {
    this.walls = List.copyOf(walls);
  }

  /**
   * Moves a circle and slides it along the walls that it meets. Long movements are cut into steps
   * shorter than the circle, so that even a very slow computer cannot jump through a wall.
   */
  Vec3 move(final Vec3 start, final Vec3 displacement, final float radius) {
    final int steps = Math.max((int) Math.ceil(displacement.length() / (radius * 0.5f)), 1);
    final Vec3 step = displacement.scale(1f / steps);
    Vec3 position = start;
    for (int i = 0; i < steps; i++) {
      position = pushOut(position.add(step), radius);
    }
    return position;
  }

  private Vec3 pushOut(final Vec3 start, final float radius) {
    Vec3 position = start;
    for (int i = 0; i < CORRECTIONS; i++) {
      final Vec3 before = position;
      for (final Aabb wall : walls) {
        position = pushOut(position, radius, wall);
      }
      if (position.equals(before)) {
        break;
      }
    }
    return position;
  }

  private static Vec3 pushOut(final Vec3 p, final float radius, final Aabb wall) {
    final float nearestX = Math.clamp(p.x(), wall.min().x(), wall.max().x());
    final float nearestZ = Math.clamp(p.z(), wall.min().z(), wall.max().z());
    final Vec3 away = new Vec3(p.x() - nearestX, 0, p.z() - nearestZ);
    final float distance = away.length();
    if (distance >= radius) {
      return p;
    }
    if (distance > 0) {
      return p.add(away.scale(radius / distance - 1));
    }
    return leaveByNearestSide(p, radius, wall);
  }

  /** For a centre inside a wall, which only happens when a level places the player there. */
  private static Vec3 leaveByNearestSide(final Vec3 p, final float radius, final Aabb wall) {
    final float west = p.x() - wall.min().x();
    final float east = wall.max().x() - p.x();
    final float north = p.z() - wall.min().z();
    final float south = wall.max().z() - p.z();
    final float nearest = Math.min(Math.min(west, east), Math.min(north, south));
    if (nearest == west) {
      return new Vec3(wall.min().x() - radius, p.y(), p.z());
    }
    if (nearest == east) {
      return new Vec3(wall.max().x() + radius, p.y(), p.z());
    }
    final float z = nearest == north ? wall.min().z() - radius : wall.max().z() + radius;
    return new Vec3(p.x(), p.y(), z);
  }

  /** Whether a circle fits at a position. */
  boolean isFree(final Vec3 p, final float radius) {
    for (final Aabb wall : walls) {
      final float dx = p.x() - Math.clamp(p.x(), wall.min().x(), wall.max().x());
      final float dz = p.z() - Math.clamp(p.z(), wall.min().z(), wall.max().z());
      if (dx * dx + dz * dz < radius * radius) {
        return false;
      }
    }
    return true;
  }
}
