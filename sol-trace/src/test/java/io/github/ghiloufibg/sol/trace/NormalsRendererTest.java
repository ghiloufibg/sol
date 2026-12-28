package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.util.List;
import org.junit.jupiter.api.Test;

class NormalsRendererTest {

  @Test
  void a_sphere_and_a_mirrored_box_match_their_golden_image() {
    final Scene scene =
        scene(
            place(Shapes.sphere(1, 48, 24), Mat4.translation(new Vec3(-1.2f, 0, 0))),
            place(
                Shapes.box(new Vec3(1.4f, 1.4f, 1.4f)),
                Mat4.translation(new Vec3(1.2f, 0, 0)).multiply(Mat4.scaling(new Vec3(-1, 1, 1)))));
    final Camera camera = Camera.lookAt(new Vec3(0, 2, 5), Vec3.ZERO, 0.8f);
    final PackedImage image = new PackedImage(200, 120);
    try (WorkerPool pool = new WorkerPool(2)) {
      NormalsRenderer.render(pool, TraceScene.prepare(scene), camera, image);
    }
    GoldenImages.assertMatches("normals", image);
  }

  @Test
  void camera_rays_go_through_the_expected_points() {
    final Camera camera =
        Camera.lookAt(new Vec3(0, 0, 5), Vec3.ZERO, (float) StrictMath.toRadians(90));
    final CameraRays rays = new CameraRays(camera, 200, 100);
    final float[] direction = new float[3];
    rays.direction(100, 50, direction);
    assertDirection(direction, 0, 0);
    rays.direction(0, 0, direction);
    assertDirection(direction, -2, 1);
    rays.direction(200, 100, direction);
    assertDirection(direction, 2, -1);
  }

  private static void assertDirection(final float[] direction, final float x, final float y) {
    assertThat(direction[0]).isCloseTo(x, within(1e-5f));
    assertThat(direction[1]).isCloseTo(y, within(1e-5f));
    assertThat(direction[2]).isCloseTo(-1, within(1e-5f));
  }

  @Test
  void front_faces_stay_in_front_when_an_object_is_mirrored() {
    final TraceScene scene =
        TraceScene.prepare(scene(place(Shapes.box(Vec3.ONE), Mat4.scaling(new Vec3(-1, 1, 1)))));
    for (int t = 0; t < scene.triangleCount(); t++) {
      final Vec3 a = vertex(scene.positions, scene.indices[t * 3]);
      final Vec3 b = vertex(scene.positions, scene.indices[t * 3 + 1]);
      final Vec3 c = vertex(scene.positions, scene.indices[t * 3 + 2]);
      final Vec3 normal = vertex(scene.normals, scene.indices[t * 3]);
      assertThat(b.subtract(a).cross(c.subtract(a)).dot(normal)).isPositive();
    }
  }

  private static Vec3 vertex(final float[] values, final int i) {
    return new Vec3(values[i * 3], values[i * 3 + 1], values[i * 3 + 2]);
  }

  private static SceneNode place(final Mesh mesh, final Mat4 transform) {
    return new SceneNode.Group(
        "object",
        transform,
        List.of(new SceneNode.Geometry("mesh", mesh, Material.DEFAULT, false)));
  }

  private static Scene scene(final SceneNode... nodes) {
    return new Scene(
        new SceneNode.Group("root", Mat4.IDENTITY, List.of(nodes)), Vec3.ZERO, Vec3.ZERO);
  }
}
