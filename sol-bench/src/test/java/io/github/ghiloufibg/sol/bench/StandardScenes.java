package io.github.ghiloufibg.sol.bench;

import io.github.ghiloufibg.sol.core.PackedImage;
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
import java.util.ArrayList;
import java.util.List;

/** Procedural scenes with known properties, so that results can be compared between machines. */
public final class StandardScenes {

  private static final Vec3 SKY = new Vec3(0.4f, 0.5f, 0.7f);
  private static final Vec3 AMBIENT = Vec3.splat(0.2f);

  private StandardScenes() {}

  public static Scene byName(final String name) {
    return switch (name) {
      case "spheres" -> spheres();
      case "hall" -> hall();
      default -> throw new IllegalArgumentException("Unknown scene: " + name);
    };
  }

  public static Camera camera(final String name) {
    return switch (name) {
      case "spheres" -> Camera.lookAt(new Vec3(0, 9, 17), new Vec3(0, 0, 1), 0.8f);
      case "hall" -> Camera.lookAt(new Vec3(-6, 1.7f, 0.5f), new Vec3(4, 1.4f, -0.5f), 1.1f);
      default -> throw new IllegalArgumentException("Unknown scene: " + name);
    };
  }

  /** Many small triangles: 15 × 15 spheres of 960 triangles on a floor. */
  private static Scene spheres() {
    final Mesh sphere = Shapes.sphere(0.45f, 32, 16);
    final List<SceneNode> nodes = new ArrayList<>();
    for (int i = 0; i < 225; i++) {
      final int x = i % 15 - 7;
      final int z = i / 15 - 7;
      final Vec3 color = new Vec3(0.3f + 0.04f * (x + 7), 0.4f, 0.3f + 0.04f * (z + 7));
      final Material material =
          i % 3 == 0 ? Material.Metal.of(color, 0.3f) : Material.Diffuse.of(color);
      nodes.add(place(sphere, material, new Vec3(x, 0.45f, z)));
    }
    nodes.add(place(Shapes.box(new Vec3(40, 0.1f, 40)), Material.DEFAULT, new Vec3(0, -0.05f, 0)));
    nodes.add(sun());
    return scene(nodes);
  }

  /** Few large triangles covering the whole screen, all textured and with normal maps. */
  private static Scene hall() {
    final Material bricks =
        new Material.Diffuse(Vec3.ONE, pattern(false), pattern(true), 0.04f, 40);
    final List<SceneNode> nodes = new ArrayList<>();
    nodes.add(place(Shapes.box(new Vec3(16, 0.1f, 8)), bricks, new Vec3(0, -0.05f, 0)));
    nodes.add(place(Shapes.box(new Vec3(16, 0.1f, 8)), bricks, new Vec3(0, 4, 0)));
    nodes.add(place(Shapes.box(new Vec3(16, 4, 0.1f)), bricks, new Vec3(0, 2, -4)));
    nodes.add(place(Shapes.box(new Vec3(16, 4, 0.1f)), bricks, new Vec3(0, 2, 4)));
    nodes.add(place(Shapes.box(new Vec3(0.1f, 4, 8)), bricks, new Vec3(8, 2, 0)));
    for (int i = 0; i < 6; i++) {
      final Vec3 position = new Vec3(i * 2 - 4, 2, i % 2 == 0 ? -1.8f : 1.8f);
      nodes.add(place(Shapes.box(new Vec3(0.6f, 4, 0.6f)), bricks, position));
    }
    nodes.add(lamp(new Vec3(-3, 3, 0)));
    nodes.add(lamp(new Vec3(4, 3, 0)));
    nodes.add(sun());
    return scene(nodes);
  }

  private static Texture pattern(final boolean normals) {
    final int size = 512;
    final PackedImage image = new PackedImage(size, size);
    for (int i = 0; i < size * size; i++) {
      final int x = i % size;
      final int y = i / size;
      final boolean joint = y % 64 < 6 || (x + y / 64 % 2 * 64) % 128 < 6;
      final int shade = (x * 31 + y * 17 ^ x * y) & 31;
      image.pixels()[i] =
          normals
              ? (joint ? 0xFF8080FF : 0xFF000000 | 112 + shade << 16 | 112 + shade << 8 | 0xF8)
              : (joint ? 0xFF909088 : 0xFF000000 | 140 + shade << 16 | 70 + shade << 8 | 50);
    }
    return new Texture(normals ? "normals" : "bricks", image, Wrap.REPEAT, Wrap.REPEAT);
  }

  private static SceneNode place(final Mesh mesh, final Material material, final Vec3 position) {
    return new SceneNode.Group(
        "at",
        Mat4.translation(position),
        List.of(new SceneNode.Geometry("mesh", mesh, material, false)));
  }

  private static SceneNode sun() {
    return new SceneNode.LightSource(
        "sun", new Light.Directional(new Vec3(-0.4f, -1, -0.5f).normalize(), Vec3.splat(2.5f)));
  }

  private static SceneNode lamp(final Vec3 position) {
    return new SceneNode.LightSource("lamp", new Light.Point(position, new Vec3(5, 4, 3)));
  }

  private static Scene scene(final List<SceneNode> nodes) {
    return new Scene(new SceneNode.Group("root", Mat4.IDENTITY, nodes), SKY, AMBIENT);
  }
}
