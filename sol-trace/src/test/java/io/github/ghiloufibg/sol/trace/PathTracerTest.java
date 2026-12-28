package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.sun.management.ThreadMXBean;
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
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.lang.management.ManagementFactory;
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
        render(scene, scene.cameras().getFirst(), 48, 8, PathSettings.DEFAULT.withSeed(1), 4);
    assertThat(otherNoise.data()).isNotEqualTo(expected.data());
  }

  @Test
  void every_scene_matches_its_golden_image() {
    final PathSettings surfaces = PathSettings.DEFAULT.withLightSampling(LightSampling.SURFACES);
    assertMatches("cornell-box", "cornell-box", 64, surfaces);
    assertMatches("cornell-box", "cornell-box-combined", 32, PathSettings.DEFAULT);
    assertMatches("cornell-metal", "cornell-metal", 32, PathSettings.DEFAULT);
    assertMatches("cornell-glass", "cornell-glass", 32, PathSettings.DEFAULT);
    assertMatches("mis-plates", "mis-plates", 32, PathSettings.DEFAULT);
  }

  private static void assertMatches(
      final String file, final String golden, final int samples, final PathSettings settings) {
    final Scene scene = SceneLoader.load(Path.of("../scenes", file + ".gltf"));
    final LinearImage image = render(scene, scene.cameras().getFirst(), 96, samples, settings, 4);
    for (final float value : image.data()) {
      assertThat(value).isFinite().isNotNegative();
    }
    final PackedImage packed = new PackedImage(96, 96);
    ToneMapping.CLAMP.apply(image, 1, packed);
    GoldenImages.assertMatches(golden, packed);
  }

  @Test
  void white_metal_and_glass_disappear_in_a_white_furnace() {
    final Mesh ball = Shapes.faceted(Shapes.sphere(1, 24, 12));
    for (final float roughness : new float[] {0, 0.2f, 0.5f, 0.8f, 1}) {
      final Scene scene = furnace(ball, Material.Metal.of(Vec3.ONE, roughness), Vec3.ONE);
      final LinearImage image = render(scene, CAMERA, 32, 256, PathSettings.DEFAULT, 4);
      assertThat(average(image)).as("roughness %s", roughness).isCloseTo(1, within(2e-3));
    }
    final Scene glass = furnace(ball, new Material.Glass(1.5f), Vec3.ONE);
    assertThat(average(render(glass, CAMERA, 32, 256, PathSettings.DEFAULT, 4)))
        .isCloseTo(1, within(2e-3));
  }

  @Test
  void lamps_and_sunlight_give_the_expected_light() {
    final Mesh wall = Shapes.quad(new Vec3(-5, -5, 0), new Vec3(10, 0, 0), new Vec3(0, 10, 0));
    final Scene dark = furnace(wall, Material.Diffuse.of(Vec3.splat(0.5f)), Vec3.ZERO);
    final Scene sunny =
        dark.with(List.of(light(new Light.Directional(new Vec3(0, -0.6f, -0.8f), Vec3.splat(3)))));
    final Camera close = Camera.lookAt(new Vec3(0, 0, 1), Vec3.ZERO, 0.001f);
    // Albedo / π × irradiance × cosine.
    assertThat(average(render(sunny, close, 2, 1, PathSettings.DEFAULT, 1)))
        .isCloseTo(0.5 / Math.PI * 3 * 0.8, within(1e-4));
    final Scene lamp = dark.with(List.of(light(new Light.Point(new Vec3(0, 0, 2), Vec3.splat(8)))));
    assertThat(average(render(lamp, close, 2, 1, PathSettings.DEFAULT, 1)))
        .isCloseTo(0.5 / Math.PI * 8 / 4, within(1e-4));
    final Scene shaded =
        sunny.with(
            List.of(
                new SceneNode.Geometry(
                    "shade",
                    Shapes.quad(new Vec3(-1, 0.5f, 1.5f), new Vec3(2, 0, 0), new Vec3(0, 2, 0)),
                    Material.Diffuse.of(Vec3.ZERO),
                    true)));
    assertThat(average(render(shaded, close, 2, 1, PathSettings.DEFAULT, 1))).isZero();
  }

  private static SceneNode light(final Light light) {
    return new SceneNode.LightSource("light", light);
  }

  @Test
  void a_lens_blurs_what_is_out_of_focus() {
    // A black wall with a white background behind its edge.
    final Mesh wall = Shapes.quad(new Vec3(-5, -5, 0), new Vec3(5, 0, 0), new Vec3(0, 10, 0));
    final Scene scene = furnace(wall, Material.Diffuse.of(Vec3.ZERO), Vec3.ONE);
    assertThat(greyPixels(scene, CAMERA.withLens(0.5f, 4))).isLessThanOrEqualTo(32);
    assertThat(greyPixels(scene, CAMERA.withLens(0.5f, 2))).isGreaterThan(4 * 32);
    assertThat(greyPixels(scene, CAMERA.withLens(0, 2))).isLessThanOrEqualTo(32);
  }

  private static int greyPixels(final Scene scene, final Camera camera) {
    final LinearImage image = render(scene, camera, 32, 64, PathSettings.DEFAULT, 2);
    int count = 0;
    for (int y = 0; y < 32; y++) {
      for (int x = 0; x < 32; x++) {
        final float value = image.get(x, y, 0);
        count += value > 0 && value < 1 ? 1 : 0;
      }
    }
    return count;
  }

  @Test
  void aiming_covers_all_lights_in_proportion_to_their_power() {
    final Scene scene = SceneLoader.load(Path.of("../scenes/mis-plates.gltf"));
    final TraceScene prepared = TraceScene.prepare(scene);
    double sum = 0;
    for (int t = 0; t < prepared.triangleCount(); t++) {
      final Vec3 a = prepared.position(prepared.indices[t * 3]);
      final Vec3 b = prepared.position(prepared.indices[t * 3 + 1]);
      final Vec3 c = prepared.position(prepared.indices[t * 3 + 2]);
      final double area = 0.5 * b.subtract(a).cross(c.subtract(a)).length();
      final double probability = prepared.lights.areaDensity(t) * area;
      final boolean isLight = prepared.materials[prepared.materialOf[t]].emission().x() > 0;
      assertThat(probability > 0).isEqualTo(isLight);
      sum += probability;
    }
    assertThat(sum).isCloseTo(1, within(1e-5));
    for (final float random : new float[] {0, 0.3f, 0.99999994f}) {
      assertThat(prepared.lights.areaDensity(prepared.lights.choose(random))).isPositive();
    }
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
  void tracing_allocates_almost_nothing() {
    final Scene scene = SceneLoader.load(Path.of("../scenes/cornell-glass.gltf"));
    final Accumulation target = new Accumulation(64, 64);
    try (WorkerPool pool = new WorkerPool(1)) {
      final PathTracer tracer =
          new PathTracer(pool, TraceScene.prepare(scene), PathSettings.DEFAULT);
      // Vectors are objects until the compiler has optimised the code using them.
      long perSample = Long.MAX_VALUE;
      for (int attempt = 0; attempt < 60 && perSample > 0; attempt++) {
        final long before = allocated();
        tracer.render(scene.cameras().getFirst(), target, 8);
        perSample = (allocated() - before) / (64 * 64 * 8);
      }
      assertThat(perSample).isZero();
      assertThat(tracer.rays()).isGreaterThan(64 * 64 * 8);
    }
  }

  private static long allocated() {
    return ((ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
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
