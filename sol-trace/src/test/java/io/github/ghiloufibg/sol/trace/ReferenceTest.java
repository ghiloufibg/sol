package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.assets.ImageComparison;
import io.github.ghiloufibg.sol.assets.PfmFiles;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.scene.Scene;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Compares images with those of Mitsuba 3, made by scripts/render-references.py. */
@Tag("reference")
class ReferenceTest {

  private static final System.Logger LOGGER = System.getLogger(ReferenceTest.class.getName());

  @Test
  void the_cornell_box_converges_to_the_reference() {
    assertConverges("cornell-box", PathSettings.DEFAULT, 4096);
  }

  /**
   * The error of an unbiased image is noise, which halves each time samples are multiplied by 4. A
   * bias would remain, and flatten the curve.
   */
  private static void assertConverges(
      final String name, final PathSettings settings, final int maxSamples) {
    final LinearImage reference = PfmFiles.read(Path.of("../references", name + ".pfm"));
    final Scene scene = SceneLoader.load(Path.of("../scenes", name + ".gltf"));
    final int size = reference.width();
    final Accumulation accumulation = new Accumulation(size, size);
    final LinearImage image = new LinearImage(size, size);
    double first = 0;
    double last = 0;
    try (WorkerPool pool = WorkerPool.ofAllProcessors()) {
      final PathTracer tracer = new PathTracer(pool, TraceScene.prepare(scene), settings);
      for (int samples = 16; samples <= maxSamples; samples *= 4) {
        tracer.render(scene.cameras().getFirst(), accumulation, samples - accumulation.samples());
        accumulation.resolve(image);
        last = ImageComparison.rmse(image, reference);
        first = first == 0 ? last : first;
        LOGGER.log(Level.INFO, "{0}, {1} samples: error {2}", name, samples, last);
      }
    }
    final double slope = Math.log(last / first) / Math.log(maxSamples / 16.0);
    LOGGER.log(
        Level.INFO,
        "{0}: error ~ N^{1}, average {2} instead of {3}",
        name,
        slope,
        PathTracerTest.average(image),
        PathTracerTest.average(reference));
    assertThat(slope).as("slope of the error of %s", name).isBetween(-0.58, -0.42);
  }
}
