package io.github.ghiloufibg.sol.cli;

import io.github.ghiloufibg.sol.assets.ImageFiles;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.core.SolImageException;
import io.github.ghiloufibg.sol.core.SolLogging;
import io.github.ghiloufibg.sol.core.SolRenderException;
import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.core.ToneMapping;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.raster.RasterScene;
import io.github.ghiloufibg.sol.raster.RasterSettings;
import io.github.ghiloufibg.sol.raster.Rasterizer;
import io.github.ghiloufibg.sol.raster.WireframeRenderer;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.trace.Accumulation;
import io.github.ghiloufibg.sol.trace.NormalsRenderer;
import io.github.ghiloufibg.sol.trace.PathSettings;
import io.github.ghiloufibg.sol.trace.PathTracer;
import io.github.ghiloufibg.sol.trace.TraceScene;
import java.io.PrintStream;
import java.lang.System.Logger.Level;

/** Renders a scene to an image file, without any window. */
public final class SolCli {

  private static final System.Logger LOGGER = System.getLogger(SolCli.class.getName());
  private static final int FAILURE = 1;
  private static final int USAGE_ERROR = 2;
  private static final float DEFAULT_FOV = (float) StrictMath.toRadians(45);

  private SolCli() {}

  public static void main(final String... arguments) {
    System.exit(run(System.err, arguments));
  }

  static int run(final PrintStream errors, final String... arguments) {
    try {
      final Options options = Options.parse(arguments);
      SolLogging.configure(options.verbose());
      render(options);
      return 0;
    } catch (final UsageException e) {
      errors.println(e.getMessage());
      errors.println();
      errors.print(Options.USAGE);
      return USAGE_ERROR;
    } catch (final SolAssetException
        | SolSceneException
        | SolRenderException
        | SolImageException e) {
      errors.println("Error: " + e.getMessage());
      return FAILURE;
    }
  }

  private static void render(final Options options) {
    final Scene scene = SceneLoader.load(options.scene());
    LOGGER.log(Level.INFO, "Loaded {0} triangles", scene.triangleCount());
    final Camera camera = chooseCamera(options, scene);
    final long start = System.nanoTime();
    final PackedImage image = new PackedImage(options.width(), options.height());
    switch (options.renderer()) {
      case WIREFRAME -> WireframeRenderer.render(scene, camera, image);
      case RASTER -> rasterize(options, scene, camera, image);
      case NORMALS -> showNormals(options, scene, camera, image);
      case TRACE -> tracePaths(options, scene, camera, image);
    }
    ImageFiles.writePng(image, options.output());
    LOGGER.log(
        Level.INFO,
        "Rendered {0} in {1} ms",
        options.output(),
        (System.nanoTime() - start) / 1_000_000);
  }

  private static void rasterize(
      final Options options, final Scene scene, final Camera camera, final PackedImage image) {
    try (WorkerPool pool = new WorkerPool(options.threads())) {
      new Rasterizer(pool, RasterSettings.DEFAULT.withExposure(options.exposure()))
          .render(RasterScene.prepare(scene), camera, image);
    }
  }

  private static void showNormals(
      final Options options, final Scene scene, final Camera camera, final PackedImage image) {
    try (WorkerPool pool = new WorkerPool(options.threads())) {
      NormalsRenderer.render(pool, TraceScene.prepare(scene), camera, image);
    }
  }

  private static void tracePaths(
      final Options options, final Scene scene, final Camera camera, final PackedImage image) {
    final Accumulation accumulation = new Accumulation(options.width(), options.height());
    try (WorkerPool pool = new WorkerPool(options.threads())) {
      new PathTracer(pool, TraceScene.prepare(scene), PathSettings.DEFAULT)
          .render(camera, accumulation, options.samples());
    }
    final LinearImage light = new LinearImage(options.width(), options.height());
    accumulation.resolve(light);
    ToneMapping.CLAMP.apply(light, options.exposure(), image);
  }

  private static Camera chooseCamera(final Options options, final Scene scene) {
    final float fov =
        options.fovDegrees().map(d -> (float) StrictMath.toRadians(d)).orElse(DEFAULT_FOV);
    if (options.eye().isPresent()) {
      final Vec3 target = options.target().orElse(scene.bounds().center());
      return Camera.lookAt(options.eye().get(), target, fov);
    }
    return scene.cameras().stream()
        .findFirst()
        .orElseGet(() -> Camera.framing(scene.bounds(), fov));
  }
}
