package io.github.ghiloufibg.sol.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.core.SolImageException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageHarnessTest {

  @TempDir private Path directory;

  @Test
  void a_one_pixel_change_is_detected_and_drawn() {
    final PackedImage image = gradient(16, 8);
    golden(true).check("gradient", image);
    assertThatCode(() -> golden(false).check("gradient", image)).doesNotThrowAnyException();

    image.set(5, 3, image.get(5, 3) ^ 1);
    assertThatThrownBy(() -> golden(false).check("gradient", image))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("1 pixels differ");
    final PackedImage difference =
        ImageFiles.read(directory.resolve("out/gradient-difference.png"));
    assertThat(difference.get(5, 3)).isEqualTo(0xFFFF0000);
    assertThat(difference.get(6, 3)).isNotEqualTo(0xFFFF0000);
  }

  @Test
  void missing_and_mismatched_golden_images_are_reported() {
    assertThatThrownBy(() -> golden(false).check("absent", gradient(4, 4)))
        .hasMessageContaining("No golden image");
    golden(true).check("small", gradient(4, 4));
    assertThatThrownBy(() -> golden(false).check("small", gradient(5, 4)))
        .hasMessageContaining("4x4 but the render is 5x4");
    assertThatThrownBy(() -> ImageComparison.rmse(new LinearImage(2, 2), new LinearImage(2, 3)))
        .isInstanceOf(SolImageException.class);
  }

  @Test
  void rmse_measures_the_error_in_linear_light() {
    final LinearImage image = new LinearImage(1, 1, new float[] {1, 2, 3});
    final LinearImage other = new LinearImage(1, 1, new float[] {1, 2, 6});
    assertThat(ImageComparison.rmse(image, image)).isZero();
    assertThat(ImageComparison.rmse(other, image)).isCloseTo(Math.sqrt(3), within(1e-9));
    assertThat(ImageComparison.maxError(other, image)).isEqualTo(3);
    other.set(0, 0, Float.NaN, 0, 0);
    assertThat(ImageComparison.rmse(other, image)).isNaN();
  }

  @Test
  void pfm_files_are_lossless() {
    final LinearImage image = new LinearImage(7, 5);
    final Random random = new Random(1);
    for (int i = 0; i < image.data().length; i++) {
      image.data()[i] = (float) random.nextGaussian() * 1e4f;
    }
    final Path file = directory.resolve("image.pfm");
    PfmFiles.write(image, file);
    assertThat(PfmFiles.read(file).data()).containsExactly(image.data());
  }

  @Test
  void corrupt_image_files_are_reported() throws IOException {
    final Path file = directory.resolve("bad.pfm");
    Files.writeString(file, "PF\n2 2\n-1.0\nshort");
    assertThatThrownBy(() -> PfmFiles.read(file))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("instead of 48");
    Files.writeString(file, "PF\nx 2\n-1.0\n");
    assertThatThrownBy(() -> PfmFiles.read(file)).isInstanceOf(SolAssetException.class);
    Files.writeString(file, "P6\n2 2\n255\n");
    assertThatThrownBy(() -> PfmFiles.read(file)).isInstanceOf(SolAssetException.class);
    assertThatThrownBy(() -> ImageFiles.read(file))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("Unknown image format");
    assertThatThrownBy(() -> ImageFiles.read(directory.resolve("absent.png")))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("not found");
  }

  private GoldenImages golden(final boolean update) {
    return new GoldenImages(directory.resolve("ref"), directory.resolve("out"), update);
  }

  private static PackedImage gradient(final int width, final int height) {
    final PackedImage image = new PackedImage(width, height);
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        image.set(x, y, 0xFF000000 | x * 9 << 16 | y * 17 << 8 | 0x40);
      }
    }
    return image;
  }
}
