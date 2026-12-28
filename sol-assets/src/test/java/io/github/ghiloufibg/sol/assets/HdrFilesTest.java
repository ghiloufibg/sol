package io.github.ghiloufibg.sol.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.SolImageException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HdrFilesTest {

  @TempDir private Path directory;

  @Test
  void known_values_are_encoded_as_specified() {
    assertThat(HdrFiles.encode(1, 1, 1)).isEqualTo(0x80808081);
    assertThat(HdrFiles.encode(0, 0, 0)).isZero();
    assertThat(HdrFiles.encode(0.5f, 0.25f, 0)).isEqualTo(0x80400080);
    assertThat(HdrFiles.encode(Float.NaN, -1, 1)).isEqualTo(0x00008081);
  }

  @Test
  void every_magnitude_keeps_its_leading_digits() {
    for (float value = 1e-6f; value < 1e6f; value *= 1.37f) {
      final int code = HdrFiles.encode(value, value / 3, 0);
      final double scale = Math.scalb(1.0, (code & 0xFF) - 128 - 8);
      assertThat((code >>> 24) * scale).isCloseTo(value, within(value / 127.0));
      assertThat((code >>> 16 & 0xFF) * scale).isCloseTo(value / 3, within(value / 127.0));
    }
  }

  @Test
  void a_file_has_a_header_and_four_bytes_per_pixel() throws IOException {
    final Path file = directory.resolve("new/image.hdr");
    HdrFiles.write(new LinearImage(3, 2), file);
    final byte[] content = Files.readAllBytes(file);
    final String header = "#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y 2 +X 3\n";
    assertThat(new String(content, 0, header.length(), StandardCharsets.US_ASCII))
        .isEqualTo(header);
    assertThat(content).hasSize(header.length() + 24);
  }

  @Test
  void unwritable_files_are_reported() {
    assertThatThrownBy(() -> HdrFiles.write(new LinearImage(1, 1), directory))
        .isInstanceOf(SolImageException.class);
  }
}
