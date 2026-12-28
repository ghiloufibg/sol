package io.github.ghiloufibg.sol.raster;

import static io.github.ghiloufibg.sol.raster.TestScenes.floor;
import static io.github.ghiloufibg.sol.raster.TestScenes.node;
import static io.github.ghiloufibg.sol.raster.TestScenes.scene;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.Shapes;
import org.junit.jupiter.api.Test;

class ShadowMapTest {

  private static final int SIZE = 512;

  @Test
  void a_lit_plane_never_shadows_itself() {
    final Scene plane = scene(Vec3.ZERO, node(floor(10, 1), Material.DEFAULT, Vec3.ZERO));
    for (final float slope : new float[] {0, 0.3f, 1, 2, 5, 10}) {
      final Vec3 direction = new Vec3(slope, -1, slope * 0.37f);
      final ShadowMap map = shadowMap(plane, direction);
      for (int i = 0; i < PixelBatch.CAPACITY; i++) {
        final float x = (i * 0.6180340f % 1 - 0.5f) * 9;
        final float z = (i * 0.7548777f % 1 - 0.5f) * 9;
        assertThat(visibility(map, x, z)).as("slope %s at %s, %s", slope, x, z).isEqualTo(1);
      }
    }
  }

  @Test
  void shadows_start_at_the_foot_of_the_object() {
    final Scene boxOnFloor =
        scene(
            Vec3.ZERO,
            node(floor(10, 1), Material.DEFAULT, Vec3.ZERO),
            node(Shapes.box(Vec3.splat(2)), Material.DEFAULT, new Vec3(0, 1, 0)));
    final ShadowMap map = shadowMap(boxOnFloor, new Vec3(1, -1, 0));
    // One texel covers about 3 cm. The box ends at x = 1 and its shadow at x = 3.
    assertThat(visibility(map, 1.12f, 0)).isZero();
    assertThat(visibility(map, 2.85f, 0)).isZero();
    assertThat(visibility(map, 3.15f, 0)).isEqualTo(1);
    assertThat(visibility(map, -1.1f, 0)).isEqualTo(1);
    assertThat(visibility(map, 3, 0)).isStrictlyBetween(0f, 1f);
  }

  private static ShadowMap shadowMap(final Scene scene, final Vec3 direction) {
    try (WorkerPool pool = new WorkerPool(1)) {
      return ShadowMap.render(
          RasterScene.prepare(scene),
          new Light.Directional(direction.normalize(), Vec3.ONE),
          SIZE,
          new ScalarKernels(),
          pool);
    }
  }

  private static float visibility(final ShadowMap map, final float x, final float z) {
    final PixelBatch batch = new PixelBatch();
    batch.count = 1;
    batch.px[0] = x;
    batch.pz[0] = z;
    batch.gy[0] = 1;
    // A normal map must not influence shadows.
    batch.nx[0] = 1;
    map.apply(batch, new ScalarKernels());
    return batch.visibility[0];
  }
}
