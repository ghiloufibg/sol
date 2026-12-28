package io.github.ghiloufibg.sol.game;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.raster.RasterScene;
import io.github.ghiloufibg.sol.raster.RasterSettings;
import io.github.ghiloufibg.sol.raster.Rasterizer;
import io.github.ghiloufibg.sol.scene.Camera;
import java.util.Set;

/** Draws the state of a game. */
final class GameView {

  private final RasterScene complete;
  private final Rasterizer rasterizer;
  private RasterScene visible;
  private Set<String> hidden = Set.of();

  GameView(final Level level, final WorkerPool pool) {
    this.complete = RasterScene.prepare(level.scene());
    this.visible = complete;
    this.rasterizer = new Rasterizer(pool, RasterSettings.DEFAULT);
  }

  void render(final GameSession session, final PackedImage target) {
    render(session.camera(), session.collected(), target);
  }

  void render(final Camera camera, final Set<String> collected, final PackedImage target) {
    if (!collected.equals(hidden)) {
      hidden = collected;
      visible = complete.without(hidden);
    }
    rasterizer.render(visible, camera, target);
  }
}
