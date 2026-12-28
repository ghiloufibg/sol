package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.assets.GoldenImages;
import io.github.ghiloufibg.sol.assets.ImageComparison;
import io.github.ghiloufibg.sol.assets.PfmFiles;
import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.ToneMapping;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.scene.Scene;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Compares images with those of Mitsuba 3, made by scripts/render-references.py. */
@Tag("reference")
class ReferenceTest {

  private static final System.Logger LOGGER = System.getLogger(ReferenceTest.class.getName());
  private static final int FIRST_SAMPLES = 16;

  /** Mitsuba does not compensate the energy lost by rough metals. */
  private static final PathSettings SETTINGS = PathSettings.DEFAULT.withEnergyCompensation(false);

  @Test
  void the_cornell_box_converges_with_every_way_to_find_lights() {
    for (final LightSampling sampling : LightSampling.values()) {
      assertConverges("cornell-box", SETTINGS.withLightSampling(sampling), 4096);
    }
  }

  @Test
  void rough_metal_converges_with_every_way_to_find_lights() {
    for (final LightSampling sampling : LightSampling.values()) {
      assertConverges("cornell-metal", SETTINGS.withLightSampling(sampling), 4096);
    }
  }

  @Test
  void glass_converges() {
    assertConverges("cornell-glass", SETTINGS, 4096);
  }

  @Test
  void combining_strategies_gives_less_noise_than_either() {
    final LinearImage reference = reference("mis-plates");
    final double[] errors = new double[LightSampling.values().length];
    for (final LightSampling sampling : LightSampling.values()) {
      final LinearImage image =
          PathTracerTest.render(
              scene("mis-plates"),
              scene("mis-plates").cameras().getFirst(),
              reference.width(),
              256,
              SETTINGS.withLightSampling(sampling),
              Runtime.getRuntime().availableProcessors());
      errors[sampling.ordinal()] = ImageComparison.rmse(image, reference);
      LOGGER.log(Level.INFO, "mis-plates, {0}: error {1}", sampling, errors[sampling.ordinal()]);
    }
    final double combined = errors[LightSampling.COMBINED.ordinal()];
    assertThat(combined).isLessThan(errors[LightSampling.LIGHTS.ordinal()]);
    assertThat(combined).isLessThan(errors[LightSampling.SURFACES.ordinal()]);
  }

  @Test
  void the_plates_converge() {
    assertConverges("mis-plates", SETTINGS, 4096);
  }

  /** Longer renders than those of the default build, also shown in README.md. */
  @Test
  void detailed_scenes_match_their_golden_images() {
    for (final String name : List.of("cornell-metal", "cornell-glass")) {
      final int size = 320;
      final LinearImage image =
          PathTracerTest.render(
              scene(name),
              scene(name).cameras().getFirst(),
              size,
              1024,
              PathSettings.DEFAULT,
              Runtime.getRuntime().availableProcessors());
      final PackedImage packed = new PackedImage(size, size);
      ToneMapping.CLAMP.apply(image, 1, packed);
      GoldenImages.assertMatches("detailed-" + name, packed);
    }
  }

  private static LinearImage reference(final String name) {
    return PfmFiles.read(Path.of("../references", name + ".pfm"));
  }

  private static Scene scene(final String name) {
    return SceneLoader.load(Path.of("../scenes", name + ".gltf"));
  }

  /**
   * The error of an unbiased image is noise, which halves each time samples are multiplied by 4. A
   * bias would remain, and flatten the curve.
   */
  private static void assertConverges(
      final String name, final PathSettings settings, final int maxSamples) {
    final LinearImage reference = reference(name);
    final Scene scene = scene(name);
    final int size = reference.width();
    final Accumulation accumulation = new Accumulation(size, size);
    final LinearImage image = new LinearImage(size, size);
    final StringBuilder errors = new StringBuilder();
    double first = 0;
    double last = 0;
    try (WorkerPool pool = WorkerPool.ofAllProcessors()) {
      final PathTracer tracer = new PathTracer(pool, TraceScene.prepare(scene), settings);
      for (int samples = FIRST_SAMPLES; samples <= maxSamples; samples *= 4) {
        tracer.render(scene.cameras().getFirst(), accumulation, samples - accumulation.samples());
        accumulation.resolve(image);
        last = ImageComparison.rmse(image, reference);
        first = first == 0 ? last : first;
        errors.append(" %.5f".formatted(last));
      }
    }
    final double slope = Math.log(last / first) / Math.log((double) maxSamples / FIRST_SAMPLES);
    final double average = PathTracerTest.average(image);
    final double expected = PathTracerTest.average(reference);
    LOGGER.log(
        Level.INFO,
        "%s, %s: errors%s, slope %.3f, average %.5f instead of %.5f"
            .formatted(name, settings.lightSampling(), errors, slope, average, expected));
    assertThat(slope).as("slope of the error of %s", name).isBetween(-0.6, -0.4);
    assertThat(average).isCloseTo(expected, within(expected * 0.005));
  }
}
