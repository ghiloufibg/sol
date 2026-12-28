package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;

/** Directions seen through each point of an image. */
final class CameraRays {

  private final Vec3 origin;
  private final Vec3 corner;
  private final Vec3 stepX;
  private final Vec3 stepY;
  private final Vec3 right;
  private final Vec3 up;
  private final float lensRadius;
  private final float focusDistance;

  CameraRays(final Camera camera, final int width, final int height) {
    final float top = (float) StrictMath.tan(camera.verticalFov() / 2);
    final float left = top * width / height;
    this.right = camera.right();
    this.up = camera.up();
    this.lensRadius = camera.aperture() / 2;
    this.focusDistance = camera.focusDistance();
    this.origin = camera.position();
    this.corner = camera.forward().add(right.scale(-left)).add(up.scale(top));
    this.stepX = right.scale(2 * left / width);
    this.stepY = up.scale(-2 * top / height);
  }

  Vec3 origin() {
    return origin;
  }

  Vec3 right() {
    return right;
  }

  Vec3 up() {
    return up;
  }

  float lensRadius() {
    return lensRadius;
  }

  float focusDistance() {
    return focusDistance;
  }

  /**
   * Direction towards a point of the image in pixels, from the top left corner. Its length along
   * the view axis is 1.
   */
  float directionX(final float x, final float y) {
    return corner.x() + stepX.x() * x + stepY.x() * y;
  }

  float directionY(final float x, final float y) {
    return corner.y() + stepX.y() * x + stepY.y() * y;
  }

  float directionZ(final float x, final float y) {
    return corner.z() + stepX.z() * x + stepY.z() * y;
  }
}
