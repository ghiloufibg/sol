package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Rng;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Light;

/** Aims at the lights from a surface. Holds the memory needed, for one thread. */
final class DirectLight {

  private final TraceScene scene;
  private final Bsdf bsdf;
  private final LightSampling sampling;
  private final Hit shadow = new Hit();
  private final BsdfSample towards = new BsdfSample();

  /** Light found by the last call, as it leaves the surface towards the viewer. */
  float red;

  float green;
  float blue;
  private int rays;

  DirectLight(final TraceScene scene, final Bsdf bsdf, final LightSampling sampling) {
    this.scene = scene;
    this.bsdf = bsdf;
    this.sampling = sampling;
  }

  /** Returns the number of rays used. */
  int gather(final SurfacePoint point, final Rng rng) {
    red = 0;
    green = 0;
    blue = 0;
    rays = 0;
    if (point.material.kind() == SurfaceMaterial.Kind.GLASS) {
      return rays;
    }
    for (final Light light : scene.lights.withoutSurface) {
      switch (light) {
        case final Light.Directional sun -> addSun(point, sun);
        case final Light.Point lamp -> addLamp(point, lamp);
      }
    }
    if (sampling != LightSampling.SURFACES && scene.lights.haveSurfaces()) {
      addSurface(point, rng);
    }
    return rays;
  }

  private void addLamp(final SurfacePoint point, final Light.Point lamp) {
    final float x = lamp.position().x() - point.px;
    final float y = lamp.position().y() - point.py;
    final float z = lamp.position().z() - point.pz;
    final float squared = x * x + y * y + z * z;
    if (squared > 0) {
      final float inverse = 1 / (float) Math.sqrt(squared);
      if (aim(point, x * inverse, y * inverse, z * inverse)
          && isVisible(point, lamp.position().x(), lamp.position().y(), lamp.position().z())) {
        add(lamp.intensity(), 1 / squared);
      }
    }
  }

  private void addSun(final SurfacePoint point, final Light.Directional sun) {
    final float x = -sun.direction().x();
    final float y = -sun.direction().y();
    final float z = -sun.direction().z();
    if (aim(point, x, y, z) && isClear(point, x, y, z)) {
      add(sun.irradiance(), 1);
    }
  }

  private void addSurface(final SurfacePoint point, final Rng rng) {
    final int triangle = scene.lights.choose(rng.nextFloat());
    // A uniform point of the triangle.
    final float root = (float) Math.sqrt(rng.nextFloat());
    final float b = root * rng.nextFloat();
    final float a = 1 - root;
    final float lx = scene.pointOf(triangle, a, b, 0);
    final float ly = scene.pointOf(triangle, a, b, 1);
    final float lz = scene.pointOf(triangle, a, b, 2);
    float x = lx - point.px;
    float y = ly - point.py;
    float z = lz - point.pz;
    final float squared = x * x + y * y + z * z;
    if (!(squared > 0)) {
      return;
    }
    final float inverse = 1 / (float) Math.sqrt(squared);
    x *= inverse;
    y *= inverse;
    z *= inverse;
    final float nx = scene.faceNormals[triangle * 3];
    final float ny = scene.faceNormals[triangle * 3 + 1];
    final float nz = scene.faceNormals[triangle * 3 + 2];
    final float cosine = -(x * nx + y * ny + z * nz);
    if (cosine > 0
        && aim(point, x, y, z)
        && isVisible(
            point, RayOffset.move(lx, nx), RayOffset.move(ly, ny), RayOffset.move(lz, nz))) {
      final float density = scene.lights.density(triangle, squared, cosine);
      final float weight =
          sampling == LightSampling.COMBINED ? weight(density, towards.density) : 1;
      add(scene.materials[scene.materialOf[triangle]].emission(), weight / density);
    }
  }

  /** Evaluates the material for a world direction; false when no light can come from there. */
  private boolean aim(final SurfacePoint point, final float x, final float y, final float z) {
    if (x * point.gx + y * point.gy + z * point.gz <= 0) {
      return false;
    }
    point.toLocal(x, y, z, towards);
    return bsdf.evaluate(point, towards);
  }

  private boolean isClear(final SurfacePoint point, final float x, final float y, final float z) {
    rays++;
    return !scene.intersector.isBlocked(
        RayOffset.move(point.px, point.gx),
        RayOffset.move(point.py, point.gy),
        RayOffset.move(point.pz, point.gz),
        x,
        y,
        z,
        Float.MAX_VALUE,
        shadow);
  }

  private boolean isVisible(final SurfacePoint point, final float x, final float y, final float z) {
    rays++;
    final float ox = RayOffset.move(point.px, point.gx);
    final float oy = RayOffset.move(point.py, point.gy);
    final float oz = RayOffset.move(point.pz, point.gz);
    return !scene.intersector.isBlocked(ox, oy, oz, x - ox, y - oy, z - oz, 1, shadow);
  }

  private void add(final Vec3 light, final float scale) {
    red += light.x() * towards.red * scale;
    green += light.y() * towards.green * scale;
    blue += light.z() * towards.blue * scale;
  }

  /**
   * Share given to a strategy that found a direction with some density, when another one could have
   * found it too (E. Veach's power heuristic). The shares of both strategies add up to 1.
   */
  static float weight(final float density, final float otherDensity) {
    // Ratios instead of squares, which could overflow.
    final float ratio = otherDensity / density;
    return 1 / (1 + ratio * ratio);
  }
}
