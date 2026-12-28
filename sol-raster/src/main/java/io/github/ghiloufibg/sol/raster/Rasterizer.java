package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.Srgb;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Light;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws scenes in real time. It keeps its working memory from frame to frame, so an instance must
 * be used by one thread at a time; that thread shares the work with the pool.
 */
public final class Rasterizer {

  private final WorkerPool pool;
  private final RasterSettings settings;
  private final RasterKernels kernels;
  private final GeometryPass geometry = new GeometryPass();
  private final TileShader[] tileShaders;

  private RasterScene shadowedScene;
  private Map<Integer, ShadowMap> shadows = Map.of();

  public Rasterizer(final WorkerPool pool, final RasterSettings settings) {
    this.pool = pool;
    this.settings = settings;
    this.kernels = new ScalarKernels();
    this.tileShaders = new TileShader[pool.workers()];
    Arrays.setAll(tileShaders, _ -> new TileShader(kernels));
  }

  public void render(final RasterScene scene, final Camera camera, final PackedImage target) {
    updateShadows(scene);
    final Mat4 matrix =
        camera.projection((float) target.width() / target.height()).multiply(camera.view());
    final View view = new View(matrix, true, target.width(), target.height(), 1 / camera.far());
    final Vec3 background = scene.background().scale(settings.exposure());
    final Frame frame =
        new Frame(
            scene,
            view,
            camera.position(),
            shadows,
            settings.exposure(),
            Srgb.pack(background.x(), background.y(), background.z()),
            target.pixels());
    geometry.run(scene, view, pool);
    pool.forEach(
        view.tileCount(), (worker, tile) -> tileShaders[worker].draw(frame, geometry, tile));
  }

  /** Scenes and their lights never change, so shadow maps are drawn once per scene. */
  private void updateShadows(final RasterScene scene) {
    if (scene == shadowedScene) {
      return;
    }
    final Map<Integer, ShadowMap> maps = new HashMap<>();
    for (int i = 0; i < scene.lights().size(); i++) {
      if (scene.lights().get(i) instanceof final Light.Directional light) {
        maps.put(i, ShadowMap.render(scene, light, settings.shadowMapSize(), kernels, pool));
      }
    }
    shadows = Map.copyOf(maps);
    shadowedScene = scene;
  }
}
