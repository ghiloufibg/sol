package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Rng;
import io.github.ghiloufibg.sol.math.Vec3;

/**
 * Estimates the light arriving along a ray, by following one random path backwards from the eye to
 * the lights. Holds the memory needed to do so: each thread uses its own integrator.
 */
final class PathIntegrator {

  /** Russian roulette starts after this many surfaces: ending short paths adds visible noise. */
  private static final int ROULETTE_START = 4;

  /** Below 1, so that paths between perfectly white surfaces end too. */
  private static final float MAX_SURVIVAL = 0.95f;

  private final TraceScene scene;
  private final LightSampling sampling;
  private final Bsdf bsdf;
  private final DirectLight direct;
  private final Hit hit = new Hit();
  private final SurfacePoint point = new SurfacePoint();
  private final BsdfSample sample = new BsdfSample();
  final Rng rng = new Rng();

  /** Number of rays since the creation of this object. */
  long rays;

  float red;
  float green;
  float blue;

  PathIntegrator(final TraceScene scene, final PathSettings settings) {
    this.scene = scene;
    this.sampling = settings.lightSampling();
    this.bsdf = new Bsdf(settings.energyCompensation());
    this.direct = new DirectLight(scene, bsdf, sampling);
  }

  /** Leaves the estimate in {@link #red}, {@link #green} and {@link #blue}. */
  void trace(
      final float originX,
      final float originY,
      final float originZ,
      final float directionX,
      final float directionY,
      final float directionZ) {
    red = 0;
    green = 0;
    blue = 0;
    float ox = originX;
    float oy = originY;
    float oz = originZ;
    final float scale =
        1
            / (float)
                Math.sqrt(
                    directionX * directionX + directionY * directionY + directionZ * directionZ);
    float dx = directionX * scale;
    float dy = directionY * scale;
    float dz = directionZ * scale;
    // Share of the light found from here on that reaches the eye.
    float shareR = 1;
    float shareG = 1;
    float shareB = 1;
    // Compensates what refraction does to the shares, which says nothing about their importance.
    float radianceScale = 1;
    // The camera cannot aim at lights: what it sees directly counts entirely.
    sample.single = true;
    for (int depth = 1; ; depth++) {
      rays++;
      if (!scene.intersector.findClosest(ox, oy, oz, dx, dy, dz, Float.MAX_VALUE, hit)) {
        add(scene.background, shareR, shareG, shareB);
        return;
      }
      point.set(scene, hit, dx, dy, dz);
      if (point.material.kind() == SurfaceMaterial.Kind.LIGHT) {
        if (point.front) {
          final float weight = weightOfHit(dx, dy, dz);
          add(point.material.emission(), shareR * weight, shareG * weight, shareB * weight);
        }
        return;
      }
      rays += direct.gather(point, rng);
      red += direct.red * shareR;
      green += direct.green * shareG;
      blue += direct.blue * shareB;
      if (!bsdf.sample(point, rng, sample)) {
        return;
      }
      shareR *= sample.red;
      shareG *= sample.green;
      shareB *= sample.blue;
      radianceScale *= sample.radianceScale;
      // Unlikely survivors count for more, which keeps the average exact.
      final float brightest = Math.max(shareR, Math.max(shareG, shareB)) * radianceScale;
      if (!(brightest > 0)) {
        return;
      }
      if (depth >= ROULETTE_START) {
        final float survival = Math.min(brightest, MAX_SURVIVAL);
        if (rng.nextFloat() >= survival) {
          return;
        }
        shareR /= survival;
        shareG /= survival;
        shareB /= survival;
      }
      dx = point.toWorldX(sample.x, sample.y, sample.z);
      dy = point.toWorldY(sample.x, sample.y, sample.z);
      dz = point.toWorldZ(sample.x, sample.y, sample.z);
      final boolean above = dx * point.gx + dy * point.gy + dz * point.gz > 0;
      if (above == sample.transmitted) {
        // A bent normal can send light to the wrong side of a surface: it is absorbed instead.
        return;
      }
      final float side = above ? 1 : -1;
      ox = RayOffset.move(point.px, point.gx * side);
      oy = RayOffset.move(point.py, point.gy * side);
      oz = RayOffset.move(point.pz, point.gz * side);
    }
  }

  /** Share of a light found by running into it, the rest being found by aiming at it. */
  private float weightOfHit(final float dx, final float dy, final float dz) {
    if (sample.single || sampling == LightSampling.SURFACES) {
      return 1;
    }
    if (sampling == LightSampling.LIGHTS) {
      return 0;
    }
    final float cosine = -(dx * point.gx + dy * point.gy + dz * point.gz);
    return DirectLight.weight(
        sample.density, scene.lights.density(hit.triangle, hit.distance * hit.distance, cosine));
  }

  private void add(final Vec3 radiance, final float r, final float g, final float b) {
    red += radiance.x() * r;
    green += radiance.y() * g;
    blue += radiance.z() * b;
  }
}
