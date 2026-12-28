package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Needs the files fetched by scripts/download-models.sh: run with {@code -Pmodels}. */
@Tag("models")
class SampleModelsTest {

  private static final Path MODELS = Path.of("..", "models");

  @Test
  void plain_and_textured_boxes() {
    check("Box");
    check("BoxTextured");
  }

  @Test
  void duck() {
    check("Duck");
  }

  @Test
  void avocado() {
    check("Avocado");
  }

  @Test
  void damaged_helmet() {
    check("DamagedHelmet");
  }

  @Test
  void lantern() {
    check("Lantern");
  }

  @Test
  void normal_maps_match_real_geometry() {
    check("NormalTangentTest");
  }

  @Test
  void metals_and_roughness() {
    check("MetalRoughSpheres");
  }

  private static void check(final String name) {
    final Scene scene = SceneLoader.load(MODELS.resolve(name + ".glb"));
    final Camera camera =
        scene.cameras().stream().findFirst().orElseGet(() -> Camera.framing(scene.bounds(), 0.7f));
    GoldenImages.assertMatches("model-" + name, TestScenes.render(scene, camera));
  }
}
