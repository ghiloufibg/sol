package io.github.ghiloufibg.sol.viewer;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.ToneMapping;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.trace.Accumulation;
import io.github.ghiloufibg.sol.trace.PathSettings;
import io.github.ghiloufibg.sol.trace.PathTracer;
import io.github.ghiloufibg.sol.trace.TraceScene;

/** A path-traced view which starts again when the camera moves, and otherwise keeps improving. */
final class ProgressiveTracer {

  private final PathTracer tracer;
  private final float exposure;
  private Accumulation accumulation = new Accumulation(1, 1);
  private LinearImage light = new LinearImage(1, 1);
  private Camera camera;

  ProgressiveTracer(final WorkerPool pool, final Scene scene, final float exposure) {
    this.tracer = new PathTracer(pool, TraceScene.prepare(scene), PathSettings.DEFAULT);
    this.exposure = exposure;
  }

  void render(final Camera newCamera, final PackedImage target) {
    if (accumulation.width() != target.width() || accumulation.height() != target.height()) {
      accumulation = new Accumulation(target.width(), target.height());
      light = new LinearImage(target.width(), target.height());
    } else if (!newCamera.equals(camera)) {
      accumulation.clear();
    }
    camera = newCamera;
    tracer.render(camera, accumulation, 1);
    accumulation.resolve(light);
    ToneMapping.CLAMP.apply(light, exposure, target);
  }

  int samples() {
    return accumulation.samples();
  }
}
