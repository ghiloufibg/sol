package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;

/**
 * A perspective camera. Without rotation, it looks down −Z with +Y up.
 *
 * @param verticalFov full vertical field of view, in radians
 * @param aperture diameter of the lens; 0 for a pinhole with everything in focus
 * @param focusDistance distance of the plane in focus, along the view axis
 */
public record Camera(
    Vec3 position,
    Quaternion orientation,
    float verticalFov,
    float near,
    float far,
    float aperture,
    float focusDistance) {

  private static final float DEFAULT_NEAR = 0.05f;
  private static final float DEFAULT_FAR = 10_000;

  public Camera {
    if (!(verticalFov > 0 && verticalFov < Math.PI && near > 0 && far > near)
        || !(aperture >= 0 && focusDistance > 0)
        || !position.isFinite()) {
      throw new SolSceneException(
          "Invalid camera: position %s, fov %s, near %s, far %s, aperture %s, focus %s"
              .formatted(position, verticalFov, near, far, aperture, focusDistance));
    }
  }

  public static Camera pinhole(
      final Vec3 position, final Quaternion orientation, final float verticalFov) {
    return new Camera(position, orientation, verticalFov, DEFAULT_NEAR, DEFAULT_FAR, 0, 1);
  }

  public static Camera lookAt(final Vec3 eye, final Vec3 target, final float verticalFov) {
    final Vec3 back = eye.subtract(target).normalize();
    if (back.equals(Vec3.ZERO)) {
      throw new SolSceneException("A camera cannot look at its own position");
    }
    // Looking straight up or down leaves the roll undefined: use −Z as the top of the image.
    final Vec3 up = Math.abs(back.y()) > 0.9999f ? new Vec3(0, 0, -1) : Vec3.UNIT_Y;
    final Vec3 right = up.cross(back).normalize();
    final Vec3 top = back.cross(right);
    final Mat4 rotation =
        Mat4.ofColumns(
            right.x(), right.y(), right.z(), 0, top.x(), top.y(), top.z(), 0, back.x(), back.y(),
            back.z(), 0, 0, 0, 0, 1);
    return pinhole(eye, Quaternion.fromMatrix(rotation), verticalFov);
  }

  /** A camera seeing the whole box from the front, slightly from above. */
  public static Camera framing(final Aabb box, final float verticalFov) {
    if (box.isEmpty()) {
      return lookAt(new Vec3(0, 0, 3), Vec3.ZERO, verticalFov);
    }
    final float radius = Math.max(box.size().length() / 2, 1e-4f);
    final float distance = radius / (float) StrictMath.sin(verticalFov / 2) * 1.05f;
    final Vec3 direction = new Vec3(0.45f, 0.35f, 1).normalize();
    final Camera camera =
        lookAt(box.center().add(direction.scale(distance)), box.center(), verticalFov);
    return camera.withClipping(distance * 0.01f, distance * 100);
  }

  public Camera withClipping(final float newNear, final float newFar) {
    return new Camera(position, orientation, verticalFov, newNear, newFar, aperture, focusDistance);
  }

  public Camera withPose(final Vec3 newPosition, final Quaternion newOrientation) {
    return new Camera(newPosition, newOrientation, verticalFov, near, far, aperture, focusDistance);
  }

  public Camera withLens(final float newAperture, final float newFocusDistance) {
    return new Camera(position, orientation, verticalFov, near, far, newAperture, newFocusDistance);
  }

  public Vec3 right() {
    return orientation.rotate(Vec3.UNIT_X);
  }

  public Vec3 up() {
    return orientation.rotate(Vec3.UNIT_Y);
  }

  public Vec3 forward() {
    return orientation.rotate(new Vec3(0, 0, -1));
  }

  /** World to camera space. */
  public Mat4 view() {
    return Mat4.rotation(orientation.conjugate()).multiply(Mat4.translation(position.negate()));
  }

  public Mat4 projection(final float aspect) {
    return Mat4.perspective(verticalFov, aspect, near, far);
  }
}
