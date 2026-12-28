package io.github.ghiloufibg.sol.raster;

import static io.github.ghiloufibg.sol.raster.TestScenes.checkerboard;
import static io.github.ghiloufibg.sol.raster.TestScenes.floor;
import static io.github.ghiloufibg.sol.raster.TestScenes.lamp;
import static io.github.ghiloufibg.sol.raster.TestScenes.node;
import static io.github.ghiloufibg.sol.raster.TestScenes.render;
import static io.github.ghiloufibg.sol.raster.TestScenes.scene;
import static io.github.ghiloufibg.sol.raster.TestScenes.sun;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.sun.management.ThreadMXBean;
import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolRenderException;
import io.github.ghiloufibg.sol.core.Srgb;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import io.github.ghiloufibg.sol.scene.Texture;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RasterizerTest {

  private static final int SKY =
      Srgb.pack(TestScenes.SKY.x(), TestScenes.SKY.y(), TestScenes.SKY.z());
  private static final Vec3 DIM = Vec3.splat(0.15f);

  @Test
  void the_nearest_surface_wins_when_triangles_intersect() {
    final Mesh box = Shapes.box(new Vec3(2, 0.7f, 0.7f));
    final SceneNode turned =
        new SceneNode.Group(
            "turned",
            Mat4.rotation(Quaternion.rotation(new Vec3(0.2f, 1, 0.1f), 1.3f)),
            List.of(
                new SceneNode.Geometry(
                    "b", box, Material.Diffuse.of(new Vec3(0.2f, 0.7f, 0.3f)), false)));
    final Scene scene =
        scene(
            DIM,
            node(box, Material.Diffuse.of(new Vec3(0.8f, 0.3f, 0.2f)), Vec3.ZERO),
            turned,
            sun(new Vec3(-1, -2, -1.5f)));
    final Camera camera = Camera.lookAt(new Vec3(1, 2, 3), Vec3.ZERO, 0.8f);
    GoldenImages.assertMatches("intersecting-boxes", render(scene, camera));
  }

  @Test
  void a_receding_checkerboard_has_straight_lines_and_no_shimmer() {
    final Scene scene =
        scene(
            Vec3.ONE,
            node(floor(80, 40), Material.Diffuse.textured(checkerboard(64, 2)), Vec3.ZERO));
    final Camera camera =
        Camera.lookAt(new Vec3(0.3f, 1.2f, 3), new Vec3(0, 0.6f, 0), 1).withClipping(0.1f, 500);
    GoldenImages.assertMatches("perspective-checkerboard", render(scene, camera));
  }

  @Test
  void every_mipmap_level_can_be_seen() {
    final PackedImage[] colors = new PackedImage[1];
    final Texture texture = checkerboard(64, 8);
    final MipChain chain = MipChain.ofColors(texture);
    colors[0] = new PackedImage(128, 64, new int[128 * 64]);
    int x = 0;
    for (int i = 0; i < chain.levelCount(); i++) {
      final PackedImage level = chain.level(i);
      for (int y = 0; y < level.height(); y++) {
        System.arraycopy(
            level.pixels(), y * level.width(), colors[0].pixels(), y * 128 + x, level.width());
      }
      x += level.width();
    }
    assertThat(chain.levelCount()).isEqualTo(7);
    GoldenImages.assertMatches("mipmap-levels", colors[0]);
  }

  @Test
  void odd_texture_sizes_keep_their_average_colour() {
    final PackedImage image = new PackedImage(5, 3);
    Arrays.fill(image.pixels(), 0xFF336699);
    final MipChain chain = MipChain.ofColors(new Texture("odd", image, Wrap.REPEAT, Wrap.REPEAT));
    assertThat(chain.levelCount()).isEqualTo(3);
    assertThat(chain.level(2).get(0, 0)).isEqualTo(0xFF336699);
  }

  @Test
  void textures_wrap_in_three_ways() {
    final PackedImage arrow = new PackedImage(8, 8);
    for (int i = 0; i < 64; i++) {
      final int x = i % 8;
      final int y = i / 8;
      arrow.pixels()[i] = x < y ? 0xFFE0A030 : x == 7 ? 0xFF3050C0 : 0xFF303030;
    }
    final SceneNode[] nodes = new SceneNode[3];
    for (final Wrap wrap : Wrap.values()) {
      final Material material = Material.Diffuse.textured(new Texture("arrow", arrow, wrap, wrap));
      final Mesh floor = floor(2, 3);
      nodes[wrap.ordinal()] = node(floor, material, new Vec3(wrap.ordinal() * 2.1f - 2.1f, 0, 0));
    }
    final Camera camera = Camera.lookAt(new Vec3(0, 6, 0), Vec3.ZERO, 0.8f);
    GoldenImages.assertMatches("wrap-modes", render(scene(Vec3.ONE, nodes), camera));
  }

  @Test
  void lights_shadows_and_materials_match_the_golden_image() {
    GoldenImages.assertMatches(
        "showcase", render(TestScenes.showcase(), TestScenes.showcaseCamera()));
  }

  @Test
  void a_point_light_fades_with_distance() {
    final Scene scene =
        scene(
            Vec3.ZERO,
            node(floor(6, 1), Material.DEFAULT, Vec3.ZERO),
            lamp(new Vec3(-1, 0.6f, 0), new Vec3(2, 1.5f, 1)),
            lamp(new Vec3(1.2f, 1.2f, 0.4f), new Vec3(0.5f, 1, 3)));
    final Camera camera = Camera.lookAt(new Vec3(0, 3, 4), Vec3.ZERO, 0.8f);
    GoldenImages.assertMatches("point-lights", render(scene, camera));
  }

  @Test
  void a_normal_map_gives_relief_to_a_flat_surface() {
    final Material material =
        new Material.Diffuse(Vec3.splat(0.6f), Texture.WHITE, TestScenes.bumps(128, 4), 0.04f, 80);
    final Scene scene =
        scene(DIM, node(floor(3, 1), material, Vec3.ZERO), sun(new Vec3(-1, -0.6f, -0.3f)));
    final Camera camera = Camera.lookAt(new Vec3(0, 3, 2.5f), Vec3.ZERO, 0.8f);
    GoldenImages.assertMatches("normal-map", render(scene, camera));
  }

  @Test
  void the_inside_of_an_object_is_drawn_only_when_double_sided() {
    final Camera inside = Camera.lookAt(new Vec3(0.1f, 0, 0.1f), new Vec3(1, 0.4f, -1), 1.2f);
    final Mesh box = Shapes.box(Vec3.splat(2));
    final PackedImage culled =
        render(scene(Vec3.ONE, node(box, Material.DEFAULT, Vec3.ZERO)), inside);
    assertThat(culled.pixels()).containsOnly(SKY);

    final Scene doubleSided =
        scene(Vec3.ONE, new SceneNode.Geometry("room", box, Material.DEFAULT, true));
    assertThat(render(doubleSided, inside).pixels()).doesNotContain(SKY);
  }

  @Test
  void mirrored_objects_keep_their_front_faces() {
    final SceneNode sphere =
        new SceneNode.Geometry("s", Shapes.sphere(1, 24, 12), Material.DEFAULT, false);
    final SceneNode mirrored =
        new SceneNode.Group("m", Mat4.scaling(new Vec3(-1, 1, 1)), List.of(sphere));
    final Camera camera = Camera.lookAt(new Vec3(0, 0, 4), Vec3.ZERO, 0.8f);
    final PackedImage image = render(scene(DIM, mirrored, sun(new Vec3(0, 0, -1))), camera);
    // Lit by a light next to the camera: the centre must be bright, so its normal points outwards.
    assertThat(image.get(160, 120) & 0xFF).isGreaterThan(150);
  }

  @Test
  void unusable_triangles_are_skipped() {
    final float[] positions = {
      0, 0, 0, 1, 0, 0, 2, 0, 0, Float.NaN, 0, 0, 0, Float.POSITIVE_INFINITY, 0, 1e30f, 0, 0
    };
    final int[] indices = {0, 1, 2, 0, 0, 0, 0, 1, 3, 1, 2, 4, 0, 1, 5};
    final Mesh mesh = new Mesh(positions, new float[18], new float[0], new float[0], indices);
    final Scene scene =
        scene(Vec3.ONE, new SceneNode.Geometry("bad", mesh, Material.DEFAULT, true));
    final Camera camera = Camera.lookAt(new Vec3(0, 1, 4), Vec3.ZERO, 1);
    assertThat(render(scene, camera).pixels()).containsOnly(SKY);
  }

  @Test
  void emissive_surfaces_light_scenes_without_other_lights() {
    final SceneNode wall =
        node(
            Shapes.quad(new Vec3(-5, -5, 0), new Vec3(10, 0, 0), new Vec3(0, 10, 0)),
            Material.Diffuse.of(Vec3.ONE),
            Vec3.ZERO);
    final SceneNode lamp =
        node(Shapes.box(Vec3.splat(0.2f)), new Material.Emissive(Vec3.splat(9)), new Vec3(0, 0, 2));
    final SceneNode sun =
        new SceneNode.LightSource(
            "sun", new Light.Directional(new Vec3(0, 0, -1), Vec3.splat(0.5f)));
    assertThat(RasterScene.prepare(scene(Vec3.ZERO, wall)).lights()).isEmpty();
    assertThat(RasterScene.prepare(scene(Vec3.ZERO, wall, lamp)).lights())
        .singleElement()
        .isInstanceOfSatisfying(
            Light.Point.class,
            light -> {
              assertThat(light.position().subtract(new Vec3(0, 0, 2)).length()).isLessThan(1e-4f);
              assertThat(light.intensity().x()).isCloseTo(9 * 6 * 0.04f / 4, within(1e-4f));
            });
    assertThat(RasterScene.prepare(scene(Vec3.ZERO, wall, lamp, sun)).lights())
        .singleElement()
        .isInstanceOf(Light.Directional.class);
  }

  @Test
  void nodes_can_be_hidden() {
    final SceneNode gem =
        new SceneNode.Group(
            "gem", Mat4.IDENTITY, List.of(node(Shapes.box(Vec3.ONE), Material.DEFAULT, Vec3.ZERO)));
    final RasterScene complete = RasterScene.prepare(scene(Vec3.ONE, gem));
    final Camera camera = Camera.lookAt(new Vec3(0, 0, 4), Vec3.ZERO, 1);
    final PackedImage image = new PackedImage(64, 64);
    try (WorkerPool pool = new WorkerPool(1)) {
      final Rasterizer rasterizer = new Rasterizer(pool, RasterSettings.DEFAULT);
      rasterizer.render(complete, camera, image);
      assertThat(image.get(32, 32)).isNotEqualTo(SKY);
      rasterizer.render(complete.without(Set.of("gem")), camera, image);
      assertThat(image.pixels()).containsOnly(SKY);
    }
  }

  @Test
  void an_empty_scene_shows_the_background() {
    final Camera camera = Camera.lookAt(new Vec3(0, 0, 4), Vec3.ZERO, 1);
    assertThat(render(scene(Vec3.ONE, sun(new Vec3(0, -1, 0))), camera).pixels()).containsOnly(SKY);
  }

  @Test
  void the_number_of_threads_does_not_change_the_image() {
    final PackedImage expected =
        render(TestScenes.showcase(), TestScenes.showcaseCamera(), 1, 500, 370);
    for (final int threads : new int[] {2, 3, 8}) {
      final PackedImage actual =
          render(TestScenes.showcase(), TestScenes.showcaseCamera(), threads, 500, 370);
      assertThat(actual.pixels()).isEqualTo(expected.pixels());
    }
  }

  @Test
  void vector_and_scalar_code_give_the_same_image() {
    final Camera near = Camera.lookAt(new Vec3(-1.2f, 1.1f, 1.3f), new Vec3(0, 0.5f, 0), 1.2f);
    for (final Camera camera : List.of(TestScenes.showcaseCamera(), near)) {
      final PackedImage scalar =
          render(
              TestScenes.showcase(),
              camera,
              2,
              501,
              373,
              RasterSettings.DEFAULT.withVectorized(false));
      final PackedImage vector = render(TestScenes.showcase(), camera, 2, 501, 373);
      assertThat(vector.pixels()).isEqualTo(scalar.pixels());
    }
  }

  @Test
  void drawing_a_frame_allocates_almost_nothing() {
    // Less than one byte per pixel: a few small objects per frame and per tile.
    final int limit = 640 * 480;
    assertThat(allocationAfter(3, false)).isLessThan(limit);
    // Vectors are objects until the just-in-time compiler has optimized the loops.
    long allocated = Long.MAX_VALUE;
    for (int frames = 50; allocated >= limit && frames <= 1600; frames *= 2) {
      allocated = allocationAfter(frames, true);
    }
    assertThat(allocated).isLessThan(limit);
  }

  private static long allocationAfter(final int frames, final boolean vectorized) {
    final RasterScene scene = RasterScene.prepare(TestScenes.showcase());
    final PackedImage image = new PackedImage(640, 480);
    final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    try (WorkerPool pool = new WorkerPool(1)) {
      final Rasterizer rasterizer =
          new Rasterizer(
              pool, RasterSettings.DEFAULT.withShadowMapSize(256).withVectorized(vectorized));
      for (int i = 0; i < frames; i++) {
        rasterizer.render(scene, TestScenes.showcaseCamera(), image);
      }
      final long before = threads.getCurrentThreadAllocatedBytes();
      rasterizer.render(scene, TestScenes.showcaseCamera(), image);
      return threads.getCurrentThreadAllocatedBytes() - before;
    }
  }

  @Test
  void invalid_settings_and_sizes_are_rejected() {
    assertThatThrownBy(() -> RasterSettings.DEFAULT.withShadowMapSize(0))
        .isInstanceOf(SolRenderException.class);
    assertThatThrownBy(() -> RasterSettings.DEFAULT.withExposure(Float.NaN))
        .isInstanceOf(SolRenderException.class);
    assertThatThrownBy(() -> render(TestScenes.showcase(), TestScenes.showcaseCamera(), 1, 9000, 1))
        .isInstanceOf(SolRenderException.class);
  }
}
