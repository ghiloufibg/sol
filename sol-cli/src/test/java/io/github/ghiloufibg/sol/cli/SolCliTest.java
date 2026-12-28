package io.github.ghiloufibg.sol.cli;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.assets.ImageFiles;
import io.github.ghiloufibg.sol.assets.PfmFiles;
import io.github.ghiloufibg.sol.core.PackedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SolCliTest {

  @TempDir private Path directory;
  private final ByteArrayOutputStream errors = new ByteArrayOutputStream();
  private Path scene;
  private Path output;

  @BeforeEach
  void writeScene() throws IOException {
    scene = directory.resolve("triangle.obj");
    output = directory.resolve("out/triangle.png");
    Files.writeString(scene, "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n");
  }

  @Test
  void renders_a_scene_to_a_file() {
    final int status =
        run(scene.toString(), "-r", "wireframe", "-s", "64x48", "-o", output.toString());
    assertThat(status).isZero();
    final PackedImage image = ImageFiles.read(output);
    assertThat(image.width()).isEqualTo(64);
    assertThat(image.height()).isEqualTo(48);
  }

  @Test
  void every_renderer_can_be_chosen() {
    for (final RendererKind kind : RendererKind.values()) {
      final String name = kind.name().toLowerCase(Locale.ROOT);
      final Path file = directory.resolve(name + ".png");
      assertThat(
              run(
                  scene.toString(),
                  "-r",
                  name,
                  "-s",
                  "16x16",
                  "--samples",
                  "2",
                  "-o",
                  file.toString()))
          .isZero();
      assertThat(Arrays.stream(ImageFiles.read(file).pixels()).distinct().count()).isGreaterThan(1);
    }
  }

  @Test
  void the_path_tracer_writes_linear_light() {
    final Path pfm = directory.resolve("light.pfm");
    final Path hdr = directory.resolve("light.hdr");
    for (final Path file : List.of(pfm, hdr)) {
      assertThat(
              run(
                  scene.toString(),
                  "-r",
                  "trace",
                  "-s",
                  "8x6",
                  "--samples",
                  "1",
                  "--aperture",
                  "0.1",
                  "-o",
                  file.toString()))
          .isZero();
      assertThat(file).isNotEmptyFile();
    }
    assertThat(PfmFiles.read(pfm).width()).isEqualTo(8);
    assertThat(run(scene.toString(), "-r", "raster", "-o", hdr.toString())).isEqualTo(2);
    assertThat(run(scene.toString(), "--tone", "loud")).isEqualTo(2);
  }

  @Test
  void usage_errors_explain_the_problem() {
    assertThat(run()).isEqualTo(2);
    assertThat(run("a.obj", "--size", "64")).isEqualTo(2);
    assertThat(run("a.obj", "--threads", "0")).isEqualTo(2);
    assertThat(run("a.obj", "--eye", "1,2")).isEqualTo(2);
    assertThat(run("a.obj", "--renderer", "magic")).isEqualTo(2);
    assertThat(run("a.obj", "--output")).isEqualTo(2);
    assertThat(run("a.obj", "b.obj")).isEqualTo(2);
    assertThat(errors.toString(StandardCharsets.UTF_8))
        .contains("No scene given", "Unknown renderer: magic", "--output needs a value", "Usage:");
  }

  @Test
  void asset_errors_are_reported_without_a_stack_trace() throws IOException {
    assertThat(run(directory.resolve("absent.obj").toString())).isEqualTo(1);
    Files.writeString(scene, "f 1 2 3\n");
    assertThat(run(scene.toString())).isEqualTo(1);
    assertThat(errors.toString(StandardCharsets.UTF_8))
        .contains("File not found", "triangle.obj:1")
        .doesNotContain("Exception");
  }

  private int run(final String... arguments) {
    return SolCli.run(new PrintStream(errors, true, StandardCharsets.UTF_8), arguments);
  }
}
