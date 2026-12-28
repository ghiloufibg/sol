package io.github.ghiloufibg.sol.viewer;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import java.awt.event.KeyEvent;

/** A camera moving freely in every direction, without obstacles. */
final class FlyCamera {

  static final int[] FORWARD = {KeyEvent.VK_W, KeyEvent.VK_Z, KeyEvent.VK_UP};
  static final int[] BACKWARD = {KeyEvent.VK_S, KeyEvent.VK_DOWN};
  static final int[] LEFT = {KeyEvent.VK_A, KeyEvent.VK_Q, KeyEvent.VK_LEFT};
  static final int[] RIGHT = {KeyEvent.VK_D, KeyEvent.VK_RIGHT};
  static final int[] UP = {KeyEvent.VK_E, KeyEvent.VK_SPACE};
  static final int[] DOWN = {KeyEvent.VK_C};

  private static final float FAST = 4;

  private final float speed;
  private Camera camera;
  private Look look;

  /**
   * @param speed distance per second
   */
  FlyCamera(final Camera start, final float speed) {
    this.camera = start;
    this.look = Look.towards(start.forward());
    this.speed = speed;
  }

  Camera camera() {
    return camera;
  }

  /** Moves the camera and tells whether anything changed. */
  boolean update(final InputState.Snapshot input, final float seconds) {
    final Vec3 direction =
        new Vec3(input.axis(LEFT, RIGHT), input.axis(DOWN, UP), input.axis(FORWARD, BACKWARD))
            .normalize();
    if (direction.equals(Vec3.ZERO) && input.mouseX() == 0 && input.mouseY() == 0) {
      return false;
    }
    look = look.turn(input.mouseX(), input.mouseY());
    final float distance = speed * seconds * (input.isDown(KeyEvent.VK_SHIFT) ? FAST : 1);
    final Vec3 step = look.orientation().rotate(direction).scale(distance);
    camera = camera.withPose(camera.position().add(step), look.orientation());
    return true;
  }
}
