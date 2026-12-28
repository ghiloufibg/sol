package io.github.ghiloufibg.sol.viewer;

import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.core.SolLogging;
import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.raster.RasterScene;
import io.github.ghiloufibg.sol.raster.RasterSettings;
import io.github.ghiloufibg.sol.raster.Rasterizer;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** Explores a scene interactively: {@code SolViewer <scene> [width height]}. */
public final class SolViewer {

  private static final float FIELD_OF_VIEW = (float) StrictMath.toRadians(50);
  private static final String HELP =
      "Move: WASD/arrows, E/C up/down, Shift faster. Look: drag. T: path tracing. Quit: Esc";

  private final RasterScene rasterScene;
  private final Rasterizer rasterizer;
  private final ProgressiveTracer tracer;
  private final FlyCamera flight;
  private boolean tracing;

  private SolViewer(final Scene scene, final WorkerPool pool) {
    this.rasterScene = RasterScene.prepare(scene);
    this.rasterizer = new Rasterizer(pool, RasterSettings.DEFAULT);
    this.tracer = new ProgressiveTracer(pool, scene, 1);
    final Camera start =
        scene.cameras().stream()
            .findFirst()
            .orElseGet(() -> Camera.framing(scene.bounds(), FIELD_OF_VIEW));
    this.flight = new FlyCamera(start, Math.max(scene.bounds().size().length() * 0.3f, 1e-3f));
  }

  public static void main(final String... arguments) {
    if (arguments.length != 1 && arguments.length != 3) {
      System.err.println("Usage: view <scene> [width height]");
      System.exit(2);
    }
    SolLogging.configure(false);
    try (WorkerPool pool = WorkerPool.ofAllProcessors()) {
      final int width = arguments.length == 3 ? Integer.parseInt(arguments[1]) : 960;
      final int height = arguments.length == 3 ? Integer.parseInt(arguments[2]) : 640;
      final SolViewer viewer = new SolViewer(SceneLoader.load(Path.of(arguments[0])), pool);
      final RenderWindow window = new RenderWindow("Sól — " + arguments[0], width, height, 1);
      window.run(
          (input, seconds, target, statistics) -> {
            if (input.wasPressed(KeyEvent.VK_ESCAPE)) {
              window.close();
            }
            return viewer.frame(input, seconds, target, statistics);
          });
    } catch (final SolAssetException | SolSceneException | NumberFormatException e) {
      System.err.println("Error: " + e.getMessage());
      System.exit(1);
    }
  }

  private Consumer<Graphics2D> frame(
      final InputState.Snapshot input,
      final float seconds,
      final PackedImage target,
      final FrameStatistics statistics) {
    flight.update(input, seconds);
    if (input.wasPressed(KeyEvent.VK_T)) {
      tracing = !tracing;
    }
    if (tracing) {
      tracer.render(flight.camera(), target);
      final String progress = tracer.samples() + " samples per pixel";
      return graphics -> drawText(graphics, List.of(statistics.summary(), HELP, progress));
    }
    rasterizer.render(rasterScene, flight.camera(), target);
    return graphics -> drawText(graphics, List.of(statistics.summary(), HELP));
  }

  static void drawText(final Graphics2D graphics, final List<String> lines) {
    int y = 18;
    for (final String line : lines) {
      graphics.setColor(Color.BLACK);
      graphics.drawString(line, 11, y + 1);
      graphics.setColor(Color.WHITE);
      graphics.drawString(line, 10, y);
      y += 16;
    }
  }
}
