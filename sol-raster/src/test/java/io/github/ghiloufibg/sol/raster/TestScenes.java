package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.PackedImage;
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
import io.github.ghiloufibg.sol.scene.Texture;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.util.List;

/** Small procedural scenes shared by the rasterizer tests. */
final class TestScenes {

  static final Vec3 SKY = new Vec3(0.2f, 0.3f, 0.5f);

  private TestScenes() {}

  static Scene scene(final Vec3 ambient, final SceneNode... nodes) {
    return new Scene(new SceneNode.Group("root", Mat4.IDENTITY, List.of(nodes)), SKY, ambient);
  }

  static SceneNode node(final Mesh mesh, final Material material, final Vec3 position) {
    return new SceneNode.Group(
        "at",
        Mat4.translation(position),
        List.of(new SceneNode.Geometry("mesh", mesh, material, false)));
  }

  static SceneNode sun(final Vec3 direction) {
    return new SceneNode.LightSource(
        "sun", new Light.Directional(direction.normalize(), Vec3.splat(2.5f)));
  }

  static SceneNode lamp(final Vec3 position, final Vec3 intensity) {
    return new SceneNode.LightSource("lamp", new Light.Point(position, intensity));
  }

  /** A horizontal square centred on the origin, with a texture repeated along its sides. */
  static Mesh floor(final float size, final float repeats) {
    final Mesh mesh =
        Shapes.quad(new Vec3(-size / 2, 0, size / 2), new Vec3(size, 0, 0), new Vec3(0, 0, -size));
    final float[] uvs = mesh.uvs().clone();
    for (int i = 0; i < uvs.length; i++) {
      uvs[i] *= repeats;
    }
    return new Mesh(mesh.positions(), mesh.normals(), uvs, new float[0], mesh.indices());
  }

  static Texture checkerboard(final int size, final int squares) {
    final PackedImage image = new PackedImage(size, size);
    for (int y = 0; y < size; y++) {
      for (int x = 0; x < size; x++) {
        final boolean dark = (x * squares / size + y * squares / size) % 2 == 0;
        image.set(x, y, dark ? 0xFF803020 : 0xFFF0E8D0);
      }
    }
    return new Texture("checkerboard", image, Wrap.REPEAT, Wrap.REPEAT);
  }

  /** Round bumps, as a tangent-space normal map. */
  static Texture bumps(final int size, final int count) {
    final PackedImage image = new PackedImage(size, size);
    for (int y = 0; y < size; y++) {
      for (int x = 0; x < size; x++) {
        final float cx = ((x + 0.5f) * count / size) % 1 * 2 - 1;
        final float cy = ((y + 0.5f) * count / size) % 1 * 2 - 1;
        final float d2 = cx * cx + cy * cy;
        final Vec3 n = d2 < 0.8f ? new Vec3(cx, -cy, (float) Math.sqrt(1 - d2)) : Vec3.UNIT_Z;
        image.set(x, y, 0xFF000000 | pack(n.x()) << 16 | pack(n.y()) << 8 | pack(n.z()));
      }
    }
    return new Texture("bumps", image, Wrap.REPEAT, Wrap.REPEAT);
  }

  private static int pack(final float component) {
    return Math.round((component * 0.5f + 0.5f) * 255);
  }

  /** Every feature of the pipeline in one picture. */
  static Scene showcase() {
    final Material bumpy =
        new Material.Diffuse(new Vec3(0.8f, 0.5f, 0.3f), Texture.WHITE, bumps(128, 8), 0.05f, 60);
    return scene(
        Vec3.splat(0.12f),
        node(floor(12, 6), Material.Diffuse.textured(checkerboard(64, 2)), Vec3.ZERO),
        node(Shapes.sphere(0.8f, 48, 24), bumpy, new Vec3(-1.7f, 0.8f, 0)),
        node(
            Shapes.sphere(0.6f, 48, 24),
            Material.Metal.of(new Vec3(1, 0.75f, 0.35f), 0.35f),
            new Vec3(0.2f, 0.6f, 0.9f)),
        node(
            Shapes.box(new Vec3(1, 1.6f, 1)),
            Material.Diffuse.of(new Vec3(0.3f, 0.5f, 0.8f)),
            new Vec3(1.6f, 0.8f, -0.6f)),
        node(
            Shapes.sphere(0.12f, 16, 8),
            new Material.Emissive(new Vec3(1, 0.5f, 0.4f)),
            new Vec3(0.2f, 1.9f, -0.4f)),
        lamp(new Vec3(0.2f, 1.9f, -0.4f), new Vec3(2, 0.8f, 0.6f)),
        sun(new Vec3(-0.6f, -1, -0.5f)));
  }

  static Camera showcaseCamera() {
    return Camera.lookAt(new Vec3(0.5f, 2.6f, 5.5f), new Vec3(0, 0.6f, 0), 0.8f);
  }

  static PackedImage render(final Scene scene, final Camera camera) {
    return render(scene, camera, 1, 320, 240);
  }

  static PackedImage render(
      final Scene scene,
      final Camera camera,
      final int threads,
      final int width,
      final int height) {
    return render(scene, camera, threads, width, height, RasterSettings.DEFAULT);
  }

  static PackedImage render(
      final Scene scene,
      final Camera camera,
      final int threads,
      final int width,
      final int height,
      final RasterSettings settings) {
    final PackedImage image = new PackedImage(width, height);
    try (WorkerPool pool = new WorkerPool(threads)) {
      new Rasterizer(pool, settings.withShadowMapSize(1024))
          .render(RasterScene.prepare(scene), camera, image);
    }
    return image;
  }
}
