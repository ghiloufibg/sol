package io.github.ghiloufibg.sol.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.viewer.Look;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class GameTest {

  private static final Level LEVEL = Level.load();
  private static final float RADIUS = GameSession.PLAYER_RADIUS;
  private static final float TOLERANCE = 1e-3f;

  @Test
  void the_game_can_be_won_at_any_frame_rate() {
    for (final float framesPerSecond : new float[] {144, 60, 10, 3}) {
      final GameSession session = new GameSession(LEVEL);
      final Autopilot autopilot = new Autopilot(session);
      while (!session.isWon()) {
        assertThat(autopilot.step(1 / framesPerSecond)).isTrue();
        assertThat(LEVEL.walls().isFree(session.position(), RADIUS - TOLERANCE)).isTrue();
        assertThat(session.elapsedSeconds()).isLessThan(300);
      }
      assertThat(session.collectedCount()).isEqualTo(LEVEL.gems().size());
    }
  }

  @Test
  void running_into_walls_never_goes_through_them() {
    final Random random = new Random(5);
    for (final float seconds : new float[] {0.004f, 0.1f, 0.5f, 5}) {
      final GameSession session = new GameSession(LEVEL);
      final Aabb outside = LEVEL.scene().bounds();
      for (int i = 0; i < 3000; i++) {
        final Look look = new Look(random.nextFloat() * 7, random.nextFloat() - 0.5f);
        session.update(look, Autopilot.FORWARD, true, seconds);
        assertThat(LEVEL.walls().isFree(session.position(), RADIUS - TOLERANCE)).isTrue();
        assertThat(outside.contains(session.position())).isTrue();
      }
    }
  }

  @Test
  void the_player_slides_along_a_wall() {
    final Obstacles wall =
        new Obstacles(List.of(new Aabb(new Vec3(-10, 0, -2), new Vec3(10, 3, -1))));
    final Vec3 end = wall.move(Vec3.ZERO, new Vec3(3, 0, -3), 0.5f);
    assertThat(end.x()).isCloseTo(3, within(1e-4f));
    assertThat(end.z()).isCloseTo(-0.5f, within(1e-4f));
  }

  @Test
  void a_player_placed_inside_a_wall_is_moved_out() {
    final Obstacles wall = new Obstacles(List.of(new Aabb(new Vec3(0, 0, 0), new Vec3(4, 3, 4))));
    for (final Vec3 start :
        List.of(
            new Vec3(0.1f, 0, 2),
            new Vec3(3.9f, 0, 2),
            new Vec3(2, 0, 0.1f),
            new Vec3(2, 0, 3.9f))) {
      assertThat(wall.isFree(wall.move(start, Vec3.ZERO, 0.5f), 0.499f)).isTrue();
    }
  }

  @Test
  void looking_up_does_not_slow_the_player_down() {
    final GameSession level = new GameSession(LEVEL);
    final GameSession up = new GameSession(LEVEL);
    final float yaw = level.look().yaw();
    level.update(new Look(yaw, 0), Autopilot.FORWARD, false, 0.1f);
    up.update(new Look(yaw, 1.4f), Autopilot.FORWARD, false, 0.1f);
    assertThat(up.position().subtract(level.position()).length()).isLessThan(1e-4f);
  }

  @Test
  void the_clock_stops_when_the_game_is_won() {
    final GameSession session = new GameSession(LEVEL);
    final Autopilot autopilot = new Autopilot(session);
    while (!session.isWon()) {
      assertThat(autopilot.step(0.1f)).isTrue();
    }
    final String clock = session.clock();
    session.update(session.look(), Autopilot.FORWARD, true, 60);
    assertThat(session.clock()).isEqualTo(clock).matches("\\d:\\d\\d\\.\\d");
  }

  @Test
  void collected_gems_disappear_from_the_picture() {
    final Vec3 gem = new Vec3(33.75f, 1, 28.75f);
    final String name =
        LEVEL.gems().entrySet().stream()
            .filter(entry -> entry.getValue().subtract(gem).length() < 0.5f)
            .findFirst()
            .orElseThrow()
            .getKey();
    final Camera camera = Camera.lookAt(gem.add(new Vec3(-2.5f, 0.6f, 0.4f)), gem, 1.1f);
    final PackedImage image = new PackedImage(320, 240);
    try (WorkerPool pool = new WorkerPool(2)) {
      final GameView view = new GameView(LEVEL, pool);
      view.render(new GameSession(LEVEL), image);
      GoldenImages.assertMatches("game-start", image);
      view.render(camera, Set.of(), image);
      GoldenImages.assertMatches("game-gem", image);
      view.render(camera, Set.of(name), image);
      GoldenImages.assertMatches("game-gem-collected", image);
    }
  }

  @Test
  void incomplete_levels_are_rejected() {
    final Scene empty =
        new Scene(new SceneNode.Group("empty", Mat4.IDENTITY, List.of()), Vec3.ZERO, Vec3.ZERO);
    assertThatThrownBy(() -> Level.of(empty)).isInstanceOf(SolSceneException.class);
  }
}
