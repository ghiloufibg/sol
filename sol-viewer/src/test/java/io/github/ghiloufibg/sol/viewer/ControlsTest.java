package io.github.ghiloufibg.sol.viewer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import java.awt.event.KeyEvent;
import org.junit.jupiter.api.Test;

class ControlsTest {

  private final InputState input = new InputState();

  @Test
  void a_short_key_press_is_not_lost() {
    input.press(KeyEvent.VK_T);
    input.release(KeyEvent.VK_T);
    final InputState.Snapshot first = input.take();
    assertThat(first.wasPressed(KeyEvent.VK_T)).isTrue();
    assertThat(first.isDown(KeyEvent.VK_T)).isFalse();
    assertThat(input.take().wasPressed(KeyEvent.VK_T)).isFalse();
  }

  @Test
  void a_held_key_is_pressed_only_once() {
    input.press(KeyEvent.VK_T);
    input.take();
    input.press(KeyEvent.VK_T);
    final InputState.Snapshot snapshot = input.take();
    assertThat(snapshot.isDown(KeyEvent.VK_T)).isTrue();
    assertThat(snapshot.wasPressed(KeyEvent.VK_T)).isFalse();
    input.releaseAll();
    assertThat(input.take().isDown(KeyEvent.VK_T)).isFalse();
  }

  @Test
  void the_camera_moves_where_it_looks() {
    final FlyCamera flight = new FlyCamera(Camera.lookAt(Vec3.ZERO, new Vec3(1, 0, 0), 1), 2);
    input.press(KeyEvent.VK_W);
    assertThat(flight.update(input.take(), 0.5f)).isTrue();
    assertThat(flight.camera().position().subtract(Vec3.UNIT_X).length()).isLessThan(1e-5f);
  }

  @Test
  void diagonal_movement_is_not_faster() {
    final FlyCamera flight = new FlyCamera(Camera.lookAt(Vec3.ZERO, new Vec3(0, 0, -1), 1), 1);
    input.press(KeyEvent.VK_W);
    input.press(KeyEvent.VK_D);
    flight.update(input.take(), 1);
    assertThat(flight.camera().position().length()).isCloseTo(1, within(1e-5f));
  }

  @Test
  void an_idle_camera_reports_no_change() {
    final FlyCamera flight = new FlyCamera(Camera.lookAt(Vec3.ZERO, Vec3.UNIT_X, 1), 1);
    assertThat(flight.update(InputState.Snapshot.NONE, 1)).isFalse();
    input.press(KeyEvent.VK_A);
    input.press(KeyEvent.VK_D);
    assertThat(flight.update(input.take(), 1)).isFalse();
  }

  @Test
  void looking_right_and_up_follows_the_mouse_and_never_flips_over() {
    final Look start = Look.towards(new Vec3(0, 0, -1));
    final Vec3 right = start.turn(200, 0).orientation().rotate(new Vec3(0, 0, -1));
    assertThat(right.x()).isPositive();
    final Look top = start.turn(0, -100_000);
    assertThat(top.orientation().rotate(new Vec3(0, 0, -1)).y()).isGreaterThan(0.99f);
    assertThat(top.orientation().rotate(Vec3.UNIT_Y).y()).isPositive();
  }

  @Test
  void a_look_survives_a_round_trip_through_its_direction() {
    final Look look = new Look(2.1f, -0.6f);
    final Look copy = Look.towards(look.orientation().rotate(new Vec3(0, 0, -1)));
    assertThat(copy.yaw()).isCloseTo(look.yaw(), within(1e-5f));
    assertThat(copy.pitch()).isCloseTo(look.pitch(), within(1e-5f));
  }

  @Test
  void statistics_cover_only_recent_frames() {
    final FrameStatistics statistics = new FrameStatistics(100);
    assertThat(statistics.framesPerSecond()).isZero();
    assertThat(statistics.percentileMilliseconds(0.99)).isZero();
    statistics.add(9_000_000_000L);
    for (int i = 1; i <= 100; i++) {
      statistics.add(i * 1_000_000L);
    }
    assertThat(statistics.averageMilliseconds()).isCloseTo(50.5, within(1e-9));
    assertThat(statistics.percentileMilliseconds(0.5)).isEqualTo(50);
    assertThat(statistics.percentileMilliseconds(0.99)).isEqualTo(99);
    assertThatThrownBy(() -> new FrameStatistics(0)).isInstanceOf(IllegalArgumentException.class);
  }
}
