package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.PackedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Compares renders pixel by pixel with the images stored in {@code src/test/resources/golden}.
 *
 * <p>On failure, the actual image and a visual difference are written to {@code target/golden}. Run
 * with {@code -Dsol.golden.update=true} to store new images, after looking at them.
 */
public final class GoldenImages {

  private static final Path DEFAULT_REFERENCES = Path.of("src", "test", "resources", "golden");
  private static final Path DEFAULT_OUTPUT = Path.of("target", "golden");

  private final Path references;
  private final Path output;
  private final boolean update;

  GoldenImages(final Path references, final Path output, final boolean update) {
    this.references = references;
    this.output = output;
    this.update = update;
  }

  public static void assertMatches(final String name, final PackedImage actual) {
    new GoldenImages(DEFAULT_REFERENCES, DEFAULT_OUTPUT, Boolean.getBoolean("sol.golden.update"))
        .check(name, actual);
  }

  void check(final String name, final PackedImage actual) {
    final Path reference = references.resolve(name + ".png");
    if (update) {
      ImageFiles.writePng(actual, reference);
      return;
    }
    final Path actualFile = output.resolve(name + "-actual.png");
    if (!Files.exists(reference)) {
      ImageFiles.writePng(actual, actualFile);
      throw new AssertionError("No golden image %s; see %s".formatted(reference, actualFile));
    }
    final PackedImage expected = ImageFiles.read(reference);
    if (actual.width() != expected.width() || actual.height() != expected.height()) {
      ImageFiles.writePng(actual, actualFile);
      throw new AssertionError(
          "Golden image %s is %dx%d but the render is %dx%d"
              .formatted(
                  name, expected.width(), expected.height(), actual.width(), actual.height()));
    }
    final int different = ImageComparison.differentPixels(actual, expected);
    if (different > 0) {
      final Path differenceFile = output.resolve(name + "-difference.png");
      ImageFiles.writePng(actual, actualFile);
      ImageFiles.writePng(ImageComparison.difference(actual, expected), differenceFile);
      throw new AssertionError(
          "%d pixels differ from golden image %s; see %s"
              .formatted(different, name, differenceFile));
    }
  }
}
