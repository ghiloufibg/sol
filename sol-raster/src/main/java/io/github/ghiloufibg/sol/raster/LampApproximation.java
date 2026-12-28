package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Scene;
import java.util.Comparator;
import java.util.List;

/**
 * Replaces emissive surfaces, whose light only the path tracer can follow, by lamps at their
 * centre. Used for scenes without any other light, which would be dark otherwise.
 */
final class LampApproximation {

  private static final int MAX_LAMPS = 8;

  private LampApproximation() {}

  static List<Light> lightsOf(final Scene scene) {
    if (!scene.lights().isEmpty()) {
      return scene.lights();
    }
    return scene.instances().stream()
        .filter(instance -> instance.material() instanceof Material.Emissive)
        .map(LampApproximation::lamp)
        .sorted(
            Comparator.comparingDouble((Light.Point l) -> l.intensity().maxComponent()).reversed())
        .limit(MAX_LAMPS)
        .map(Light.class::cast)
        .toList();
  }

  private static Light.Point lamp(final Instance instance) {
    Vec3 orientedArea = Vec3.ZERO;
    Vec3 center = Vec3.ZERO;
    float area = 0;
    final int[] indices = instance.mesh().indices();
    for (int i = 0; i < indices.length; i += 3) {
      final Vec3 a = instance.transform().transformPoint(instance.mesh().position(indices[i]));
      final Vec3 b = instance.transform().transformPoint(instance.mesh().position(indices[i + 1]));
      final Vec3 c = instance.transform().transformPoint(instance.mesh().position(indices[i + 2]));
      final Vec3 cross = b.subtract(a).cross(c.subtract(a)).scale(0.5f);
      if (!cross.isFinite()) {
        continue;
      }
      orientedArea = orientedArea.add(cross);
      area += cross.length();
      center = center.add(a.add(b).add(c).scale(cross.length() / 3));
    }
    // Emits as much light as the surface: a flat one spreads it over half of the directions only.
    final float visible = Math.max(orientedArea.length() / 2, area / 4);
    final Vec3 middle = area > 0 ? center.scale(1 / area) : instance.bounds().center();
    // In front of a flat lamp, so that what it hangs from is not lit from a distance of zero.
    final Vec3 position =
        middle.add(orientedArea.scale(area > 0 ? (float) Math.sqrt(visible) / (2 * area) : 0));
    final Vec3 radiance = ((Material.Emissive) instance.material()).radiance();
    return new Light.Point(position, radiance.scale(visible));
  }
}
