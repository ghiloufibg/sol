package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;

/** Shows the direction of the surfaces as colours, to check geometry without any lighting. */
public final class NormalsRenderer {

  private static final int BACKGROUND = 0xFF000000;

  private NormalsRenderer() {}

  public static void render(
      final WorkerPool pool,
      final TraceScene scene,
      final Camera camera,
      final PackedImage target) {
    final CameraRays rays = new CameraRays(camera, target.width(), target.height());
    pool.forEach(target.height(), (worker, y) -> renderRow(scene, rays, target, y));
  }

  private static void renderRow(
      final TraceScene scene, final CameraRays rays, final PackedImage target, final int y) {
    final Hit hit = new Hit();
    final Vec3 origin = rays.origin();
    for (int x = 0; x < target.width(); x++) {
      final float sx = x + 0.5f;
      final float sy = y + 0.5f;
      final boolean found =
          scene.intersector.findClosest(
              origin.x(),
              origin.y(),
              origin.z(),
              rays.directionX(sx, sy),
              rays.directionY(sx, sy),
              rays.directionZ(sx, sy),
              Float.MAX_VALUE,
              hit);
      target.pixels()[y * target.width() + x] = found ? color(scene, hit) : BACKGROUND;
    }
  }

  private static int color(final TraceScene scene, final Hit hit) {
    int color = BACKGROUND;
    for (int axis = 0; axis < 3; axis++) {
      final float value = scene.interpolate(scene.normals, hit, axis) * 0.5f + 0.5f;
      color |= Math.clamp((int) (value * 255 + 0.5f), 0, 255) << 16 - 8 * axis;
    }
    return color;
  }
}
