package io.github.ghiloufibg.sol.viewer;

import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;

/**
 * Where a first-person viewer looks, in radians.
 *
 * @param yaw turn to the left, from −Z
 * @param pitch above the horizon
 */
public record Look(float yaw, float pitch) {

  private static final float RADIANS_PER_PIXEL = 0.0025f;
  private static final float MAX_PITCH = FastMath.PI / 2 * 0.99f;

  public static Look towards(final Vec3 direction) {
    final Vec3 d = direction.normalize();
    return new Look(
        (float) StrictMath.atan2(-d.x(), -d.z()),
        (float) StrictMath.asin(Math.clamp(d.y(), -1f, 1f)));
  }

  public Look turn(final int mouseX, final int mouseY) {
    return new Look(
        (float) Math.IEEEremainder(yaw - mouseX * RADIANS_PER_PIXEL, 2 * Math.PI),
        Math.clamp(pitch - mouseY * RADIANS_PER_PIXEL, -MAX_PITCH, MAX_PITCH));
  }

  public Quaternion orientation() {
    return heading().multiply(Quaternion.rotation(Vec3.UNIT_X, pitch));
  }

  /** The horizontal part of the rotation. */
  public Quaternion heading() {
    return Quaternion.rotation(Vec3.UNIT_Y, yaw);
  }
}
