package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.viewer.Look;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The rules of the game, independent of the display and of the keyboard. */
final class GameSession {

  static final float PLAYER_RADIUS = 0.35f;
  private static final float WALKING_SPEED = 3.5f;
  private static final float RUNNING_SPEED = 6;
  private static final float REACH = 0.9f;

  /** A longer frame, for example while the window is moved, does not count entirely. */
  private static final float LONGEST_STEP = 0.5f;

  private final Level level;
  private final Set<String> collected = new HashSet<>();
  private Vec3 position;
  private Look look;
  private float elapsed;

  GameSession(final Level level) {
    this.level = level;
    this.position = level.start().position();
    this.look = Look.towards(level.start().forward());
  }

  /**
   * Advances the game.
   *
   * @param newLook where the player looks from now on
   * @param direction wanted movement relative to the player: x to the right, −z forward
   */
  void update(
      final Look newLook, final Vec3 direction, final boolean running, final float seconds) {
    if (isWon()) {
      return;
    }
    final float step = Math.min(seconds, LONGEST_STEP);
    elapsed += step;
    look = newLook;
    final Vec3 heading = look.heading().rotate(new Vec3(direction.x(), 0, direction.z()));
    final float distance = (running ? RUNNING_SPEED : WALKING_SPEED) * step;
    position = level.walls().move(position, heading.normalize().scale(distance), PLAYER_RADIUS);
    collectNearbyGems();
  }

  private void collectNearbyGems() {
    for (final Map.Entry<String, Vec3> gem : level.gems().entrySet()) {
      final Vec3 offset = gem.getValue().subtract(position);
      if (new Vec3(offset.x(), 0, offset.z()).length() < REACH) {
        collected.add(gem.getKey());
      }
    }
  }

  boolean isWon() {
    return collected.size() == level.gems().size();
  }

  Set<String> collected() {
    return Set.copyOf(collected);
  }

  int collectedCount() {
    return collected.size();
  }

  Level level() {
    return level;
  }

  Vec3 position() {
    return position;
  }

  Look look() {
    return look;
  }

  Camera camera() {
    return level.start().withPose(position, look.orientation());
  }

  float elapsedSeconds() {
    return elapsed;
  }

  String clock() {
    final int tenths = (int) (elapsed * 10);
    return "%d:%02d.%d".formatted(tenths / 600, tenths / 10 % 60, tenths % 10);
  }
}
