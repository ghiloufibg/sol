package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.core.SolRenderException;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Rng;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import java.util.Arrays;

/**
 * Renders a scene by simulating the paths of light. Each pixel is the average of random samples
 * spread over its square, and does not depend on the number of threads.
 */
public final class PathTracer {

  private static final int TILE = 16;

  private final WorkerPool pool;
  private final PathSettings settings;
  private final PathIntegrator[] integrators;

  public PathTracer(final WorkerPool pool, final TraceScene scene, final PathSettings settings) {
    this.pool = pool;
    this.settings = settings;
    this.integrators = new PathIntegrator[pool.workers()];
    for (int i = 0; i < integrators.length; i++) {
      integrators[i] = new PathIntegrator(scene, settings);
    }
  }

  /** Adds samples to every pixel. */
  public void render(final Camera camera, final Accumulation target, final int samples) {
    if (samples < 1) {
      throw new SolRenderException("At least one sample per pixel is needed, got " + samples);
    }
    final CameraRays rays = new CameraRays(camera, target.width(), target.height());
    final int columns = (target.width() + TILE - 1) / TILE;
    final int rows = (target.height() + TILE - 1) / TILE;
    pool.forEach(
        columns * rows,
        (worker, tile) -> {
          final int left = tile % columns * TILE;
          final int top = tile / columns * TILE;
          for (int y = top; y < Math.min(top + TILE, target.height()); y++) {
            for (int x = left; x < Math.min(left + TILE, target.width()); x++) {
              renderPixel(integrators[worker], rays, target, x, y, samples);
            }
          }
        });
    target.addSamples(samples);
  }

  /**
   * Rays through any point of the lens meet on the plane in focus: everything in front and behind
   * is spread over several pixels.
   */
  private static void traceThroughLens(
      final PathIntegrator integrator, final CameraRays rays, final float x, final float y) {
    final float radius = rays.lensRadius() * (float) Math.sqrt(integrator.rng.nextFloat());
    final float angle = 2 * FastMath.PI * integrator.rng.nextFloat();
    final float right = radius * FastMath.cos(angle);
    final float up = radius * FastMath.sin(angle);
    final float ox = rays.right().x() * right + rays.up().x() * up;
    final float oy = rays.right().y() * right + rays.up().y() * up;
    final float oz = rays.right().z() * right + rays.up().z() * up;
    integrator.trace(
        rays.origin().x() + ox,
        rays.origin().y() + oy,
        rays.origin().z() + oz,
        rays.directionX(x, y) * rays.focusDistance() - ox,
        rays.directionY(x, y) * rays.focusDistance() - oy,
        rays.directionZ(x, y) * rays.focusDistance() - oz);
  }

  /** Number of rays traced since the creation of this object. */
  public long rays() {
    return Arrays.stream(integrators).mapToLong(integrator -> integrator.rays).sum();
  }

  private void renderPixel(
      final PathIntegrator integrator,
      final CameraRays rays,
      final Accumulation target,
      final int x,
      final int y,
      final int samples) {
    final int pixel = y * target.width() + x;
    final Rng rng = integrator.rng;
    final Vec3 origin = rays.origin();
    double red = target.sums[pixel * 3];
    double green = target.sums[pixel * 3 + 1];
    double blue = target.sums[pixel * 3 + 2];
    for (int i = 0; i < samples; i++) {
      rng.seed(settings.seed(), pixel, target.samples() + i);
      final float sx = x + rng.nextFloat();
      final float sy = y + rng.nextFloat();
      if (rays.lensRadius() > 0) {
        traceThroughLens(integrator, rays, sx, sy);
      } else {
        integrator.trace(
            origin.x(),
            origin.y(),
            origin.z(),
            rays.directionX(sx, sy),
            rays.directionY(sx, sy),
            rays.directionZ(sx, sy));
      }
      red += integrator.red;
      green += integrator.green;
      blue += integrator.blue;
    }
    target.sums[pixel * 3] = red;
    target.sums[pixel * 3 + 1] = green;
    target.sums[pixel * 3 + 2] = blue;
  }
}
