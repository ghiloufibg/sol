package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Loads a scene from any supported file format. */
public final class SceneLoader {

  private static final Vec3 SKY = new Vec3(0.35f, 0.45f, 0.6f);
  private static final Vec3 AMBIENT = Vec3.splat(0.25f);

  private SceneLoader() {}

  public static Scene load(final Path file) {
    final Path directory = file.toAbsolutePath().getParent();
    return load(AssetSource.directory(directory), file.getFileName().toString());
  }

  /** Loads a scene and, if it has no light of its own, adds a sky and a sun. */
  public static Scene load(final AssetSource source, final String file) {
    return withDefaultLight(new Scene(loadNode(source, file), Vec3.ZERO, Vec3.ZERO));
  }

  private static SceneNode loadNode(final AssetSource source, final String file) {
    final String extension = file.substring(file.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    return switch (extension) {
      case "obj" -> ObjLoader.load(source, file);
      case "gltf", "glb" -> GltfLoader.load(source, file);
      default -> throw new SolAssetException("Unsupported scene format: " + file);
    };
  }

  private static Scene withDefaultLight(final Scene scene) {
    final boolean lit =
        !scene.lights().isEmpty()
            || scene.instances().stream().anyMatch(i -> i.material() instanceof Material.Emissive);
    if (lit) {
      return scene.withEnvironment(Vec3.ZERO, AMBIENT.scale(0.2f));
    }
    final Vec3 direction = new Vec3(-0.5f, -1, -0.6f).normalize();
    final SceneNode sun =
        new SceneNode.LightSource("sun", new Light.Directional(direction, Vec3.splat(2.5f)));
    return scene
        .with(List.of(new SceneNode.Group("default light", Mat4.IDENTITY, List.of(sun))))
        .withEnvironment(SKY, AMBIENT);
  }
}
