package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.viewer.Look;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/** Plays the game by itself: walks to the nearest remaining gem along the shortest path. */
final class Autopilot {

  static final Vec3 FORWARD = new Vec3(0, 0, -1);

  private static final float GRID = 0.5f;
  private static final float MARGIN = 0.1f;
  private static final float WAYPOINT_REACHED = 0.3f;
  private static final float SMOOTHING = 6;
  private static final int UNREACHED = -1;

  private final GameSession session;
  private final int columns;
  private final int rows;
  private final Deque<Vec3> path = new ArrayDeque<>();
  private int gemsAtPlanning = UNREACHED;

  Autopilot(final GameSession session) {
    this.session = session;
    final Vec3 size = session.level().scene().bounds().size();
    this.columns = (int) (size.x() / GRID) + 1;
    this.rows = (int) (size.z() / GRID) + 1;
  }

  /** Walks for a while; false when no remaining gem can be reached. */
  boolean step(final float seconds) {
    if (session.collectedCount() != gemsAtPlanning || path.isEmpty()) {
      gemsAtPlanning = session.collectedCount();
      if (!plan()) {
        return false;
      }
    }
    while (path.size() > 1 && flat(path.peek()).length() < WAYPOINT_REACHED) {
      path.pop();
    }
    final Vec3 direction = flat(path.peek());
    final Look wanted = Look.towards(direction);
    // Looks around smoothly, but always walks straight to the next point of the path.
    final float turn =
        (float) Math.IEEEremainder(wanted.yaw() - session.look().yaw(), 2 * Math.PI)
            * Math.min(seconds * SMOOTHING, 1);
    final Look look = new Look(session.look().yaw() + turn, 0);
    final float reach = Math.min(seconds, direction.length() / 6);
    session.update(
        look, look.heading().conjugate().rotate(direction), true, Math.max(reach, 1e-3f));
    return true;
  }

  private Vec3 flat(final Vec3 target) {
    final Vec3 offset = target.subtract(session.position());
    return new Vec3(offset.x(), 0, offset.z());
  }

  /** Breadth-first search from the player over a grid of the places where a player fits. */
  private boolean plan() {
    path.clear();
    final int[] previous = new int[columns * rows];
    Arrays.fill(previous, UNREACHED);
    final Deque<Integer> queue = new ArrayDeque<>();
    final int start = nearestFreeCell(session.position());
    previous[start] = start;
    queue.add(start);
    while (!queue.isEmpty()) {
      final int cell = queue.remove();
      if (isAtGem(cell)) {
        follow(previous, cell, start);
        return true;
      }
      for (final int next : neighbours(cell)) {
        if (previous[next] == UNREACHED && isFree(next)) {
          previous[next] = cell;
          queue.add(next);
        }
      }
    }
    return false;
  }

  private void follow(final int[] previous, final int gem, final int start) {
    for (int cell = gem; cell != start; cell = previous[cell]) {
      path.push(position(cell));
    }
    path.push(position(start));
  }

  private List<Integer> neighbours(final int cell) {
    final List<Integer> result = new ArrayList<>(4);
    final int column = cell % columns;
    final int row = cell / columns;
    if (column > 0) {
      result.add(cell - 1);
    }
    if (column < columns - 1) {
      result.add(cell + 1);
    }
    if (row > 0) {
      result.add(cell - columns);
    }
    if (row < rows - 1) {
      result.add(cell + columns);
    }
    return result;
  }

  private int nearestFreeCell(final Vec3 p) {
    int best = 0;
    float bestDistance = Float.POSITIVE_INFINITY;
    for (int cell = 0; cell < columns * rows; cell++) {
      final Vec3 offset = position(cell).subtract(p);
      final float distance = new Vec3(offset.x(), 0, offset.z()).length();
      if (distance < bestDistance && isFree(cell)) {
        best = cell;
        bestDistance = distance;
      }
    }
    return best;
  }

  private boolean isFree(final int cell) {
    return session.level().walls().isFree(position(cell), GameSession.PLAYER_RADIUS + MARGIN);
  }

  private boolean isAtGem(final int cell) {
    for (final Map.Entry<String, Vec3> gem : session.level().gems().entrySet()) {
      final Vec3 offset = gem.getValue().subtract(position(cell));
      if (!session.collected().contains(gem.getKey())
          && new Vec3(offset.x(), 0, offset.z()).length() < GRID) {
        return true;
      }
    }
    return false;
  }

  private Vec3 position(final int cell) {
    final Vec3 origin = session.level().scene().bounds().min();
    return new Vec3(
        origin.x() + cell % columns * GRID, 0, origin.z() + (float) (cell / columns) * GRID);
  }
}
