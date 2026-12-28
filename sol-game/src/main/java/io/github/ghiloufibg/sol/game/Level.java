package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.assets.AssetSource;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Scene;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A maze and what its objects mean, given by the names of the nodes: {@code wall-*} stops the
 * player, {@code gem-*} is collected, and the camera is where the player starts.
 *
 * @param gems position of each gem, by node name
 */
record Level(Scene scene, Obstacles walls, Map<String, Vec3> gems, Camera start) {

  private static final Vec3 SKY = new Vec3(0.32f, 0.48f, 0.75f);
  private static final Vec3 AMBIENT = new Vec3(0.17f, 0.19f, 0.24f);

  static Level load() {
    return of(SceneLoader.load(AssetSource.resources(Level.class, "/level"), "maze.gltf"));
  }

  static Level of(final Scene scene) {
    final List<Aabb> walls = new ArrayList<>();
    final Map<String, Vec3> gems = new LinkedHashMap<>();
    for (final Instance instance : scene.instances()) {
      for (final String name : instance.name().split("/")) {
        if (name.startsWith("wall-")) {
          walls.add(instance.bounds());
        } else if (name.startsWith("gem-")) {
          gems.put(name, instance.bounds().center());
        }
      }
    }
    if (gems.isEmpty() || scene.cameras().isEmpty()) {
      throw new SolSceneException("A level needs a camera to start from and at least one gem");
    }
    return new Level(
        scene.withEnvironment(SKY, AMBIENT),
        new Obstacles(walls),
        Map.copyOf(gems),
        scene.cameras().getFirst());
  }
}
