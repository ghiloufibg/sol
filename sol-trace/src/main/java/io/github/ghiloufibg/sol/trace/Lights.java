package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Light;
import java.util.Arrays;
import java.util.List;

/** Everything that can be aimed at: emissive triangles, chosen by their power, and other lights. */
final class Lights {

  /** Lights without surface, which paths can never run into. */
  final Light[] withoutSurface;

  private final int[] triangles;
  private final float[] cumulative;

  /** Probability per unit of area of choosing a point, for every triangle of the scene. */
  private final float[] densities;

  Lights(final TraceScene scene, final List<Light> lights) {
    this.withoutSurface = lights.toArray(Light[]::new);
    this.densities = new float[scene.triangleCount()];
    final int[] candidates = new int[scene.triangleCount()];
    final double[] powers = new double[scene.triangleCount()];
    int count = 0;
    double total = 0;
    for (int t = 0; t < scene.triangleCount(); t++) {
      final float radiance = scene.materials[scene.materialOf[t]].emission().maxComponent();
      final double power = radiance * area(scene, t);
      if (power > 0 && Double.isFinite(power)) {
        candidates[count] = t;
        powers[count++] = power;
        total += power;
      }
    }
    this.triangles = Arrays.copyOf(candidates, count);
    this.cumulative = new float[count];
    double sum = 0;
    for (int i = 0; i < count; i++) {
      sum += powers[i];
      cumulative[i] = (float) (sum / total);
      densities[triangles[i]] = (float) (powers[i] / total / area(scene, triangles[i]));
    }
  }

  private static double area(final TraceScene scene, final int triangle) {
    final Vec3 a = scene.position(scene.indices[triangle * 3]);
    final Vec3 b = scene.position(scene.indices[triangle * 3 + 1]);
    final Vec3 c = scene.position(scene.indices[triangle * 3 + 2]);
    return 0.5 * b.subtract(a).cross(c.subtract(a)).length();
  }

  boolean haveSurfaces() {
    return triangles.length > 0;
  }

  /** Chooses a triangle from a uniform number in {@code [0, 1)}. */
  int choose(final float random) {
    int low = 0;
    int high = triangles.length - 1;
    while (low < high) {
      final int middle = (low + high) >>> 1;
      if (random < cumulative[middle]) {
        high = middle;
      } else {
        low = middle + 1;
      }
    }
    return triangles[low];
  }

  /**
   * Probability per unit of solid angle of aiming at a point.
   *
   * @param cosine between the normal of the light and the direction to the viewer
   */
  float density(final int triangle, final float squaredDistance, final float cosine) {
    return densities[triangle] * squaredDistance / cosine;
  }

  float areaDensity(final int triangle) {
    return densities[triangle];
  }
}
