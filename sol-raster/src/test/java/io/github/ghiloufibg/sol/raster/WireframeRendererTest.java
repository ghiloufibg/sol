package io.github.ghiloufibg.sol.raster;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class WireframeRendererTest {

  @Test
  void a_sphere_matches_its_golden_image() {
    final Camera camera = Camera.lookAt(new Vec3(1, 1.5f, 3), Vec3.ZERO, 0.8f);
    GoldenImages.assertMatches("wireframe-sphere", render(Shapes.sphere(1, 24, 12), camera));
  }

  @Test
  void lines_crossing_the_camera_plane_are_clipped() {
    final Camera camera = Camera.lookAt(Vec3.ZERO, new Vec3(0, -0.2f, -1), 1.2f);
    final Mesh floor =
        Shapes.grid(new Vec3(-5, -1, 5), new Vec3(10, 0, 0), new Vec3(0, 0, -10), 10, 10);
    GoldenImages.assertMatches("wireframe-floor-around-camera", render(floor, camera));
  }

  @Test
  void non_finite_vertices_draw_nothing() {
    final float[] positions = {Float.NaN, 0, 0, Float.NaN, 1, 0, 0, Float.NaN, 0};
    final Mesh mesh =
        new Mesh(positions, new float[9], new float[0], new float[0], new int[] {0, 1, 2});
    final PackedImage image = render(mesh, Camera.lookAt(new Vec3(0, 0, 3), Vec3.ZERO, 1));
    assertThat(Arrays.stream(image.pixels()).distinct().count()).isEqualTo(1);
  }

  private static PackedImage render(final Mesh mesh, final Camera camera) {
    final Scene scene =
        new Scene(
            new SceneNode.Geometry("mesh", mesh, Material.DEFAULT, false), Vec3.ZERO, Vec3.ZERO);
    final PackedImage image = new PackedImage(200, 150);
    WireframeRenderer.render(scene, camera, image);
    return image;
  }
}
