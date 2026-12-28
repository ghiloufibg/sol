package io.github.ghiloufibg.sol.bench;

import io.github.ghiloufibg.sol.assets.SceneLoader;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.trace.Accumulation;
import io.github.ghiloufibg.sol.trace.PathSettings;
import io.github.ghiloufibg.sol.trace.PathTracer;
import io.github.ghiloufibg.sol.trace.TraceScene;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.AuxCounters;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

/** Passes of one sample per pixel at 256 × 256, and the rays that they take, per second. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Fork(value = 2, jvmArgsAppend = "--add-modules=jdk.incubator.vector")
@Warmup(iterations = 4, time = 2)
@Measurement(iterations = 5, time = 2)
public class PathTracerBenchmark {

  @Param({"spheres", "cornell-box", "cornell-glass"})
  public String scene;

  /** 0 stands for all the processors. */
  @Param({"1", "0"})
  public int threads;

  private WorkerPool pool;
  private PathTracer tracer;
  private Camera camera;
  private final Accumulation accumulation = new Accumulation(256, 256);

  /** Counts rays next to passes. */
  @State(Scope.Thread)
  @AuxCounters(AuxCounters.Type.OPERATIONS)
  public static class Counters {
    public long rays;
  }

  @Setup
  public void prepare() {
    pool = threads == 0 ? WorkerPool.ofAllProcessors() : new WorkerPool(threads);
    final boolean procedural = scene.equals("spheres");
    final Scene loaded =
        procedural
            ? StandardScenes.byName(scene)
            : SceneLoader.load(Path.of("../scenes", scene + ".gltf"));
    camera = procedural ? StandardScenes.camera(scene) : loaded.cameras().getFirst();
    tracer = new PathTracer(pool, TraceScene.prepare(loaded), PathSettings.DEFAULT);
  }

  @TearDown
  public void close() {
    pool.close();
  }

  @Benchmark
  public void pass(final Counters counters) {
    final long before = tracer.rays();
    tracer.render(camera, accumulation, 1);
    counters.rays += tracer.rays() - before;
  }
}
