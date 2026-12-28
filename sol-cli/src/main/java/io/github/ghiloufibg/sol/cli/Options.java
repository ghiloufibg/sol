package io.github.ghiloufibg.sol.cli;

import io.github.ghiloufibg.sol.core.ToneMapping;
import io.github.ghiloufibg.sol.math.Vec3;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The parsed command line. */
record Options(
    Path scene,
    Path output,
    RendererKind renderer,
    int width,
    int height,
    Optional<Vec3> eye,
    Optional<Vec3> target,
    Optional<Float> fovDegrees,
    float exposure,
    int samples,
    ToneMapping toneMapping,
    float aperture,
    Optional<Float> focus,
    int threads,
    boolean verbose) {

  /** Whether the output holds linear light, which only the path tracer computes. */
  boolean isLinear() {
    final String name = output.toString().toLowerCase(Locale.ROOT);
    return name.endsWith(".hdr") || name.endsWith(".pfm");
  }

  static final String USAGE =
      """
      Usage: sol <scene.obj|gltf|glb> [options]

        -o, --output <file>       .png image, or .hdr or .pfm for the linear light of the
                                  path tracer (default: render.png)
        -r, --renderer <name>     wireframe, raster, normals or trace (default: raster)
        -s, --size <W>x<H>        image size (default: 800x600)
            --eye <x,y,z>         camera position (default: the scene's camera, or a framing view)
            --target <x,y,z>      point the camera looks at
            --fov <degrees>       vertical field of view
            --exposure <factor>   brightness multiplier (default: 1)
            --threads <n>         worker threads (default: all processors)
        -v, --verbose             log details

      Path tracer only:
            --samples <n>         samples per pixel (default: 64)
            --tone <name>         clamp, reinhard or filmic (default: clamp)
            --aperture <size>     diameter of the lens (default: 0, everything in focus)
            --focus <distance>    distance in focus (default: that of the target)
      """;

  static Options parse(final String... arguments) {
    return new Parser(arguments).parse();
  }

  private static final class Parser {

    private final Deque<String> remaining;
    private Path scene;
    private Path output = Path.of("render.png");
    private RendererKind renderer = RendererKind.RASTER;
    private int width = 800;
    private int height = 600;
    private Optional<Vec3> eye = Optional.empty();
    private Optional<Vec3> target = Optional.empty();
    private Optional<Float> fov = Optional.empty();
    private float exposure = 1;
    private int samples = 64;
    private ToneMapping toneMapping = ToneMapping.CLAMP;
    private float aperture;
    private Optional<Float> focus = Optional.empty();
    private int threads = Runtime.getRuntime().availableProcessors();
    private boolean verbose;

    private Parser(final String... arguments) {
      this.remaining = new ArrayDeque<>(List.of(arguments));
    }

    private Options parse() {
      while (!remaining.isEmpty()) {
        parseNext(remaining.pop());
      }
      if (scene == null) {
        throw new UsageException("No scene given");
      }
      final Options options =
          new Options(
              scene,
              output,
              renderer,
              width,
              height,
              eye,
              target,
              fov,
              exposure,
              samples,
              toneMapping,
              aperture,
              focus,
              threads,
              verbose);
      if (options.isLinear() && renderer != RendererKind.TRACE) {
        throw new UsageException("Only the trace renderer writes .hdr and .pfm images");
      }
      return options;
    }

    private void parseNext(final String argument) {
      switch (argument) {
        case "-o", "--output" -> output = Path.of(value(argument));
        case "-r", "--renderer" ->
            renderer = choice(RendererKind.class, "renderer", value(argument));
        case "-s", "--size" -> parseSize(value(argument));
        case "--eye" -> eye = Optional.of(vector(argument));
        case "--target" -> target = Optional.of(vector(argument));
        case "--fov" -> fov = Optional.of(positive(argument));
        case "--exposure" -> exposure = positive(argument);
        case "--tone" -> toneMapping = choice(ToneMapping.class, "tone mapping", value(argument));
        case "--aperture" -> aperture = positive(argument);
        case "--focus" -> focus = Optional.of(positive(argument));
        case "--samples" -> samples = positiveInteger(argument, value(argument));
        case "--threads" -> threads = positiveInteger(argument, value(argument));
        case "-v", "--verbose" -> verbose = true;
        default -> {
          if (argument.startsWith("-") || scene != null) {
            throw new UsageException("Unexpected argument: " + argument);
          }
          scene = Path.of(argument);
        }
      }
    }

    private String value(final String option) {
      if (remaining.isEmpty()) {
        throw new UsageException(option + " needs a value");
      }
      return remaining.pop();
    }

    private static <E extends Enum<E>> E choice(
        final Class<E> type, final String what, final String name) {
      try {
        return Enum.valueOf(type, name.toUpperCase(Locale.ROOT));
      } catch (final IllegalArgumentException e) {
        throw new UsageException("Unknown %s: %s".formatted(what, name));
      }
    }

    private void parseSize(final String text) {
      final String[] parts = text.split("x", -1);
      if (parts.length != 2) {
        throw new UsageException("Invalid size, expected <W>x<H>: " + text);
      }
      width = positiveInteger("--size", parts[0]);
      height = positiveInteger("--size", parts[1]);
    }

    private Vec3 vector(final String option) {
      final String text = value(option);
      final String[] parts = text.split(",", -1);
      if (parts.length != 3) {
        throw new UsageException("%s needs three values, got %s".formatted(option, text));
      }
      return new Vec3(number(option, parts[0]), number(option, parts[1]), number(option, parts[2]));
    }

    private float positive(final String option) {
      final float number = number(option, value(option));
      if (!(number > 0)) {
        throw new UsageException(option + " must be positive");
      }
      return number;
    }

    private static float number(final String option, final String text) {
      try {
        return Float.parseFloat(text);
      } catch (final NumberFormatException e) {
        throw new UsageException("%s: '%s' is not a number".formatted(option, text));
      }
    }

    private static int positiveInteger(final String option, final String text) {
      try {
        final int number = Integer.parseInt(text);
        if (number > 0) {
          return number;
        }
      } catch (final NumberFormatException e) {
        // Reported below, like zero and negative numbers.
      }
      throw new UsageException("%s: '%s' is not a positive integer".formatted(option, text));
    }
  }
}
