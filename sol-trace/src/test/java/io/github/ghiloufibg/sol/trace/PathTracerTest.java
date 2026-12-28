package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolRenderException;
import io.github.ghiloufibg.sol.core.ToneMapping;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PathTracerTest {

  private static final Camera CAMERA = Camera.lookAt(new Vec3(0, 0, 4), Vec3.ZERO, 0.7f);

  @Test
  void a_white_object_disappears_in_a_white_furnace() {
    // All the light that arrives leaves again, so the object cannot be seen.
    final Material white = Material.Diffuse.of(Vec3.ONE);
    for (final Mesh mesh :
        List.of(Shapes.box(new Vec3(1, 1.4f, 1)), Shapes.faceted(Shapes.sphere(1, 24, 12)))) {
      final LinearImage image =
          render(furnace(mesh, white, Vec3.ONE), CAMERA, 32, 256, PathSettings.DEFAULT, 2);
      // Convex objects reflect each path once: not even noise is left.
      for (final float value : image.data()) {
        assertThat(value).isCloseTo(1, within(1e-5f));
      }
    }
  }

  @Test
  void light_bouncing_between_white_walls_is_not_lost() {
    // An open box sees itself: this exercises long paths and Russian roulette.
    final Material white = Material.Diffuse.of(Vec3.ONE);
    final Scene scene = furnace(openBox(), white, Vec3.splat(0.5f));
    final LinearImage image = render(scene, CAMERA, 32, 512, PathSettings.DEFAULT, 2);
    assertThat(average(image)).isCloseTo(0.5, within(3e-3));
  }

  @Test
  void grey_walls_absorb_the_expected_share() {
    // On a convex object, each path meets the surface once.
    final Material grey = Material.Diffuse.of(Vec3.splat(0.3f));
    final Scene scene = furnace(Shapes.box(new Vec3(9, 9, 0.1f)), grey, Vec3.splat(2));
    final LinearImage image = render(scene, CAMERA, 8, 16, PathSettings.DEFAULT, 1);
    for (final float value : image.data()) {
      assertThat(value).isCloseTo(0.6f, within(1e-5f));
    }
  }

  @Test
  void the_image_does_not_depend_on_threads_nor_on_steps() {
    final Scene scene = SceneLoader.load(Path.of("../scenes/cornell-box.gltf"));
    final LinearImage expected =
        render(scene, scene.cameras().getFirst(), 48, 8, PathSettings.DEFAULT, 1);
    final Accumulation steps = new Accumulation(48, 48);
    try (WorkerPool pool = new WorkerPool(4)) {
      final PathTracer tracer =
          new PathTracer(pool, TraceScene.prepare(scene), PathSettings.DEFAULT);
      tracer.render(scene.cameras().getFirst(), steps, 3);
      tracer.render(scene.cameras().getFirst(), steps, 5);
    }
    final LinearImage image = new LinearImage(48, 48);
    steps.resolve(image);
    assertThat(image.data()).isEqualTo(expected.data());
    assertThat(steps.samples()).isEqualTo(8);
    final LinearImage otherNoise =
        render(scene, scene.cameras().getFirst(), 48, 8, new PathSettings(1), 4);
    assertThat(otherNoise.data()).isNotEqualTo(expected.data());
  }

  @Test
  void the_cornell_box_matches_its_golden_image() {
    final Scene scene = SceneLoader.load(Path.of("../scenes/cornell-box.gltf"));
    final LinearImage image =
        render(scene, scene.cameras().getFirst(), 96, 64, PathSettings.DEFAULT, 4);
    for (final float value : image.data()) {
      assertThat(value).isFinite().isNotNegative();
    }
    final PackedImage packed = new PackedImage(96, 96);
    ToneMapping.CLAMP.apply(image, 1, packed);
    GoldenImages.assertMatches("cornell-box", packed);
  }

  @Test
  void lights_shine_from_their_front_side_only() {
    final Mesh quad = Shapes.quad(new Vec3(-5, -5, 0), new Vec3(10, 0, 0), new Vec3(0, 10, 0));
    final Scene scene = furnace(quad, new Material.Emissive(new Vec3(3, 2, 1)), Vec3.ONE);
    final Camera behind = Camera.lookAt(new Vec3(0, 0, -4), Vec3.ZERO, 0.7f);
    assertThat(render(scene, CAMERA, 1, 1, PathSettings.DEFAULT, 1).data())
        .containsExactly(3, 2, 1);
    assertThat(render(scene, behind, 1, 1, PathSettings.DEFAULT, 1).data())
        .containsExactly(0, 0, 0);
  }

  @Test
  void invalid_requests_are_rejected() {
    assertThatThrownBy(() -> new Accumulation(0, 5)).isInstanceOf(SolRenderException.class);
    assertThatThrownBy(() -> new Accumulation(4, 4).resolve(new LinearImage(5, 4)))
        .isInstanceOf(SolRenderException.class);
    assertThatThrownBy(
            () ->
                render(
                    furnace(openBox(), Material.DEFAULT, Vec3.ONE),
                    CAMERA,
                    4,
                    0,
                    PathSettings.DEFAULT,
                    1))
        .isInstanceOf(SolRenderException.class);
  }

  private static Mesh openBox() {
    final Mesh box = Shapes.box(new Vec3(1.6f, 1.6f, 1.6f));
    final int[] indices = new int[box.indices().length - 6];
    int kept = 0;
    for (int t = 0; t < box.triangleCount(); t++) {
      if (box.normal(box.indices()[t * 3]).z() < 0.5f) {
        System.arraycopy(box.indices(), t * 3, indices, kept, 3);
        kept += 3;
      }
    }
    return new Mesh(box.positions(), box.normals(), box.uvs(), new float[0], indices);
  }

  static double average(final LinearImage image) {
    double sum = 0;
    for (final float value : image.data()) {
      sum += value;
    }
    return sum / image.data().length;
  }

  static Scene furnace(final Mesh mesh, final Material material, final Vec3 light) {
    return new Scene(
        new SceneNode.Group(
            "furnace",
            Mat4.IDENTITY,
            List.of(new SceneNode.Geometry("object", mesh, material, false))),
        light,
        Vec3.ZERO);
  }

  static LinearImage render(
      final Scene scene,
      final Camera camera,
      final int size,
      final int samples,
      final PathSettings settings,
      final int threads) {
    final Accumulation accumulation = new Accumulation(size, size);
    try (WorkerPool pool = new WorkerPool(threads)) {
      new PathTracer(pool, TraceScene.prepare(scene), settings)
          .render(camera, accumulation, samples);
    }
    final LinearImage image = new LinearImage(size, size);
    accumulation.resolve(image);
    return image;
  }
}
